package com.radaeli.create_rc.fpv;

import com.radaeli.create_rc.fpv.camera.CameraPose;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.loading.LoadingConfig;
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
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 *     <li>The client proves it is still watching with heartbeats, like a pilot.</li>
 * </ul>
 *
 * <p>Server thread only.
 */
public final class FpvService {
    /** The camera each open session observes, by session. Entries leave with their session. */
    private static final Map<UUID, UUID> SELECTED = new HashMap<>();

    private static MinecraftServer server;

    private FpvService() {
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
        // One observation at a time per player (PRD 9.5): a new one replaces the previous.
        SessionRegistry.fpv().closeWhere(session -> session.intent().playerId().equals(player.getUUID()),
                CloseReason.VOLUNTARY);
        if (SessionRegistry.fpv().size() >= LoadingConfig.maxFpvSessions()) {
            return SessionService.Outcome.LIMIT_REACHED;
        }
        UseIntent intent = new UseIntent(SessionKind.FPV, player.getUUID(), rcuId, null, diagnostic);
        Optional<RcuEntry> entry = PermissionService.entry(current, rcuId);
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
        if (PermissionService.entry(current, rcuId).map(found -> RcuRegistry.isReady(current, found)).orElse(false)) {
            SessionRegistry.fpv().advance(session, SessionState.ACTIVE, current.getTickCount());
        }
        return SessionService.Outcome.OPENED;
    }

    /** The camera index asked for at start, applied when a loading installation becomes active. */
    private static final Map<UUID, Integer> PENDING_INDEX = new HashMap<>();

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

    /** The camera a session observes now, if any. */
    public static Optional<UUID> selectedCamera(UUID session) {
        return Optional.ofNullable(SELECTED.get(session));
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer current = event.getServer();
        server = current;
        long now = current.getTickCount();
        for (Session session : SessionRegistry.fpv().sessions()) {
            switch (session.state()) {
                case ACTIVE -> check(current, session, now);
                case INTERRUPTED -> tryReconnect(current, session);
                default -> {
                    // CONNECTING and LOADING are advanced by start() and LoadingService.
                }
            }
        }
        RemoteViewTracker.INSTANCE.tick(current);
    }

    public static void onServerStopping(MinecraftServer current) {
        RemoteViewTracker.INSTANCE.clear(current);
        SELECTED.clear();
        PENDING_INDEX.clear();
        server = null;
    }

    /* Checks. */

    private static void check(MinecraftServer current, Session session, long now) {
        UUID id = session.id();
        ServerPlayer player = playerOf(current, session);
        if (player == null) {
            SessionRegistry.fpv().close(id, CloseReason.LOGOUT);
            return;
        }
        SessionService.Outcome refusal = SessionService.refusalFor(current, player, session.intent());
        if (refusal != null) {
            SessionRegistry.fpv().close(id, closeReasonFor(refusal));
            return;
        }
        Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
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
        RemoteViewTracker.INSTANCE.move(id, level, worldLens(level, camera));
    }

    /** An interrupted session comes back by itself once its installation and a camera are available again. */
    private static void tryReconnect(MinecraftServer current, Session session) {
        ServerPlayer player = playerOf(current, session);
        Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
        if (player == null || entry.isEmpty() || !RcuRegistry.isReady(current, entry.get())
                || CameraRegistry.camerasOf(current, entry.get()).isEmpty()) {
            return;
        }
        SessionService.reconnect(current, player, session.id());
    }

    /* State changes. */

    private static void stateChanged(Session session, SessionState previous) {
        MinecraftServer current = server;
        UUID id = session.id();
        boolean wasActive = previous == SessionState.ACTIVE;
        boolean isActive = session.state() == SessionState.ACTIVE;
        if (session.state() == SessionState.CLOSED) {
            SELECTED.remove(id);
            PENDING_INDEX.remove(id);
        }
        if (current == null || wasActive == isActive) {
            return;
        }
        ServerPlayer player = playerOf(current, session);
        if (isActive) {
            if (player == null || !openView(current, player, session)) {
                // Nothing to show yet; the next check interrupts or closes it with the right cause.
                return;
            }
        } else {
            RemoteViewTracker.INSTANCE.close(id);
            if (player != null) {
                PacketDistributor.sendToPlayer(player, new FpvPayloads.Stop(id));
            }
        }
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
        PacketDistributor.sendToPlayer(player, new FpvPayloads.Start(id, level.dimension(),
                level.dimensionTypeRegistration().unwrapKey().orElseThrow(),
                BiomeManager.obfuscateSeed(level.getSeed()), radius, view(camera, index, cameras.size())));
        // Only a camera on a sublevel may load chunks around itself; a static installation never is (PRD 8.7).
        RemoteViewTracker.INSTANCE.open(id, player, level, worldLens(level, camera), radius, camera.sublevel() != null);
        return true;
    }

    private static void select(MinecraftServer current, Session session, List<CameraRegistry.CameraRef> cameras,
                               int index) {
        CameraRegistry.CameraRef camera = cameras.get(index);
        UUID previous = SELECTED.put(session.id(), camera.id());
        if (camera.id().equals(previous) || session.state() != SessionState.ACTIVE) {
            return;
        }
        ServerPlayer player = playerOf(current, session);
        if (player != null) {
            PacketDistributor.sendToPlayer(player, new FpvPayloads.Camera(session.id(), view(camera, index, cameras.size())));
        }
        ServerLevel level = current.getLevel(camera.dimension());
        if (level != null) {
            RemoteViewTracker.INSTANCE.move(session.id(), level, worldLens(level, camera));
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
            default -> CloseReason.EQUIPMENT_REMOVED;
        };
    }
}
