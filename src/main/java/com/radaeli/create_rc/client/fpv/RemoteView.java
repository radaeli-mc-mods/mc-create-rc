package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.camera.CameraPose;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.net.RemoteBatchPayload;
import com.radaeli.create_rc.mixin.client.ClientPacketListenerAccessor;
import com.radaeli.create_rc.mixin.client.MinecraftAccessor;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.network.tcp.SableTCPPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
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
 *     <li>Remote packets ({@link RemoteBatchPayload}) are applied to the remote level by pointing the connection
 *     and {@code Minecraft.level} at it for the duration of the batch. Sable payloads are handled through a
 *     packet context whose level is the remote level.</li>
 *     <li>While rendering, {@code Minecraft.level} and {@code Minecraft.levelRenderer} are swapped for the frame
 *     only, and the main camera takes the remote camera's pose at the end of its setup. The player entity is
 *     never moved (PRD 11.2). Everything is restored in a {@code finally}.</li>
 * </ul>
 *
 * <p>Until the camera's chunk (and, for a camera on a sublevel, the sublevel) has arrived, the normal view is
 * kept, so the player never sees an empty world. Client thread only.
 */
public final class RemoteView {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");

    private static final class Active {
        private final UUID session;
        private final ClientLevel level;
        private final LevelRenderer renderer;
        private final RemotePacketContext context;
        private FpvPayloads.CameraView camera;
        private boolean warned;

        private Active(UUID session, ClientLevel level, LevelRenderer renderer, FpvPayloads.CameraView camera) {
            this.session = session;
            this.level = level;
            this.renderer = renderer;
            this.context = new RemotePacketContext(level);
            this.camera = camera;
        }
    }

    /** What a frame swapped, to put it back. */
    private record Swap(@Nullable ClientLevel level, LevelRenderer renderer, @Nullable HitResult hit,
                        @Nullable Entity picked) {
    }

    @Nullable
    private static Active active;
    @Nullable
    private static Swap swap;
    /** The player turned the view off; starts already on their way are not shown until the server confirms. */
    private static boolean cancelled;

    private RemoteView() {
    }

    /** Whether a remote view is open, whether or not it is ready to be shown yet. */
    public static boolean isOpen() {
        return active != null;
    }

    /** Whether a frame is being rendered from the remote camera right now. */
    public static boolean isRendering() {
        return swap != null;
    }

    @Nullable
    public static UUID session() {
        Active current = active;
        return current == null ? null : current.session;
    }

    public static float fov() {
        Active current = active;
        return current == null ? 70.0F : current.camera.fov();
    }

    /* Payloads. */

    public static void start(FpvPayloads.Start start) {
        if (cancelled) {
            return;
        }
        discard();
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        ClientLevel physical = minecraft.level;
        if (connection == null || physical == null) {
            return;
        }
        Holder<DimensionType> type = connection.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(start.dimensionType());
        ClientLevel.ClientLevelData data = new ClientLevel.ClientLevelData(physical.getDifficulty(),
                physical.getLevelData().isHardcore(), false);
        LevelRenderer renderer = new LevelRenderer(minecraft, minecraft.getEntityRenderDispatcher(),
                minecraft.getBlockEntityRenderDispatcher(), minecraft.renderBuffers());
        renderer.onResourceManagerReload(minecraft.getResourceManager());
        ClientLevel level = new ClientLevel(connection, data, start.dimension(), type, start.radius(), start.radius(),
                minecraft::getProfiler, renderer, false, start.seedHash());
        renderer.setLevel(level);
        active = new Active(start.session(), level, renderer, start.camera());
        LOGGER.debug("Remote view {} opened in {}", start.session(), start.dimension().location());
    }

