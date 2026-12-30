package com.radaeli.create_rc.fpv;

import com.radaeli.create_rc.fpv.gps.GpsFix;
import com.radaeli.create_rc.fpv.gps.GpsReport;
import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.fpv.camera.CameraPose;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesPoseService;
import com.radaeli.create_rc.fpv.island.FpvIslands;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionKind;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import com.radaeli.create_rc.session.UseIntent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * FPV sessions on the server (PRD 10, 14.1): which camera each observer sees, when the client's remote view is
 * opened and closed, and the checks that must keep holding while it is shown. Independent from pilot sessions:
 * neither kind ends the other (PRD 10.4).
 *
 * <ul>
 *     <li>A session becomes active when its installation is ready (immediately, or once {@code LoadingService}
 *     has loaded it). On entering ACTIVE the client is told to open its remote context and the stream starts;
 *     on leaving ACTIVE the stream stops and the client restores its own view.</li>
 *     <li>Each tick, every active session is checked: the player may still use the installation, the
 *     equipment is still there, the installation is still loaded, and the selected camera still exists. A
 *     camera that disappeared is replaced by the first one still available; with none left, the session is
 *     interrupted ({@link InterruptCause#CAMERA_UNAVAILABLE}) and reconnects by itself if one comes back within
 *     the reconnection window.</li>
 *     <li>Out of range the view is lost but the session stays, with no time limit, showing static; it keeps nothing
 *     loaded meanwhile, and comes back by itself when the link does. A view asked for out of range opens that way.</li>
 *     <li>The client proves it is still watching with heartbeats, like a pilot.</li>
 * </ul>
 *
 * <p>Server thread only.
 */
public final class FpvService {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");
    /**
     * Sessions whose view is local: the camera is inside what the player's client holds, so nothing is streamed
     * and no tracker is open (docs/ANALISE-FPV-MODPACK.md, A1). Entries leave with the session or its view.
     */
    private static final Set<UUID> LOCAL = new HashSet<>();
    /** The camera each open session observes, by session. Entries leave with their session. */
    private static final Map<UUID, UUID> SELECTED = new HashMap<>();
    /** The camera view each client was last told about, by session; resent when it changes (FOV, count). */
    private static final Map<UUID, FpvPayloads.CameraView> SHOWN = new HashMap<>();

    /**
     * Players whose camera island outlives their local view, by player, until this server tick: the view went remote
     * and the client keeps drawing the local one while the remote level fills behind it.
     */
    private static final Map<UUID, Long> LINGER = new HashMap<>();
    /** Ticks an island stays after the view goes from local to remote. */
    public static final int ISLAND_LINGER_TICKS = 60;

    /** Streaming failures of each session; entries leave with their session. */
    private static final Map<UUID, FailureBudget> FAILURES = new HashMap<>();
    /** How many times a session may lose its stream and try again. */
    public static final int STREAM_RETRIES = 3;

    private static MinecraftServer server;

    public static final int DEFAULT_TRANSITION_MILLIS = 1_000;
    /** The least time the signal screen stays up when a view opens. Kept in memory only. */
    private static int transitionMillis = DEFAULT_TRANSITION_MILLIS;

    private FpvService() {
    }

    public static int transitionMillis() {
        return transitionMillis;
    }

    /** Applies to the views opened from now on, until the server stops. */
    public static void setTransitionMillis(int millis) {
        transitionMillis = Math.max(0, millis);
    }

    /** Connects to the FPV session manager. Called once, from the mod constructor. */
    public static void register() {
        SessionRegistry.fpv().addListener(FpvService::stateChanged);
    }

    /**
     * Opens an FPV session for {@code player} on {@code rcuId}.
     *
     * @param cameraIndex the camera to start with, in the installation's stable order; {@code null} for the first
     * @param diagnostic  opened by the diagnostic command, which needs no goggles (plan phase 5)
     */
    public static SessionService.Outcome start(MinecraftServer current, ServerPlayer player, UUID rcuId,
                                               @Nullable Integer cameraIndex, boolean diagnostic) {
        server = current;
        if (player.isSpectator()) {
            return SessionService.Outcome.DENIED;
        }
        // An identity retired by a merge stands for the survivor (D06).
        UUID target = RcuRegistry.resolve(current, rcuId);
        // One observation at a time per player (PRD 9.5): a new one replaces the previous.
        SessionRegistry.fpv().closeWhere(session -> session.intent().playerId().equals(player.getUUID()),
                CloseReason.VOLUNTARY);
        if (SessionRegistry.fpv().size() >= LoadingConfig.maxFpvSessions()) {
            return SessionService.Outcome.LIMIT_REACHED;
        }
        UseIntent intent = new UseIntent(SessionKind.FPV, player.getUUID(), target, null, diagnostic);
        Optional<RcuEntry> entry = PermissionService.entry(current, target);
        if (entry.isPresent() && RcuRegistry.isReady(current, entry.get())
                && CameraRegistry.camerasOf(current, entry.get()).isEmpty()
                && SessionService.refusalFor(current, player, intent) == null) {
            return SessionService.Outcome.NO_CAMERA;
        }
        SessionService.Result result = SessionService.open(current, player, intent);
        if (!result.succeeded()) {
            return result.outcome();
        }
        UUID session = result.sessionId();
        entry.flatMap(found -> cameraAt(current, found, cameraIndex == null ? 0 : cameraIndex))
                .ifPresent(camera -> SELECTED.put(session, camera.id()));
        if (cameraIndex != null) {
            PENDING_INDEX.put(session, cameraIndex);
        }
        if (PermissionService.entry(current, target).map(found -> RcuRegistry.isReady(current, found)).orElse(false)) {
            SessionRegistry.fpv().advance(session, SessionState.ACTIVE, current.getTickCount());
        }
        return SessionService.Outcome.OPENED;
    }

    /** The camera index asked for at start, applied when a loading installation becomes active. */
    private static final Map<UUID, Integer> PENDING_INDEX = new HashMap<>();

    /**
     * The FPV key (PRD 10.2): ends the player's observation if there is one, otherwise starts one on the RCU the
     * worn goggles are bound to. Wearing the goggles alone opens nothing and loads nothing (PRD 8.5).
     */
    public static void toggle(MinecraftServer current, ServerPlayer player) {
        server = current;
        if (!sessionsOf(player.getUUID()).isEmpty()) {
            stop(player);
            return;
        }
        UUID rcu = FpvGoggles.wornBinding(player);
        if (rcu == null) {
            tell(player, Component.translatable(FpvGoggles.worn(player).isEmpty()
                    ? SessionService.Outcome.NO_GOGGLES.translationKey()
                    : "message.create_rc.fpv.unbound_goggles"));
            GogglesPoseService.refused(player);
            return;
        }
        SessionService.Outcome outcome = start(current, player, rcu, null, false);
        if (outcome != SessionService.Outcome.OPENED) {
            tell(player, Component.translatable(outcome.translationKey()));
            GogglesPoseService.refused(player);
        }
    }

    /** The player stopped observing. */
    public static void stop(ServerPlayer player) {
        SessionRegistry.fpv().closeWhere(session -> session.intent().playerId().equals(player.getUUID()),
                CloseReason.VOLUNTARY);
    }

    /** A report from the client: still watching, or asked to stop. */
    public static void activity(ServerPlayer player, FpvPayloads.Activity.Action action) {
        MinecraftServer current = player.getServer();
        if (current == null) {
            return;
        }
        server = current;
        switch (action) {
            case HEARTBEAT -> heartbeat(current, player);
            case STOP -> stop(player);
            case TOGGLE -> toggle(current, player);
            case CAMERA_PREVIOUS -> cycle(current, player, -1);
            case CAMERA_NEXT -> cycle(current, player, 1);
        }
    }

    public static void heartbeat(MinecraftServer current, ServerPlayer player) {
        for (Session session : sessionsOf(player.getUUID())) {
            SessionRegistry.remember(session.id(), player);
            SessionRegistry.fpv().touch(session.id(), current.getTickCount());
        }
    }

    /**
     * Selects another camera of the same installation, {@code step} positions away in the stable order,
     * wrapping around. Used by the camera keys (phase 7). Returns the new index, or -1 when nothing changed.
     */
    public static int cycle(MinecraftServer current, ServerPlayer player, int step) {
        for (Session session : sessionsOf(player.getUUID())) {
            Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
            if (entry.isEmpty() || session.state() != SessionState.ACTIVE) {
                continue;
            }
            List<CameraRegistry.CameraRef> cameras = CameraRegistry.camerasOf(current, entry.get());
            if (cameras.size() < 2) {
                return -1;
            }
            int index = Math.max(0, indexOf(cameras, SELECTED.get(session.id())));
            int next = Math.floorMod(index + step, cameras.size());
            select(current, session, cameras, next);
            return next;
        }
        return -1;
    }

    /** Whether the view of a session is local now: drawn by the client's own level, with no stream. */
    public static boolean isLocalView(UUID session) {
        return LOCAL.contains(session);
    }

    /** The camera a session observes now, if any. */
    public static Optional<UUID> selectedCamera(UUID session) {
        return Optional.ofNullable(SELECTED.get(session));
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer current = event.getServer();
        server = current;
        long now = current.getTickCount();
        for (Session session : SessionRegistry.fpv().sessions()) {
            if (!stillAllowed(current, session)) {
                continue;
            }
            switch (session.state()) {
                case ACTIVE -> check(current, session, now);
                case INTERRUPTED -> tryReconnect(current, session);
                default -> {
                    // CONNECTING and LOADING are advanced by start() and LoadingService. A link lost while waiting
                    // for the installation ends the wait.
                    if (outOfRange(current, session)) {
                        loseSignal(current, session);
                    }
                }
            }
        }
        RemoteViewTracker.INSTANCE.tick(current).forEach(id -> trackingFailed(current, id));
        // Safety net for a transition that missed its island: it lives only with a live session or its linger.
        FpvIslands.retainOnly(player -> LINGER.containsKey(player) || isObserving(player));
        if (now % FpvPayloads.Status.INTERVAL_TICKS == 0) {
            for (Session session : SessionRegistry.fpv().sessions()) {
                ServerPlayer player = playerOf(current, session);
                if (player != null) {
                    sendStatus(current, player, session);
                }
            }
        }
    }

    /**
     * No inventory opens while the player observes (PRD 10.3). The client refuses the screen first; this closes
     * any container the server opened anyway, for example from a block the body still touches.
     */
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && isObserving(player.getUUID())) {
            player.closeContainer();
            tell(player, Component.translatable("message.create_rc.fpv.inventory_blocked"));
        }
    }

    /**
     * The player's level was replaced on the client, which drops the remote context with it: the view is closed
     * and opened again on the next tick, while the session's intent still holds (PRD 14.3).
     */
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        restartViews(event.getEntity().getUUID());
    }

    /** A respawn without death, as when leaving the End. A death closes the sessions before this. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        restartViews(event.getEntity().getUUID());
    }

    private static void restartViews(UUID player) {
        MinecraftServer current = server;
        if (current == null) {
            return;
        }
        for (Session session : sessionsOf(player)) {
            SessionRegistry.fpv().interrupt(session.id(), InterruptCause.DIMENSION_CHANGED, current.getTickCount());
        }
    }

    /**
     * The stream of a session failed. It is retried like any transient interruption, but only so many times, so
     * that a view that cannot be sent ends instead of reopening for ever.
     */
    public static void trackingFailed(MinecraftServer current, UUID session) {
        server = current;
        if (SessionRegistry.fpv().find(session).isEmpty()) {
            return;
        }
        if (FAILURES.computeIfAbsent(session, id -> new FailureBudget(STREAM_RETRIES)).fail()) {
            SessionRegistry.fpv().close(session, CloseReason.DESTINATION_LOST);
            return;
        }
        SessionRegistry.fpv().interrupt(session, InterruptCause.TRACKING_LOST, current.getTickCount());
    }

    /** Whether the player has an active FPV view right now. */
    public static boolean isObserving(UUID player) {
        return sessionsOf(player).stream().anyMatch(session -> session.state() == SessionState.ACTIVE);
    }

    /** Whether the player has an active FPV view of the installation {@code rcuId} right now. */
    public static boolean isObserving(UUID player, UUID rcuId) {
        return sessionsOf(player).stream().anyMatch(session -> session.state() == SessionState.ACTIVE
                && session.intent().rcuId().equals(rcuId));
    }

    /** Whether the player has an FPV session in any state, so their goggles are over the eyes. */
    public static boolean hasSession(UUID player) {
        return sessionsOf(player).stream().anyMatch(session -> session.state() != SessionState.CLOSED);
    }

    /** The installation the player has an FPV session on, in any state; empty without one. */
    public static Optional<UUID> observedRcu(UUID player) {
        return sessionsOf(player).stream().map(session -> session.intent().rcuId()).findFirst();
    }

    public static void onServerStopping(MinecraftServer current) {
        RemoteViewTracker.INSTANCE.clear(current);
        FpvIslands.clear(current);
        LINGER.clear();
        SELECTED.clear();
        SHOWN.clear();
        LOCAL.clear();
        DECIDED.clear();
        PENDING_INDEX.clear();
        FAILURES.clear();
        transitionMillis = DEFAULT_TRANSITION_MILLIS;
        server = null;
    }

    /* Checks. */

    /**
     * Closes a session whose player is gone or may not use it any more, in any state: one still loading or
     * interrupted must not keep a vehicle loaded for them. Returns whether it is still open.
     */
    private static boolean stillAllowed(MinecraftServer current, Session session) {
        ServerPlayer player = playerOf(current, session);
        if (player == null) {
            SessionRegistry.fpv().close(session.id(), CloseReason.LOGOUT);
            return false;
        }
        SessionService.Outcome refusal = SessionService.refusalFor(current, player, session.intent());
        if (refusal != null) {
            SessionRegistry.fpv().close(session.id(), closeReasonFor(refusal));
            return false;
        }
        return true;
    }

    private static void check(MinecraftServer current, Session session, long now) {
        UUID id = session.id();
        ServerPlayer player = playerOf(current, session);
        Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
        // Recomputed on every check, so a changed or removed antenna takes effect on the next tick. Leaving the range
        // interrupts the view; the pilot of this player loses the extended link with it (PilotLink follows the view).
        if (outOfRange(current, session)) {
            loseSignal(current, session);
            return;
        }
        if (entry.isEmpty() || !RcuRegistry.isReady(current, entry.get())) {
            SessionRegistry.fpv().interrupt(id, InterruptCause.DESTINATION_UNLOADED, now);
            return;
        }
        List<CameraRegistry.CameraRef> cameras = CameraRegistry.camerasOf(current, entry.get());
        int index = indexOf(cameras, SELECTED.get(id));
        if (index < 0) {
            if (cameras.isEmpty()) {
                SessionRegistry.fpv().interrupt(id, InterruptCause.CAMERA_UNAVAILABLE, now);
                return;
            }
            // The selected camera is gone: the next available one takes its place (PRD 15.3).
            select(current, session, cameras, 0);
            index = 0;
        }
        CameraRegistry.CameraRef camera = cameras.get(index);
        ServerLevel level = current.getLevel(camera.dimension());
        if (level == null) {
            SessionRegistry.fpv().interrupt(id, InterruptCause.CAMERA_UNAVAILABLE, now);
            return;
        }
        // A changed field of view or camera count reaches the client without a new start.
        showView(player, session, view(camera, index, cameras.size()));
        follow(player, session, level, camera, view(camera, index, cameras.size()));
    }

    /** An interrupted session comes back by itself once its installation and a camera are available again. */
    private static void tryReconnect(MinecraftServer current, Session session) {
        ServerPlayer player = playerOf(current, session);
        Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
        if (player == null || entry.isEmpty()) {
            return;
        }
        // Whatever interrupted it, out of range it now waits for the range, with no time limit.
        if (outOfRange(current, session)) {
            loseSignal(current, session);
            return;
        }
        if (session.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE) {
            // Back in range: the installation is asked for again, and the session loads it like any other. A camera
            // is looked for once it is there.
            if (LoadingService.resume(current, session)) {
                SessionService.reconnect(current, player, session.id());
            }
            return;
        }
        if (RcuRegistry.isReady(current, entry.get()) && !CameraRegistry.camerasOf(current, entry.get()).isEmpty()) {
            SessionService.reconnect(current, player, session.id());
        }
    }

    private static boolean outOfRange(MinecraftServer current, Session session) {
        ServerPlayer player = playerOf(current, session);
        return player != null && RemoteReach.fpvLink(current, player, session.intent().rcuId()).outOfRange();
    }

    /** The view is out of range: it waits for the link, and keeps nothing loaded meanwhile. */
    private static void loseSignal(MinecraftServer current, Session session) {
        LoadingService.suspend(current, session);
        SessionRegistry.fpv().loseRange(session.id(), current.getTickCount());
    }

    /* State changes. */

    private static void stateChanged(Session session, SessionState previous) {
        MinecraftServer current = server;
        UUID id = session.id();
        boolean wasActive = previous == SessionState.ACTIVE;
        boolean isActive = session.state() == SessionState.ACTIVE;
        boolean closed = session.state() == SessionState.CLOSED;
        UUID previousCamera = SELECTED.get(id);
        if (closed) {
            SELECTED.remove(id);
            SHOWN.remove(id);
            LOCAL.remove(id);
            DECIDED.remove(id);
            PENDING_INDEX.remove(id);
            FAILURES.remove(id);
        }
        if (current == null) {
            return;
        }
        ServerPlayer player = playerOf(current, session);
        if (closed || wasActive && !isActive) {
            UUID observer = session.intent().playerId();
            LINGER.remove(observer);
            FpvIslands.remove(observer, closed ? "the session closed" : "the view ended");
        }
        if (isActive && !wasActive) {
            if (player != null && openView(current, player, session)) {
                return;
            }
            // Nothing to show yet; the next check interrupts or closes it with the right cause.
        } else if (wasActive && !isActive) {
            RemoteViewTracker.INSTANCE.close(id);
            LOCAL.remove(id);
            DECIDED.remove(id);
            refreshObserving(current, previousCamera);
        }
        if (player == null) {
            return;
        }
        if (wasActive && !isActive || closed) {
            // Sent on every close, even of a session that never showed anything, so the client can drop any
            // view it was about to open for it: a late answer never reopens a cancelled session.
            PacketDistributor.sendToPlayer(player, new FpvPayloads.Stop(id));
            SHOWN.remove(id);
            LOCAL.remove(id);
        }
        sendStatus(current, player, session);
        feedback(player, session);
    }

    /**
     * Why a session ended, in the action bar (PRD 15). The states before the end are shown by the HUD, from
     * {@link FpvPayloads.Status}.
     */
    private static void feedback(ServerPlayer player, Session session) {
        switch (session.state()) {
            case CLOSED -> session.closeReason()
                    .filter(reason -> reason != CloseReason.VOLUNTARY && reason != CloseReason.LOGOUT
                            && reason != CloseReason.SERVER_STOPPING)
                    .ifPresent(reason -> tell(player, Component.translatable("message.create_rc.fpv.closed",
                            Component.translatable("message.create_rc.fpv.reason." + reason.name().toLowerCase(Locale.ROOT)))));
            default -> {
                // Shown by the HUD.
            }
        }
    }

    private static void tell(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    private static boolean openView(MinecraftServer current, ServerPlayer player, Session session) {
        UUID id = session.id();
        Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
        if (entry.isEmpty()) {
            return false;
        }
        List<CameraRegistry.CameraRef> cameras = CameraRegistry.camerasOf(current, entry.get());
        if (cameras.isEmpty()) {
            return false;
        }
        int index = indexOf(cameras, SELECTED.get(id));
        if (index < 0) {
            Integer asked = PENDING_INDEX.remove(id);
            index = asked == null ? 0 : Math.floorMod(asked, cameras.size());
        }
        CameraRegistry.CameraRef camera = cameras.get(index);
        SELECTED.put(id, camera.id());
        ServerLevel level = current.getLevel(camera.dimension());
        if (level == null) {
            return false;
        }
        int radius = Math.max(2, Math.min(LoadingConfig.fpvViewDistance(), player.requestedViewDistance()));
        FpvPayloads.CameraView shown = view(camera, index, cameras.size());
        // Before the view, so the transition is already up when the first remote frame could be drawn.
        sendStatus(current, player, session);
        boolean local = decideLocal(player, session, level, camera, false);
        if (local) {
            // The island first: its chunks are on their way before the client is told to draw them.
            keepIsland(player, level, camera, current.getTickCount());
        }
        sendStart(player, id, level, radius, shown, local);
        SHOWN.put(id, shown);
        if (local) {
            LOCAL.add(id);
        } else {
            LOCAL.remove(id);
            // Only a camera on a sublevel may load chunks around itself; a static installation never is (PRD 8.7).
            RemoteViewTracker.INSTANCE.open(id, player, level, worldLens(level, camera), radius,
                    camera.sublevel() != null);
        }
        refreshObserving(current, camera.id());
        return true;
    }

    private static void sendStart(ServerPlayer player, UUID id, ServerLevel level, int radius,
                                  FpvPayloads.CameraView shown, boolean local) {
        PacketDistributor.sendToPlayer(player, new FpvPayloads.Start(id, level.dimension(),
                level.dimensionTypeRegistration().unwrapKey().orElseThrow(),
                BiomeManager.obfuscateSeed(level.getSeed()), radius, shown, local, level.isFlat()));
    }

    /**
     * Whether the view of this camera is local now (see {@link LocalViewRule}), with one INFO line when the mode
     * is decided for the first time or changes. A local view draws the camera with the player's own level, through
     * the island of chunks the server adds around the camera.
     */
    private static boolean decideLocal(ServerPlayer player, Session session, ServerLevel level,
                                       CameraRegistry.CameraRef camera, boolean currentlyLocal) {
        Vec3 lens = worldLens(level, camera);
        int cameraX = Mth.floor(lens.x) >> 4;
        int cameraZ = Mth.floor(lens.z) >> 4;
        ChunkPos body = player.chunkPosition();
        boolean enabled = LoadingConfig.fpvLocalView();
        boolean sameDimension = level.dimension().equals(player.level().dimension());
        int maxDistance = LoadingConfig.fpvLocalViewMaxDistance();
        boolean local = LocalViewRule.local(enabled, sameDimension, cameraX, cameraZ, body.x, body.z, maxDistance,
                currentlyLocal);
        UUID id = session.id();
        // Logged when it changes, and once when the view opens (the caller passes false then, so a first remote
        // decision is logged too through the DECIDED guard).
        if (local != currentlyLocal || !DECIDED.contains(id)) {
            DECIDED.add(id);
            LOGGER.info("FPV session {} view is {}: camera chunk {},{} player chunk {},{} limit {} chunks{}",
                    id, local ? "local" : "remote", cameraX, cameraZ, body.x, body.z, maxDistance,
                    enabled ? "" : " (fpv.localView off)");
        }
        return local;
    }

    /** Opens or moves the camera island of a local view (and holds its loading ticket, on a sublevel). */
    private static void keepIsland(ServerPlayer player, ServerLevel level, CameraRegistry.CameraRef camera, long tick) {
        int radius = Math.max(2, Math.min(LoadingConfig.fpvViewDistance(), player.requestedViewDistance()));
        FpvIslands.update(player, level, worldLens(level, camera), radius, camera.sublevel() != null, tick);
    }

    /** Sessions whose mode was logged at least once. */
    private static final Set<UUID> DECIDED = new HashSet<>();

    /**
     * Keeps the stream of an active session in step with the camera: moves the tracker while the view is remote,
     * and switches between local and remote, with a new {@code Start}, when the camera crosses the player's area.
     */
    private static void follow(ServerPlayer player, Session session, ServerLevel level,
                               CameraRegistry.CameraRef camera, FpvPayloads.CameraView view) {
        UUID id = session.id();
        UUID observer = player.getUUID();
        long tick = level.getServer().getTickCount();
        boolean wasLocal = LOCAL.contains(id);
        boolean local = decideLocal(player, session, level, camera, wasLocal);
        int radius = Math.max(2, Math.min(LoadingConfig.fpvViewDistance(), player.requestedViewDistance()));
        if (local) {
            LINGER.remove(observer);
            // Before the Start, so the client knows the island when it is told to draw it.
            keepIsland(player, level, camera, tick);
            if (!wasLocal) {
                sendStart(player, id, level, radius, view, true);
                SHOWN.put(id, view);
                LOCAL.add(id);
                RemoteViewTracker.INSTANCE.close(id);
            }
            return;
        }
        if (wasLocal) {
            sendStart(player, id, level, radius, view, false);
            SHOWN.put(id, view);
            LOCAL.remove(id);
            RemoteViewTracker.INSTANCE.open(id, player, level, worldLens(level, camera), radius,
                    camera.sublevel() != null);
            if (level.dimension().equals(player.level().dimension())) {
                LINGER.put(observer, tick + ISLAND_LINGER_TICKS);
            }
        } else {
            RemoteViewTracker.INSTANCE.move(id, level, worldLens(level, camera), camera.sublevel() != null);
        }
        Long until = LINGER.get(observer);
        if (until != null) {
            if (tick >= until || !level.dimension().equals(player.level().dimension())) {
                LINGER.remove(observer);
                FpvIslands.remove(observer, "the remote view took over");
            } else {
                keepIsland(player, level, camera, tick);
            }
        }
    }

    private static void select(MinecraftServer current, Session session, List<CameraRegistry.CameraRef> cameras,
                               int index) {
        CameraRegistry.CameraRef camera = cameras.get(index);
        UUID previous = SELECTED.put(session.id(), camera.id());
        if (camera.id().equals(previous) || session.state() != SessionState.ACTIVE) {
            return;
        }
        refreshObserving(current, previous);
        refreshObserving(current, camera.id());
        ServerPlayer player = playerOf(current, session);
        if (player != null) {
            showView(player, session, view(camera, index, cameras.size()));
        }
        ServerLevel level = current.getLevel(camera.dimension());
        if (level != null && player != null) {
            follow(player, session, level, camera, view(camera, index, cameras.size()));
        }
    }

    /** Updates {@link FpvCameraBlock#OBSERVING} so the tally LED tracks live observers. */
    private static void refreshObserving(MinecraftServer current, @Nullable UUID cameraId) {
        if (cameraId == null) {
            return;
        }
        boolean active = SessionRegistry.fpv().sessions().stream()
                .anyMatch(session -> session.state() == SessionState.ACTIVE && cameraId.equals(SELECTED.get(session.id())));
        CameraRegistry.find(current, cameraId).ifPresent(ref -> {
            ServerLevel level = current.getLevel(ref.dimension());
            BlockState state = level == null ? null : LoadedBlocks.state(level, ref.pos());
            if (state != null && state.hasProperty(FpvCameraBlock.OBSERVING) && state.getValue(FpvCameraBlock.OBSERVING) != active) {
                level.setBlock(ref.pos(), state.setValue(FpvCameraBlock.OBSERVING, active), Block.UPDATE_CLIENTS);
            }
        });
    }

    /** Tells the client about the camera it observes, unless it already has exactly this view. */
    private static void showView(ServerPlayer player, Session session, FpvPayloads.CameraView view) {
        if (!view.equals(SHOWN.get(session.id()))) {
            SHOWN.put(session.id(), view);
            PacketDistributor.sendToPlayer(player, new FpvPayloads.Camera(session.id(), view));
        }
    }

    /** The HUD's view of a session (PRD 12.2): state, the installation's speed, and whether the player pilots it. */
    public static FpvPayloads.Status status(MinecraftServer current, Session session) {
        FpvSignal signal = FpvSignal.of(session.state(), session.interruptCause(), session.closeReason());
        UUID player = session.intent().playerId();
        UUID rcu = session.intent().rcuId();
        boolean piloting = SessionRegistry.pilot().anyMatch(pilot -> pilot.state() == SessionState.ACTIVE
                && pilot.intent().playerId().equals(player) && pilot.intent().rcuId().equals(rcu));
        float speed = signal == FpvSignal.CONNECTED ? speedOf(current, session) : -1F;
        ServerPlayer observer = playerOf(current, session);
        RemoteReach.FpvLink link = observer == null ? RemoteReach.FpvLink.UNKNOWN : RemoteReach.fpvLink(current, observer, rcu);
        return new FpvPayloads.Status(session.id(), signal.ordinal(), speed, piloting, transitionMillis,
                link.quality().percent(), link.quality().bars(), link.quality().warning(), link.outOfRange(),
                link.noAntenna(), gpsOf(current, observer, rcu, signal),
                RcuRegistry.nameOf(current, rcu));
    }

    /**
     * The GPS of the installation. Its position goes out only with a connected view, so a lost link never tells where
     * the installation went; the HUD keeps the last one (PLANO-HUD-E-GPS D2).
     */
    private static GpsReport gpsOf(MinecraftServer current, @Nullable ServerPlayer observer, UUID rcu,
                                   FpvSignal signal) {
        Optional<RcuEntry> entry = PermissionService.entry(current, rcu);
        if (entry.isEmpty() || !entry.get().gps()) {
            return GpsReport.NONE;
        }
        if (signal != FpvSignal.CONNECTED || observer == null) {
            return GpsReport.NO_FIX;
        }
        boolean sameDimension = entry.get().location().dimension()
                .equals(observer.level().dimension().location().toString());
        return RemoteReach.worldPositionOf(current, rcu, observer.getY())
                .map(position -> new GpsReport(true, new GpsFix(position.x, position.y, position.z, sameDimension)))
                .orElse(GpsReport.NO_FIX);
    }

    private static void sendStatus(MinecraftServer current, ServerPlayer player, Session session) {
        PacketDistributor.sendToPlayer(player, status(current, session));
    }

    /**
     * The speed of the sublevel holding the observed camera, in blocks per second, from its rigid body (PRD
     * 12.2). Negative for a static camera, or when the body cannot be read.
     */
    private static float speedOf(MinecraftServer current, Session session) {
        UUID selected = SELECTED.get(session.id());
        if (selected == null) {
            return -1F;
        }
        Optional<CameraRegistry.CameraRef> camera = CameraRegistry.find(current, selected);
        if (camera.isEmpty() || camera.get().sublevel() == null) {
            return -1F;
        }
        ServerLevel level = current.getLevel(camera.get().dimension());
        SubLevelContainer container = level == null ? null : SubLevelContainer.getContainer(level);
        if (container == null || !(container.getSubLevel(camera.get().sublevel()) instanceof ServerSubLevel subLevel)) {
            return -1F;
        }
        try {
            RigidBodyHandle body = RigidBodyHandle.of(subLevel);
            return body == null ? -1F : (float) body.getLinearVelocity().length();
        } catch (RuntimeException failure) {
            return -1F;
        }
    }

    /* Helpers. */

    static FpvPayloads.CameraView view(CameraRegistry.CameraRef camera, int index, int count) {
        return new FpvPayloads.CameraView(camera.id(), camera.sublevel(), camera.pos(), camera.facing(), camera.fov(),
                index, count);
    }

    /** Where the lens is in the world now: through the sublevel's pose, or the block itself when static. */
    public static Vec3 worldLens(ServerLevel level, CameraRegistry.CameraRef camera) {
        Direction facing = camera.facing();
        Vector3d lens = CameraPose.lensPosition(camera.pos().getX(), camera.pos().getY(), camera.pos().getZ(),
                facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vec3 local = new Vec3(lens.x, lens.y, lens.z);
        if (camera.sublevel() == null) {
            return local;
        }
        if (SubLevelContainer.getContainer(level).getSubLevel(camera.sublevel()) instanceof ServerSubLevel subLevel) {
            return subLevel.logicalPose().transformPosition(local);
        }
        return local;
    }

    private static int indexOf(List<CameraRegistry.CameraRef> cameras, @Nullable UUID camera) {
        if (camera == null) {
            return -1;
        }
        for (int i = 0; i < cameras.size(); i++) {
            if (cameras.get(i).id().equals(camera)) {
                return i;
            }
        }
        return -1;
    }

    private static Optional<CameraRegistry.CameraRef> cameraAt(MinecraftServer current, RcuEntry entry, int index) {
        List<CameraRegistry.CameraRef> cameras = CameraRegistry.camerasOf(current, entry);
        return cameras.isEmpty() ? Optional.empty() : Optional.of(cameras.get(Math.floorMod(index, cameras.size())));
    }

    private static List<Session> sessionsOf(UUID player) {
        return SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player))
                .toList();
    }

    @Nullable
    private static ServerPlayer playerOf(MinecraftServer current, Session session) {
        ServerPlayer player = current.getPlayerList().getPlayer(session.intent().playerId());
        return player != null ? player : SessionRegistry.holderOf(session.id()).orElse(null);
    }

    private static CloseReason closeReasonFor(SessionService.Outcome refusal) {
        return switch (refusal) {
            case UNKNOWN_RCU -> CloseReason.RCU_DESTROYED;
            case DENIED -> CloseReason.ACCESS_REVOKED;
            case PROTECTED -> CloseReason.PROTECTED_AREA;
            case NOT_PAIRED -> CloseReason.ITEM_CHANGED;
            default -> CloseReason.EQUIPMENT_REMOVED;
        };
    }
}
