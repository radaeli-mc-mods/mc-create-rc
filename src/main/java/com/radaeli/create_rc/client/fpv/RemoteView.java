package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.platform.Window;
import com.radaeli.create_rc.fpv.StreamCoverage;
import com.radaeli.create_rc.fpv.FailureBudget;
import com.radaeli.create_rc.fpv.camera.CameraPose;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FovSteps;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.stream.RemoteGear;
import com.radaeli.create_rc.integration.voxy.VoxyRemoteGate;
import com.radaeli.create_rc.fpv.net.RemoteBatchPayload;
import com.radaeli.create_rc.mixin.client.ClientPacketListenerAccessor;
import com.radaeli.create_rc.mixin.client.LevelRendererInvoker;
import com.radaeli.create_rc.mixin.client.MinecraftAccessor;
import com.radaeli.create_rc.mixin.client.SableRenderDataAccessor;
import com.radaeli.create_rc.mixin.client.SectionRenderDispatcherAccessor;
import com.radaeli.ruilib.client.animation.AnimatedValue;
import com.radaeli.ruilib.client.animation.AnimationClock;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.network.tcp.SableTCPPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * The client half of FPV (PRD 11.2–11.3; DISCOVERY section 6): the remote context, kept next to the player's own
 * level, and the virtual camera.
 *
 * <ul>
 *     <li>The remote context is a second {@link ClientLevel} with its own {@link LevelRenderer}, in the camera's
 *     dimension. The player's own level keeps receiving and applying its normal packets and keeps ticking, so
 *     the world around the body stays up to date (PRD 11.3).</li>
 *     <li>The remote renderer works within the streamed radius: its section grid, fog and view scale use that
 *     radius when the player's own render distance is larger (see {@link #clampRenderDistance}).</li>
 *     <li>The remote renderer outlives the views: it is built once, ahead of time while FPV Goggles are worn,
 *     and only its level changes from one view to the next. Building one loads shaders, which would otherwise
 *     stall every switch to the camera. Between views it holds no level, so no chunk stays in memory.</li>
 *     <li>Remote packets ({@link RemoteBatchPayload}) are applied to the remote level by pointing the connection
 *     and {@code Minecraft.level} at it for the duration of the batch. Sable payloads are handled through a
 *     packet context whose level is the remote level. A chunk the player's own level already holds arrives as
 *     a copy order and is copied locally instead of travelling again; if the copy fails, the server is asked
 *     to send it.</li>
 *     <li>Light from those chunks is applied a little at a time, as vanilla does, by the remote level's own tick
 *     and frames, with the connection pointed at the remote level (the queued light tasks read it).</li>
 *     <li>Both renderers share the game's pool of section compile buffers; while the view is open, the player's
 *     own renderer still uploads what it finished compiling, so it hands its buffers back to the pool (see
 *     {@link #releaseMainCompileBuffers}).</li>
 *     <li>While rendering, {@code Minecraft.level}, the connection's level and {@code Minecraft.levelRenderer}
 *     are swapped for the frame only, and the main camera takes the remote camera's pose at the end of its
 *     setup. The player entity is never moved (PRD 11.2). Everything is restored in a {@code finally}.</li>
 * </ul>
 *
 * <p>Until the camera's chunk (and, for a camera on a sublevel, the sublevel) has arrived, the normal view is
 * kept, so the player never sees an empty world. Client thread only.
 */
public final class RemoteView {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");

    private static final class Active {
        private final UUID session;
        /** The remote level, or, in local mode, the player's own level (never owned, never closed here). */
        private final ClientLevel level;
        /** The camera is inside what the player's own client holds: its own level and renderer draw the view. */
        private final boolean local;
        @Nullable
        private final RemotePacketContext context;
        private FpvPayloads.CameraView camera;
        private boolean warned;
        /** When the Start arrived, and whether a frame of this view has been shown yet (for the log). */
        private final long startedAt = System.nanoTime();
        private boolean shown;
        /** What the server said each player copy wears, by entity id ({@link RemoteGear}). */
        private final Int2ObjectMap<RemoteGear.Worn> gear = new Int2ObjectOpenHashMap<>();
        /** Ticks in a row the remote level may fail before the view is given up on (about five seconds). */
        private final FailureBudget failures = new FailureBudget(100);

        private Active(UUID session, ClientLevel level, boolean local, FpvPayloads.CameraView camera) {
            this.session = session;
            this.level = level;
            this.local = local;
            this.context = local ? null : new RemotePacketContext(level);
            this.camera = camera;
        }
    }

    /**
     * The head of the camera on screen, on its way to the angle the server last sent. It belongs to the camera and not
     * to an {@link Active}, so a view that takes over halfway through a turn goes on with it.
     */
    private static final class Head {
        private final UUID cameraId;
        private final AnimatedValue pitch = new AnimatedValue(FpvCameraRenderer.TURN_TICKS);
        private final AnimatedValue roll = new AnimatedValue(FpvCameraRenderer.TURN_TICKS);

        private Head(UUID cameraId) {
            this.cameraId = cameraId;
        }
    }

    @Nullable
    private static Head head;

    /** What a frame swapped, to put it back. */
    private record Swap(@Nullable ClientLevel level, @Nullable ClientLevel listening, @Nullable LevelRenderer renderer,
                        @Nullable HitResult hit, @Nullable Entity picked, boolean local) {
    }

    @Nullable
    private static Active active;
    /**
     * A remote view of the same session being filled behind the local one, which stays on screen until this one
     * holds and has compiled the camera's surroundings ({@link #warmPending}); then it takes over in one frame.
     */
    @Nullable
    private static Active pending;
    /**
     * A local view of the same session being made ready behind the remote one (the camera came back inside what
     * the player's own client holds): the remote view stays on screen until the camera's chunks have arrived in the
     * player's own level and their sections are compiled by the player's renderer, then this one takes over.
     */
    @Nullable
    private static Active pendingLocal;
    /** The streamed radius the pending local view was started with. */
    private static int pendingLocalRadius = 2;
    /** Set while the remote renderer prepares its sections for the pending view (render distance clamps apply). */
    private static boolean warming;
    /** Set while the player's own renderer prepares the sections of the pending local view. */
    private static boolean warmingLocal;
    /** Chunks around the camera's that must be present before the pending local view takes over. */
    private static final int LOCAL_READY_CHUNKS = 1;
    /** The pending local view waits this long for its camera's section to compile, once its chunks are there. */
    private static final long LOCAL_COMPILE_NANOS = 1_500_000_000L;
    /** After this long the pending local view takes over whatever is missing. */
    private static final long LOCAL_PATIENCE_NANOS = 8_000_000_000L;
    /** Share of the streamed square that must have arrived before the pending view takes over. */
    private static final float READY_COVERAGE = 0.97F;
    /** Sections compiled before it takes over: the camera's and this many more ahead along its look direction. */
    private static final int READY_AHEAD = 2;
    /** After this long the pending view takes over as soon as its camera can be placed, compiled or not. */
    private static final long PENDING_PATIENCE_NANOS = 4_000_000_000L;
    /** The remote renderer, kept between views; {@code null} until first needed or warmed. */
    @Nullable
    private static LevelRenderer renderer;
    /** Radius, in chunks, the server streams to the open view; the remote renderer never reaches further. */
    private static int viewRadius = 2;
    private static boolean installing;
    private static int rendererWidth;
    private static int rendererHeight;
    @Nullable
    private static Swap swap;
    /** The player turned the view off; starts already on their way are not shown until the server confirms. */
    private static boolean cancelled;

    private RemoteView() {
    }

    /** What a player of the remote level wears, or {@code null} for any other player. */
    @Nullable
    static RemoteGear.Worn gearOf(Player player) {
        Active current = active;
        // Local mode: the players are real ones and carry their own Curios sync.
        return current != null && !current.local && player.level() == current.level
                ? current.gear.get(player.getId()) : null;
    }

    /** Whether a remote view is open, whether or not it is ready to be shown yet. */
    public static boolean isOpen() {
        return active != null;
    }

    /** Whether a frame is being rendered from the remote camera right now. */
    public static boolean isRendering() {
        return swap != null;
    }

    /** Whether the remote renderer has been built, so that opening a view costs no shader loading. */
    public static boolean isWarm() {
        return renderer != null;
    }

    @Nullable
    public static UUID session() {
        Active current = active;
        return current == null ? null : current.session;
    }

    /** The field of view shown: the player's own override for this camera, or the camera's default (PRD 9.4). */
    public static float fov() {
        Active current = active;
        if (current == null) {
            return FovSteps.DEFAULT;
        }
        return FovSteps.effective(Math.round(current.camera.fov()), FovOverrides.get(current.camera.cameraId()));
    }

    /** The camera the open view observes, or {@code null} without one. */
    @Nullable
    public static FpvPayloads.CameraView camera() {
        Active current = active;
        return current == null ? null : current.camera;
    }

    /** Whether the open view can be shown: its camera's chunk (and sublevel, when on one) has arrived. */
    public static boolean isReady() {
        Active current = active;
        return current != null && pose(current, 0.0F) != null;
    }

    /** Whether {@code level} is the remote one (not the player's own). */
    public static boolean isRemoteLevel(Object level) {
        Active current = active;
        return current != null && !current.local && level == current.level;
    }

    /** Whether the section grid follows the camera: a frame drawn from it, or the pending view preparing. */
    public static boolean followsCamera() {
        return warming || warmingLocal || isRendering();
    }

    /** Whether {@code level} is the remote level being filled behind the local view: it is not heard yet. */
    public static boolean isPendingLevel(Object level) {
        Active waiting = pending;
        return waiting != null && level == waiting.level;
    }

    /** Whether the open view is a local one: drawn by the player's own level and renderer. */
    public static boolean isLocal() {
        Active current = active;
        return current != null && current.local;
    }

    /** Whether the frame being rendered right now is a local-mode one (own level, own renderer, camera pose). */
    public static boolean isLocalRendering() {
        Swap current = swap;
        return current != null && current.local();
    }

    /**
     * The share of the streamed square around the camera that has arrived, from 0 to 1, or -1 when the view is
     * not ready (StreamCoverage).
     */
    public static float coverage() {
        Active current = active;
        Pose pose = current == null ? null : pose(current, 0.0F);
        if (pose == null) {
            return -1F;
        }
        int chunkX = net.minecraft.util.Mth.floor(pose.position().x) >> 4;
        int chunkZ = net.minecraft.util.Mth.floor(pose.position().z) >> 4;
        if (current.local) {
            // A local view's chunks come from the player's own tracking: the body's area and the camera island,
            // both vanilla's rounded squares, so the coverage is counted in that shape.
            int radius = ChunkIsland.isActive() ? Math.min(viewRadius, ChunkIsland.radius()) : viewRadius;
            return StreamCoverage.fractionTracked(chunkX, chunkZ, Math.max(1, radius),
                    (x, z) -> current.level.getChunkSource().hasChunk(x, z));
        }
        return StreamCoverage.fraction(chunkX, chunkZ, viewRadius,
                (x, z) -> current.level.getChunkSource().hasChunk(x, z));
    }

    /* The renderer. */

    /** Whether {@code levelRenderer} is the remote one (not the player's own). */
    public static boolean isRemoteRenderer(Object levelRenderer) {
        return levelRenderer != null && levelRenderer == renderer;
    }

    /**
     * The render distance the remote view works with: the player's own, but never past the streamed radius.
     * Sizing the remote section grid by the player's setting (up to 32 chunks: some 100 000 sections, each with
     * its GPU buffers) cost seconds and gigabytes for chunks that never arrive.
     */
    public static int clampRenderDistance(int renderDistance) {
        if (isLocal()) {
            return renderDistance;
        }
        return Math.min(renderDistance, viewRadius);
    }

    /**
     * Whether the remote renderer is the one working: during a remote frame, or while it receives its level.
     * For code that cannot tell which {@code LevelRenderer} it serves (Sodium's world renderer).
     */
    public static boolean isRemoteContext() {
        return installing || warming || isRendering() && !isLocalRendering();
    }

    /** Builds the remote renderer ahead of the first view. Does nothing when it already exists. */
    public static void prewarm() {
        renderer(Minecraft.getInstance());
    }

    private static LevelRenderer renderer(Minecraft minecraft) {
        LevelRenderer current = renderer;
        if (current == null) {
            long built = System.nanoTime();
            current = new LevelRenderer(minecraft, minecraft.getEntityRenderDispatcher(),
                    minecraft.getBlockEntityRenderDispatcher(), minecraft.renderBuffers());
            current.onResourceManagerReload(minecraft.getResourceManager());
            Window window = minecraft.getWindow();
            rendererWidth = window.getWidth();
            rendererHeight = window.getHeight();
            renderer = current;
            LOGGER.info("Remote renderer built in {} ms", (System.nanoTime() - built) / 1_000_000L);
        }
        return current;
    }

    /** Resources were reloaded: the kept renderer reloads its shaders as the main one does. */
    public static void onResourcesReloaded(ResourceManager resources) {
        LevelRenderer current = renderer;
        if (current != null) {
            current.onResourceManagerReload(resources);
        }
    }

    /** Leaving the server: the view and the kept renderer go. */
    public static void release() {
        discard();
        LevelRenderer current = renderer;
        renderer = null;
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException failure) {
                LOGGER.warn("The remote renderer did not close cleanly", failure);
            }
        }
    }

    /* Payloads. */

    public static void start(FpvPayloads.Start start) {
        long received = System.nanoTime();
        LOGGER.info("Remote view start received: session {}, {}, radius {}, {}, renderer {}", start.session(),
                start.dimension().location(), start.radius(), start.local() ? "local" : "remote",
                renderer != null ? "warm" : "cold");
        if (cancelled) {
            LOGGER.info("Remote view start ignored: the view was cancelled locally");
            return;
        }
        Active shown = active;
        // The camera is leaving the player's area: the local view stays up while the remote one fills behind it.
        boolean behind = !start.local() && shown != null && shown.local && shown.session.equals(start.session());
        // The camera is back inside the player's area: the remote view stays up until the local one can show it.
        boolean ahead = start.local() && shown != null && !shown.local && shown.session.equals(start.session());
        if (behind || ahead) {
            discardPending();
        } else {
            discard();
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        ClientLevel physical = minecraft.level;
        if (connection == null || physical == null) {
            LOGGER.info("Remote view start dropped: no connection or level");
            return;
        }
        Holder<DimensionType> type = connection.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(start.dimensionType());
        // Flat as the server says: a flat world's horizon is at the bottom of the world, or the sky below the
        // horizon turns to the void's black whenever the camera is under sea level.
        ClientLevel.ClientLevelData data = new ClientLevel.ClientLevelData(physical.getDifficulty(),
                physical.getLevelData().isHardcore(), start.flat());
        if (start.local()) {
            // The camera is inside what this client already holds: its own level and renderer draw the view.
            Active opened = new Active(start.session(), physical, true, start.camera());
            if (ahead) {
                // The remote view keeps its own radius (it still draws); the local one needs none until it shows.
                pendingLocal = opened;
                pendingLocalRadius = Math.max(2, start.radius());
                LOGGER.info("Local view {} opened behind the remote view: {} ms since the start", start.session(),
                        (System.nanoTime() - received) / 1_000_000L);
                return;
            }
            viewRadius = Math.max(2, start.radius());
            active = opened;
            LOGGER.info("Local view {} opened (own level and renderer, no remote level): {} ms since the start",
                    start.session(), (System.nanoTime() - received) / 1_000_000L);
            return;
        }
        LevelRenderer levelRenderer = renderer(minecraft);
        // Set before the level, whose installation sizes the section grid from it.
        viewRadius = Math.max(2, start.radius());
        ClientLevel level = new ClientLevel(connection, data, start.dimension(), type, start.radius(), start.radius(),
                minecraft::getProfiler, levelRenderer, false, start.seedHash());
        installing = true;
        long installStart = System.nanoTime();
        try {
            // Voxy would build a second render system and break the player's Iris pipeline.
            VoxyRemoteGate.withoutVoxy(() -> levelRenderer.setLevel(level));
        } finally {
            installing = false;
        }
        long installed = System.nanoTime();
        Active opened = new Active(start.session(), level, false, start.camera());
        if (behind) {
            pending = opened;
        } else {
            active = opened;
        }
        LOGGER.info("Remote view {} opened{}: level installed in {} ms, {} ms since the start", start.session(),
                behind ? " behind the local view" : "", (installed - installStart) / 1_000_000L,
                (installed - received) / 1_000_000L);
    }

    public static void camera(FpvPayloads.Camera camera) {
        Active current = active;
        if (current != null && current.session.equals(camera.session())) {
            current.camera = camera.camera();
        }
        Active waiting = pending;
        if (waiting != null && waiting.session.equals(camera.session())) {
            waiting.camera = camera.camera();
        }
        Active local = pendingLocal;
        if (local != null && local.session.equals(camera.session())) {
            local.camera = camera.camera();
        }
    }

    public static void stop(FpvPayloads.Stop stop) {
        cancelled = false;
        Active current = active;
        if (current != null && current.session.equals(stop.session())) {
            discard();
        }
    }

    /** Applies a batch of remote packets to the remote level. Batches of other sessions are ignored. */
    public static void apply(RemoteBatchPayload batch) {
        Active current = active;
        if (current == null || current.local) {
            current = pending;
        }
        if (current == null || !current.session.equals(batch.session())) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        if (connection == null) {
            return;
        }
        ClientLevel physical = minecraft.level;
        ClientLevel listening = connection.getLevel();
        LongList missing = new LongArrayList();
        ((ClientPacketListenerAccessor) connection).createRc$setLevel(current.level);
        minecraft.level = current.level;
        try {
            for (RemoteBatchPayload.Message message : batch.messages()) {
                try {
                    handle(connection, physical, current, message, missing);
                } catch (RuntimeException failure) {
                    if (!current.warned) {
                        current.warned = true;
                        LOGGER.warn("A remote packet could not be applied; the view may be incomplete", failure);
                    }
                }
            }
        } finally {
            ((ClientPacketListenerAccessor) connection).createRc$setLevel(listening);
            minecraft.level = physical;
        }
        if (!missing.isEmpty()) {
            PacketDistributor.sendToServer(new FpvPayloads.ChunksMissing(current.session, missing.toLongArray()));
        }
    }

    private static void handle(ClientPacketListener connection, @Nullable ClientLevel physical, Active current,
                               RemoteBatchPayload.Message message, LongList missing) {
        switch (message) {
            case RemoteBatchPayload.Vanilla vanilla -> {
                @SuppressWarnings("unchecked")
                Packet<ClientGamePacketListener> packet = (Packet<ClientGamePacketListener>) vanilla.packet();
                packet.handle(connection);
            }
            case RemoteBatchPayload.Sable sable -> {
                if (current.context != null && sable.payload() instanceof SableTCPPacket packet) {
                    packet.handle(current.context);
                }
            }
            case RemoteBatchPayload.Gear gear -> current.gear.put(gear.entityId(), gear.worn());
            case RemoteBatchPayload.CopyChunk copy -> {
                if (!copyChunk(connection, physical, current, copy.chunk())) {
                    missing.add(copy.chunk());
                }
            }
        }
    }

    /**
     * Copies a chunk of the player's own level into the remote level, through the same packet the server would
     * have sent, so that the remote copy is independent of the original. Returns whether it worked.
     */
    @SuppressWarnings("unchecked")
    private static boolean copyChunk(ClientPacketListener connection, @Nullable ClientLevel physical, Active current,
                                     long chunk) {
        if (physical == null || physical.dimension() != current.level.dimension()) {
            return false;
        }
        int x = ChunkPos.getX(chunk);
        int z = ChunkPos.getZ(chunk);
        LevelChunk source = physical.getChunkSource().getChunkNow(x, z);
        if (source == null) {
            return false;
        }
        Packet<?> packet;
        try {
            packet = source.getAuxLightManager(source.getPos()).sendLightDataTo(
                    new ClientboundLevelChunkWithLightPacket(source, physical.getLightEngine(), null, null));
        } catch (RuntimeException failure) {
            // A block entity that cannot describe itself on the client: the server sends the chunk instead.
            LOGGER.debug("Chunk {}, {} could not be copied locally", x, z, failure);
            return false;
        }
        ((Packet<ClientGamePacketListener>) packet).handle(connection);
        return true;
    }

    /* Ticking. */

    /** Advances the remote level: entities, time, light, Sable's sublevels and their interpolation. */
    public static void tick() {
        Active current = active;
        Minecraft minecraft = Minecraft.getInstance();
        if (current == null) {
            return;
        }
        ClientPacketListener connection = minecraft.getConnection();
        if (minecraft.level == null || connection == null) {
            discard();
            return;
        }
        if (current.local) {
            // The player's own level ticks itself; a remote view filling behind it is ticked as if shown.
            current = pending;
            if (current == null) {
                return;
            }
        }
        releaseMainCompileBuffers(minecraft);
        ClientLevel physical = minecraft.level;
        ClientLevel listening = connection.getLevel();
        ((ClientPacketListenerAccessor) connection).createRc$setLevel(current.level);
        minecraft.level = current.level;
        boolean broken = false;
        try {
            current.level.tickEntities();
            current.level.tick(() -> true);
            SubLevelContainer container = SubLevelContainer.getContainer(current.level);
            if (container != null) {
                container.tick();
            }
            // A share of the queued light, as each frame does; keeps it moving while the view is not shown yet.
            current.level.pollLightUpdates();
            LevelRenderer levelRenderer = renderer;
            if (levelRenderer != null) {
                levelRenderer.tick();
            }
            current.failures.reset();
        } catch (RuntimeException failure) {
            broken = current.failures.fail();
            if (!current.warned) {
                current.warned = true;
                LOGGER.warn("The remote level failed to tick", failure);
            }
        } finally {
            ((ClientPacketListenerAccessor) connection).createRc$setLevel(listening);
            minecraft.level = physical;
        }
        if (broken) {
            giveUp(current);
        }
    }

    /**
     * Prepares the remote view filling behind the local one, before the frame: its renderer finds and compiles the
     * sections the camera sees, from the camera pose of the last local frame, without drawing. Once the camera's
     * surroundings are compiled, or the local view can no longer place the camera, it takes over, and this very
     * frame is drawn by it: no signal screen, no empty world. Called at the start of every frame.
     */
    public static void warmPending() {
        if (pendingLocal != null) {
            warmLocal();
            return;
        }
        Active waiting = pending;
        Active shown = active;
        LevelRenderer levelRenderer = renderer;
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        if (waiting == null || shown == null || levelRenderer == null || swap != null || minecraft.level == null
                || connection == null || minecraft.player == null) {
            return;
        }
        Pose pose = pose(waiting, 0.0F);
        if (pose == null) {
            return;
        }
        // The last frame was drawn from the camera: its culling frustum is the camera's.
        Frustum frustum = minecraft.levelRenderer.getFrustum();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        boolean ready = false;
        if (frustum != null && camera.isInitialized()) {
            ClientLevel physical = minecraft.level;
            ClientLevel listening = connection.getLevel();
            LevelRenderer main = minecraft.levelRenderer;
            minecraft.level = waiting.level;
            ((ClientPacketListenerAccessor) connection).createRc$setLevel(waiting.level);
            ((MinecraftAccessor) minecraft).createRc$setLevelRenderer(levelRenderer);
            warming = true;
            try {
                LevelRendererInvoker invoker = (LevelRendererInvoker) levelRenderer;
                invoker.createRc$setupRender(camera, frustum, false, minecraft.player.isSpectator());
                invoker.createRc$compileSections(camera);
                ready = surroundingsReady(waiting.level, levelRenderer, pose);
            } catch (RuntimeException failure) {
                if (!waiting.warned) {
                    waiting.warned = true;
                    LOGGER.warn("The remote view could not prepare its sections behind the local view", failure);
                }
            } finally {
                warming = false;
                ((MinecraftAccessor) minecraft).createRc$setLevelRenderer(main);
                ((ClientPacketListenerAccessor) connection).createRc$setLevel(listening);
                minecraft.level = physical;
            }
        }
        boolean stranded = shown.local && pose(shown, 0.0F) == null;
        boolean patient = System.nanoTime() - waiting.startedAt > PENDING_PATIENCE_NANOS;
        if (ready || stranded || patient) {
            takeOver(waiting, ready ? "ready" : stranded ? "local view out of reach" : "waited too long");
        }
    }

    /**
     * Prepares the local view filling behind the remote one: once the camera's chunk and its neighbours are in the
     * player's own level, the player's renderer finds and compiles the sections the camera sees (from the pose of
     * the last remote frame, which is the camera's), without drawing. When the section at the lens is compiled, or
     * a short while has passed, the local view takes over in one frame and the remote level is released.
     */
    private static void warmLocal() {
        Active waiting = pendingLocal;
        Active shown = active;
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        if (waiting == null || swap != null || minecraft.level == null || connection == null
                || minecraft.player == null) {
            return;
        }
        if (shown == null || shown.local) {
            pendingLocal = null;
            return;
        }
        long waited = System.nanoTime() - waiting.startedAt;
        Pose pose = pose(waiting, 0.0F);
        boolean ready = false;
        boolean compiled = false;
        if (pose != null && chunksAround(waiting.level, pose, LOCAL_READY_CHUNKS)) {
            LevelRenderer main = minecraft.levelRenderer;
            Camera camera = minecraft.gameRenderer.getMainCamera();
            // The last frame was drawn by the remote renderer from the camera: its frustum is the camera's.
            LevelRenderer remote = renderer;
            Frustum frustum = remote == null ? null : remote.getFrustum();
            if (frustum != null && camera.isInitialized() && main != remote) {
                warmingLocal = true;
                try {
                    LevelRendererInvoker invoker = (LevelRendererInvoker) main;
                    invoker.createRc$setupRender(camera, frustum, false, minecraft.player.isSpectator());
                    invoker.createRc$compileSections(camera);
                    compiled = main.isSectionCompiled(BlockPos.containing(pose.position()));
                } catch (RuntimeException failure) {
                    if (!waiting.warned) {
                        waiting.warned = true;
                        LOGGER.warn("The local view could not prepare its sections behind the remote view", failure);
                    }
                } finally {
                    warmingLocal = false;
                }
            }
            ready = compiled || waited > LOCAL_COMPILE_NANOS;
        }
        if (ready || waited > LOCAL_PATIENCE_NANOS) {
            pendingLocal = null;
            active = waiting;
            viewRadius = pendingLocalRadius;
            LOGGER.info("Local view {} took over ({}) {} ms after its start; the remote view closes", waiting.session,
                    compiled ? "ready" : ready ? "chunks in, lens section not compiled" : "waited too long",
                    waited / 1_000_000L);
            releaseRemote(shown);
        }
    }

    /** Whether the chunks within {@code reach} of the camera's own are all present in the level. */
    private static boolean chunksAround(ClientLevel level, Pose pose, int reach) {
        int chunkX = net.minecraft.util.Mth.floor(pose.position().x) >> 4;
        int chunkZ = net.minecraft.util.Mth.floor(pose.position().z) >> 4;
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                if (!level.getChunkSource().hasChunk(chunkX + dx, chunkZ + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Whether the remote view can be shown without anything popping in: the whole streamed square has (all but)
     * arrived, every section the camera sees is compiled, and so are the ones at the lens and ahead of it. Only
     * what the camera sees is compiled (Sodium builds the sections in its frustum), so nothing behind is waited for.
     */
    private static boolean surroundingsReady(ClientLevel level, LevelRenderer levelRenderer, Pose pose) {
        Vec3 position = pose.position();
        int chunkX = net.minecraft.util.Mth.floor(position.x) >> 4;
        int chunkZ = net.minecraft.util.Mth.floor(position.z) >> 4;
        if (StreamCoverage.fraction(chunkX, chunkZ, viewRadius, (x, z) -> level.getChunkSource().hasChunk(x, z))
                < READY_COVERAGE || !levelRenderer.hasRenderedAllSections()) {
            return false;
        }
        Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F).rotate(pose.rotation());
        for (int step = 0; step <= READY_AHEAD; step++) {
            BlockPos at = BlockPos.containing(position.add(forward.x * 16.0 * step, forward.y * 16.0 * step,
                    forward.z * 16.0 * step));
            if (!level.isOutsideBuildHeight(at) && !levelRenderer.isSectionCompiled(at)) {
                return false;
            }
        }
        return true;
    }

    /** The pending remote view replaces the local one, which closes. */
    private static void takeOver(Active waiting, String why) {
        Active shown = active;
        pending = null;
        active = waiting;
        if (shown != null && shown.local) {
            LOGGER.info("Local view {} handed over after {} ms", shown.session,
                    (System.nanoTime() - shown.startedAt) / 1_000_000L);
        }
        LOGGER.info("Remote view {} took over ({}) {} ms after its start", waiting.session, why,
                (System.nanoTime() - waiting.startedAt) / 1_000_000L);
    }

    /** A view that keeps failing is closed rather than shown frozen; the server is told, as for the FPV key. */
    private static void giveUp(Active current) {
        LOGGER.warn("Remote view {} kept failing; closing it", current.session);
        cancelLocally();
        FpvHud.dismiss();
        PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.STOP));
    }

    /* Rendering. */

    /**
     * Swaps the remote context in for one frame, if the view is ready. Returns whether it did; when it did,
     * {@link #endRender} must be called, whatever happens.
     */
    public static boolean beginRender() {
        Active current = active;
        LevelRenderer levelRenderer = renderer;
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        if (current != null && current.local) {
            if (swap != null || minecraft.level == null || connection == null || GogglesPoses.holdsOwnView()
                    || pose(current, 0.0F) == null) {
                return false;
            }
            // Own level, own renderer: only the pose changes (CameraMixin) and the block target is hidden.
            swap = new Swap(null, null, null, minecraft.hitResult, minecraft.crosshairPickEntity, true);
            minecraft.hitResult = null;
            minecraft.crosshairPickEntity = null;
            if (!current.shown) {
                current.shown = true;
                LOGGER.info("Local view {} first frame shown {} ms after the start", current.session,
                        (System.nanoTime() - current.startedAt) / 1_000_000L);
            }
            return true;
        }
        // While the goggles come down, the player still sees their own surroundings below them.
        if (current == null || levelRenderer == null || swap != null || minecraft.level == null || connection == null
                || GogglesPoses.holdsOwnView() || pose(current, 0.0F) == null) {
            return false;
        }
        releaseMainCompileBuffers(minecraft);
        Window window = minecraft.getWindow();
        if (window.getWidth() != rendererWidth || window.getHeight() != rendererHeight) {
            rendererWidth = window.getWidth();
            rendererHeight = window.getHeight();
            levelRenderer.resize(rendererWidth, rendererHeight);
        }
        swap = new Swap(minecraft.level, connection.getLevel(), minecraft.levelRenderer, minecraft.hitResult,
                minecraft.crosshairPickEntity, false);
        minecraft.level = current.level;
        // The frame polls the level's queued light, whose tasks read the connection's level.
        ((ClientPacketListenerAccessor) connection).createRc$setLevel(current.level);
        ((MinecraftAccessor) minecraft).createRc$setLevelRenderer(levelRenderer);
        if (!current.shown) {
            current.shown = true;
            LOGGER.info("Remote view {} first frame shown {} ms after the start", current.session,
                    (System.nanoTime() - current.startedAt) / 1_000_000L);
        }
        return true;
    }

    /**
     * Both renderers compile sections with buffer packs from the one pool in {@code Minecraft.renderBuffers()}
     * (one pack per processor). A pack goes back to the pool only once its result has been uploaded, and a
     * renderer uploads only while it renders. The player's own renderer does not render while the remote view
     * is shown, so the compiles it had in flight would keep their packs for as long as the view lasts, and the
     * remote renderer would be left with none: only the sections next to the lens (compiled synchronously)
     * would ever appear. Its finished results are uploaded here instead, which frees their packs. Must be
     * called while {@code Minecraft.levelRenderer} is the player's own.
     */
    private static void releaseMainCompileBuffers(Minecraft minecraft) {
        LevelRenderer main = minecraft.levelRenderer;
        if (main == renderer) {
            return;
        }
        SectionRenderDispatcher dispatcher = main.getSectionRenderDispatcher();
        if (dispatcher != null) {
            dispatcher.uploadAllPendingUploads();
        }
    }

    public static void endRender() {
        Swap previous = swap;
        if (previous == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!previous.local()) {
            minecraft.level = previous.level();
            ClientPacketListener connection = minecraft.getConnection();
            if (connection != null) {
                ((ClientPacketListenerAccessor) connection).createRc$setLevel(previous.listening());
            }
            ((MinecraftAccessor) minecraft).createRc$setLevelRenderer(previous.renderer());
        }
        // The player's own target (hidden for a local frame, picked against the remote level otherwise) is restored.
        minecraft.hitResult = previous.hit();
        minecraft.crosshairPickEntity = previous.picked();
        swap = null;
    }

    /** The camera pose for this frame, or {@code null} when the view is not ready yet. */
    @Nullable
    public static Pose pose(float partialTick) {
        Active current = active;
        return current == null ? null : pose(current, partialTick);
    }

    /** A world pose: lens position and view rotation ({@code rotation * (0, 0, -1)} is the look direction). */
    public record Pose(Vec3 position, Quaternionf rotation) {
    }

    @Nullable
    private static Pose pose(Active current, float partialTick) {
        FpvPayloads.CameraView camera = current.camera;
        double pitch = camera.pitch();
        double roll = CameraPose.imageRoll(camera.facing().getStepY(), camera.pitch());
        if (current == active) {
            // Another camera is shown at its angle at once: only a turn of the same one is played.
            if (head == null || !head.cameraId.equals(camera.cameraId())) {
                head = new Head(camera.cameraId());
            }
            double now = AnimationClock.ticks();
            pitch = head.pitch.follow(pitch, now);
            roll = head.roll.follow(roll, now);
        }
        Quaterniond local = CameraPose.viewRotation(FpvCameraBlock.mount(camera.facing(), camera.heading()), pitch);
        Vector3d lens = CameraPose.lensPosition(camera.pos().getX(), camera.pos().getY(), camera.pos().getZ(), local);
        Quaterniond image = CameraPose.imageRotation(local, roll);
        Vector3d world;
        Quaternionf rotation;
        if (camera.sublevel() == null) {
            world = lens;
            rotation = CameraPose.worldRotation(new Quaterniond(), image);
        } else {
            SubLevelContainer container = SubLevelContainer.getContainer(current.level);
            SubLevel subLevel = container == null ? null : container.getSubLevel(camera.sublevel());
            if (!(subLevel instanceof ClientSubLevel client) || !client.isFinalized()) {
                return null;
            }
            Pose3dc renderPose = client.renderPose(partialTick);
            world = CameraPose.worldPosition(lens, renderPose.position(), renderPose.orientation(),
                    renderPose.rotationPoint(), renderPose.scale());
            rotation = CameraPose.worldRotation(renderPose.orientation(), image);
        }
        int chunkX = net.minecraft.util.Mth.floor(world.x) >> 4;
        int chunkZ = net.minecraft.util.Mth.floor(world.z) >> 4;
        if (!current.level.getChunkSource().hasChunk(chunkX, chunkZ)) {
            return null;
        }
        return new Pose(new Vec3(world.x, world.y, world.z), rotation);
    }

    /** The player turned FPV off: the view goes now, and any start sent before the server knew is ignored. */
    public static void cancelLocally() {
        cancelled = true;
        discard();
    }

    /** The player asked for a view: the next start is wanted. */
    public static void expectView() {
        cancelled = false;
    }

    /**
     * Closes the remote view and releases its level. The renderer is kept, without a level, for the next view.
     * Safe to call at any time.
     */
    public static void discard() {
        discardPending();
        Active current = active;
        active = null;
        if (current == null) {
            return;
        }
        if (swap != null) {
            endRender();
        }
        if (current.local) {
            // The level and renderer are the player's own: nothing to release, no Unload event.
            LOGGER.info("Local view {} closed after {} ms (shown: {})", current.session,
                    (System.nanoTime() - current.startedAt) / 1_000_000L, current.shown);
            return;
        }
        releaseRemote(current);
    }

    /** Drops the remote view filling behind the local one, if any. */
    private static void discardPending() {
        pendingLocal = null;
        Active waiting = pending;
        pending = null;
        if (waiting != null) {
            releaseRemote(waiting);
        }
    }

    /** Releases a remote view's level from the kept renderer. */
    private static void releaseRemote(Active current) {
        releaseSubLevels(current);
        LevelRenderer levelRenderer = renderer;
        long releaseStart = System.nanoTime();
        if (levelRenderer != null) {
            try {
                levelRenderer.setLevel(null);
            } catch (RuntimeException failure) {
                // A renderer in a bad state is not kept: the next view builds a new one.
                LOGGER.warn("The remote renderer did not release its level cleanly", failure);
                renderer = null;
            }
        }
        NeoForge.EVENT_BUS.post(new LevelEvent.Unload(current.level));
        long closedAt = System.nanoTime();
        LOGGER.info("Remote view {} closed after {} ms (shown: {}); releasing the level took {} ms", current.session,
                (closedAt - current.startedAt) / 1_000_000L, current.shown, (closedAt - releaseStart) / 1_000_000L);
    }

    /**
     * Frees what Sable built for the remote copies of the vehicles. Dropping the level is not enough: their render
     * data holds GPU buffers until it is closed. They are removed as when the server stops tracking them, with
     * the remote level swapped in. Sable's shared compiler (Sodium) is also pointed away from the remote level,
     * which it would otherwise keep in memory, chunks and all.
     */
    private static void releaseSubLevels(Active current) {
        ClientSubLevelContainer container = SubLevelContainer.getContainer(current.level);
        if (container == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        ClientLevel physical = minecraft.level;
        ClientLevel listening = connection == null ? null : connection.getLevel();
        Set<SectionRenderDispatcher> dispatchers = new HashSet<>();
        if (connection != null) {
            ((ClientPacketListenerAccessor) connection).createRc$setLevel(current.level);
        }
        minecraft.level = current.level;
        try {
            for (ClientSubLevel subLevel : List.copyOf(container.getAllSubLevels())) {
                if (subLevel.getRenderData() instanceof VanillaChunkedSubLevelRenderData data) {
                    dispatchers.add(((SableRenderDataAccessor) (Object) data).createRc$dispatcher());
                }
                try {
                    container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
                } catch (RuntimeException failure) {
                    LOGGER.warn("A remote sublevel did not close cleanly", failure);
                }
            }
        } finally {
            if (connection != null) {
                ((ClientPacketListenerAccessor) connection).createRc$setLevel(listening);
            }
            minecraft.level = physical;
        }
        for (SectionRenderDispatcher dispatcher : dispatchers) {
            if (((SectionRenderDispatcherAccessor) dispatcher).createRc$level() == current.level) {
                dispatcher.setLevel(physical);
            }
        }
    }
}