    public static void camera(FpvPayloads.Camera camera) {
        Active current = active;
        if (current != null && current.session.equals(camera.session())) {
            current.camera = camera.camera();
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
        ((ClientPacketListenerAccessor) connection).createRc$setLevel(current.level);
        minecraft.level = current.level;
        try {
            for (RemoteBatchPayload.Message message : batch.messages()) {
                try {
                    handle(connection, current, message);
                } catch (RuntimeException failure) {
                    if (!current.warned) {
                        current.warned = true;
                        LOGGER.warn("A remote packet could not be applied; the view may be incomplete", failure);
                    }
                }
            }
            // Light updates are queued by the chunk handlers and read the connection's level when they run.
            while (!current.level.isLightUpdateQueueEmpty()) {
                current.level.pollLightUpdates();
            }
        } finally {
            ((ClientPacketListenerAccessor) connection).createRc$setLevel(listening);
            minecraft.level = physical;
        }
    }

    private static void handle(ClientPacketListener connection, Active current, RemoteBatchPayload.Message message) {
        switch (message) {
            case RemoteBatchPayload.Vanilla vanilla -> {
                @SuppressWarnings("unchecked")
                Packet<ClientGamePacketListener> packet = (Packet<ClientGamePacketListener>) vanilla.packet();
                packet.handle(connection);
            }
            case RemoteBatchPayload.Sable sable -> {
                if (sable.payload() instanceof SableTCPPacket packet) {
                    packet.handle(current.context);
                }
            }
        }
    }

    /* Ticking. */

    /** Advances the remote level: entities, time, Sable's sublevels and their interpolation. */
    public static void tick() {
        Active current = active;
        Minecraft minecraft = Minecraft.getInstance();
        if (current == null) {
            return;
        }
        if (minecraft.level == null || minecraft.getConnection() == null) {
            discard();
            return;
        }
        ClientLevel physical = minecraft.level;
        minecraft.level = current.level;
        try {
            current.level.tickEntities();
            current.level.tick(() -> true);
            SubLevelContainer container = SubLevelContainer.getContainer(current.level);
            if (container != null) {
                container.tick();
            }
            current.renderer.tick();
        } catch (RuntimeException failure) {
            if (!current.warned) {
                current.warned = true;
                LOGGER.warn("The remote level failed to tick", failure);
            }
        } finally {
            minecraft.level = physical;
        }
    }

    /* Rendering. */

    /**
     * Swaps the remote context in for one frame, if the view is ready. Returns whether it did; when it did,
     * {@link #endRender} must be called, whatever happens.
     */
    public static boolean beginRender() {
        Active current = active;
        Minecraft minecraft = Minecraft.getInstance();
        if (current == null || swap != null || minecraft.level == null || pose(current, 0.0F) == null) {
            return false;
        }
        swap = new Swap(minecraft.level, minecraft.levelRenderer, minecraft.hitResult, minecraft.crosshairPickEntity);
        minecraft.level = current.level;
        ((MinecraftAccessor) minecraft).createRc$setLevelRenderer(current.renderer);
        return true;
    }

    public static void endRender() {
        Swap previous = swap;
        if (previous == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.level = previous.level();
        ((MinecraftAccessor) minecraft).createRc$setLevelRenderer(previous.renderer());
        // Picking ran against the remote level for this frame; the player's own target is restored.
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
        Direction facing = camera.facing();
        Vector3d lens = CameraPose.lensPosition(camera.pos().getX(), camera.pos().getY(), camera.pos().getZ(),
                facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Quaterniond local = CameraPose.localRotation(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vector3d world;
        Quaternionf rotation;
        if (camera.sublevel() == null) {
            world = lens;
            rotation = CameraPose.worldRotation(new Quaterniond(), local);
        } else {
            SubLevelContainer container = SubLevelContainer.getContainer(current.level);
            SubLevel subLevel = container == null ? null : container.getSubLevel(camera.sublevel());
            if (!(subLevel instanceof ClientSubLevel client) || !client.isFinalized()) {
                return null;
            }
            Pose3dc renderPose = client.renderPose(partialTick);
            world = CameraPose.worldPosition(lens, renderPose.position(), renderPose.orientation(),
                    renderPose.rotationPoint(), renderPose.scale());
            rotation = CameraPose.worldRotation(renderPose.orientation(), local);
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

    /** Closes the remote context and releases everything it held. Safe to call at any time. */
    public static void discard() {
        Active current = active;
        active = null;
        if (current == null) {
            return;
        }
        if (swap != null) {
            endRender();
        }
        try {
            current.renderer.setLevel(null);
            current.renderer.close();
        } catch (RuntimeException failure) {
            LOGGER.warn("The remote renderer did not close cleanly", failure);
        }
        NeoForge.EVENT_BUS.post(new LevelEvent.Unload(current.level));
        LOGGER.debug("Remote view {} closed", current.session);
    }
}
