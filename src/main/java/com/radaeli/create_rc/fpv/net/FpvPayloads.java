package com.radaeli.create_rc.fpv.net;

import com.radaeli.create_rc.fpv.gps.GpsFix;
import com.radaeli.create_rc.fpv.gps.GpsReport;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/** The small payloads of an FPV session. Remote world data travels in {@link RemoteBatchPayload}. */
public final class FpvPayloads {
    private FpvPayloads() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, path);
    }

    /**
     * The camera a session observes. Its pose is computed on the client from the sublevel's interpolated render
     * pose (or the world, for a static camera) and the block's position and facing.
     *
     * @param sublevel the sublevel holding the camera, or {@code null} for a static camera
     * @param pos      the block position, in plot coordinates for a camera on a sublevel
     * @param facing   the direction away from the camera's base
     * @param heading  where a camera facing up or down looks once its head is level
     * @param pitch    the pitch of its head, in degrees
     * @param fov      the camera's default field of view, in degrees
     * @param index    zero-based position in the installation's stable camera order
     * @param count    how many cameras the installation has
     */
    public record CameraView(UUID cameraId, @Nullable UUID sublevel, BlockPos pos, Direction facing,
                             Direction heading, int pitch, float fov,
                             int index, int count) {
        public static final StreamCodec<ByteBuf, CameraView> STREAM_CODEC = StreamCodec.of(
                (buf, view) -> {
                    UUIDUtil.STREAM_CODEC.encode(buf, view.cameraId());
                    ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).encode(buf, Optional.ofNullable(view.sublevel()));
                    BlockPos.STREAM_CODEC.encode(buf, view.pos());
                    Direction.STREAM_CODEC.encode(buf, view.facing());
                    Direction.STREAM_CODEC.encode(buf, view.heading());
                    buf.writeByte(view.pitch());
                    buf.writeFloat(view.fov());
                    ByteBufCodecs.VAR_INT.encode(buf, view.index());
                    ByteBufCodecs.VAR_INT.encode(buf, view.count());
                },
                buf -> new CameraView(UUIDUtil.STREAM_CODEC.decode(buf),
                        ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).decode(buf).orElse(null),
                        BlockPos.STREAM_CODEC.decode(buf), Direction.STREAM_CODEC.decode(buf),
                        Direction.STREAM_CODEC.decode(buf), buf.readByte(), buf.readFloat(),
                        ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));
    }

    /**
     * Opens the remote context on the client. Sent when an FPV session becomes active.
     *
     * @param dimension     the dimension the camera is in
     * @param dimensionType its dimension type, to build the remote level
     * @param seedHash      the obfuscated biome seed of that dimension
     * @param radius        the streamed radius around the camera, in chunks
     * @param local         the camera is inside what the player's own client already holds: the client draws the view
     *                      with its own level and renderer from the camera pose, and no remote stream follows
     *                      (docs/ANALISE-FPV-MODPACK.md, A1). A new {@code Start} switches mode
     * @param flat          the dimension is a flat world: its horizon is at the bottom of the world, not at sea level,
     *                      so the remote level draws the same sky as the player's own
     */
    public record Start(UUID session, ResourceKey<Level> dimension, ResourceKey<DimensionType> dimensionType,
                        long seedHash, int radius, CameraView camera, boolean local, boolean flat) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(id("fpv_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> STREAM_CODEC = StreamCodec.of(
                (buf, start) -> {
                    buf.writeUUID(start.session());
                    buf.writeResourceKey(start.dimension());
                    buf.writeResourceKey(start.dimensionType());
                    buf.writeLong(start.seedHash());
                    buf.writeVarInt(start.radius());
                    CameraView.STREAM_CODEC.encode(buf, start.camera());
                    buf.writeBoolean(start.local());
                    buf.writeBoolean(start.flat());
                },
                buf -> new Start(buf.readUUID(), buf.readResourceKey(Registries.DIMENSION),
                        buf.readResourceKey(Registries.DIMENSION_TYPE), buf.readLong(), buf.readVarInt(),
                        CameraView.STREAM_CODEC.decode(buf), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * The island of chunks around the camera that the server adds to the player's own chunk tracking while a local
     * view is open (docs/ANALISE-FPV-MODPACK.md, A1 step P2). Sent before any chunk of a new or moved island, so the
     * client's chunk storage already covers it when the chunks arrive; {@code active == false} removes it.
     *
     * @param centerX chunk X of the island's center (the camera's chunk)
     * @param centerZ chunk Z of the island's center
     * @param radius  the island's view distance, in chunks, as a {@code ChunkTrackingView.Positioned} radius
     */
    public record Island(boolean active, int centerX, int centerZ, int radius) implements CustomPacketPayload {
        public static final Type<Island> TYPE = new Type<>(id("fpv_island"));
        public static final Island NONE = new Island(false, 0, 0, 0);
        public static final StreamCodec<RegistryFriendlyByteBuf, Island> STREAM_CODEC = StreamCodec.of(
                (buf, island) -> {
                    buf.writeBoolean(island.active());
                    buf.writeVarInt(island.centerX());
                    buf.writeVarInt(island.centerZ());
                    buf.writeVarInt(island.radius());
                },
                buf -> new Island(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The session now observes another camera of the same installation. */
    public record Camera(UUID session, CameraView camera) implements CustomPacketPayload {
        public static final Type<Camera> TYPE = new Type<>(id("fpv_camera"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Camera> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.session());
                    CameraView.STREAM_CODEC.encode(buf, value.camera());
                },
                buf -> new Camera(buf.readUUID(), CameraView.STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Ends the remote view on the client: the perspective is restored and the remote context is discarded.
     * Sent on close, and also while a session is interrupted, so the player never stares at a stale view.
     */
    public record Stop(UUID session) implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(id("fpv_stop"));
        public static final StreamCodec<FriendlyByteBuf, Stop> STREAM_CODEC =
                StreamCodec.of((buf, value) -> buf.writeUUID(value.session()), buf -> new Stop(buf.readUUID()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Client to server: chunks the server told the client to copy from the player's own level that it could not
     * copy (gone from there, or not describable on the client). The server sends them in full instead.
     *
     * @param chunks packed {@code ChunkPos} values
     */
    public record ChunksMissing(UUID session, long[] chunks) implements CustomPacketPayload {
        /** More than any streamed radius can hold; a longer list is refused when decoded. */
        public static final int MAX_CHUNKS = 65 * 65;
        public static final Type<ChunksMissing> TYPE = new Type<>(id("fpv_chunks_missing"));
        public static final StreamCodec<FriendlyByteBuf, ChunksMissing> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.session());
                    buf.writeLongArray(value.chunks());
                },
                buf -> new ChunksMissing(buf.readUUID(), buf.readLongArray(null, MAX_CHUNKS)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Temporary goggles readout of the remote link range, sent every few ticks to a player who observes an
     * installation or wears goggles bound to one.
     *
     * @param visible       false hides the readout
     * @param distance      blocks between the player and the installation; -1 when its pose is unknown
     * @param sameDimension false when the installation is in another dimension
     * @param extension     the extended range, as {@code LinkRange.encode()}
     * @param nativeRange   Create's own link range
     * @param routed        a pilot session of the player is carried by the extension right now
     * @param receivers     Redstone Link receivers on the installation's sublevel, which the extension reaches
     * @param elsewhere     receivers on other sublevels near the installation, which only native range reaches
     */
    public record ReachStatus(boolean visible, float distance, boolean sameDimension, int extension,
                              int nativeRange, boolean routed, int receivers, int elsewhere)
            implements CustomPacketPayload {
        public static final ReachStatus HIDDEN = new ReachStatus(false, -1f, true, -2, 0, false, 0, 0);
        public static final Type<ReachStatus> TYPE = new Type<>(id("fpv_reach_status"));
        public static final StreamCodec<FriendlyByteBuf, ReachStatus> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeBoolean(value.visible());
                    buf.writeFloat(value.distance());
                    buf.writeBoolean(value.sameDimension());
                    buf.writeInt(value.extension());
                    buf.writeVarInt(value.nativeRange());
                    buf.writeBoolean(value.routed());
                    buf.writeVarInt(value.receivers());
                    buf.writeVarInt(value.elsewhere());
                },
                buf -> new ReachStatus(buf.readBoolean(), buf.readFloat(), buf.readBoolean(), buf.readInt(),
                        buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * What the HUD shows of a session (PRD 12.2, 12.3). Sent when the session changes state and every few ticks
     * while it lasts, and once more when it ends.
     *
     * @param signal   the session's state, as {@code FpvSignal.ordinal()}
     * @param speed    the speed of the installation's sublevel in blocks per second, from its physical state;
     *                 negative for a static installation or when unknown
     * @param piloting the same player has an active pilot session on this installation
     * @param transitionMillis the least time the transition into this session stays on screen
     * @param linkQuality 0 to 100: 100 until the last fraction of the range (the degradation zone), then falling to 0 at
     *                 the limit; 100 when the range is unlimited or the position is unknown
     * @param linkBars 0 to 4 signal bars; 0 only when out of range
     * @param linkWarning the link is weak, halfway into the degradation zone or further: the HUD warns
     * @param outOfRange the player is beyond the range; the session is interrupted and waits for the link to return
     * @param noAntenna the installation has no antenna, so the view reaches only Create's native range
     * @param gps the installation's GPS module and position
     * @param unitName the name its owner gave the installation, or empty
     */
    public record Status(UUID session, int signal, float speed, boolean piloting, int transitionMillis,
                         int linkQuality, int linkBars, boolean linkWarning, boolean outOfRange, boolean noAntenna,
                         GpsReport gps, String unitName)
            implements CustomPacketPayload {
        public static final int INTERVAL_TICKS = 5;
        public static final Type<Status> TYPE = new Type<>(id("fpv_status"));
        public static final StreamCodec<FriendlyByteBuf, Status> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.session());
                    buf.writeVarInt(value.signal());
                    buf.writeFloat(value.speed());
                    buf.writeBoolean(value.piloting());
                    buf.writeVarInt(value.transitionMillis());
                    buf.writeVarInt(value.linkQuality());
                    buf.writeVarInt(value.linkBars());
                    buf.writeBoolean(value.linkWarning());
                    buf.writeBoolean(value.outOfRange());
                    buf.writeBoolean(value.noAntenna());
                    writeGps(buf, value.gps());
                    buf.writeUtf(value.unitName());
                },
                buf -> new Status(buf.readUUID(), buf.readVarInt(), buf.readFloat(), buf.readBoolean(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
                        buf.readBoolean(), readGps(buf), buf.readUtf()));

        /** A boolean for the module; with it, one for the position, and only then the position itself. */
        private static void writeGps(FriendlyByteBuf buf, GpsReport gps) {
            buf.writeBoolean(gps.installed());
            if (!gps.installed()) {
                return;
            }
            GpsFix fix = gps.fix();
            buf.writeBoolean(fix != null);
            if (fix != null) {
                buf.writeDouble(fix.x());
                buf.writeDouble(fix.y());
                buf.writeDouble(fix.z());
                buf.writeBoolean(fix.sameDimension());
            }
        }

        private static GpsReport readGps(FriendlyByteBuf buf) {
            if (!buf.readBoolean()) {
                return GpsReport.NONE;
            }
            if (!buf.readBoolean()) {
                return GpsReport.NO_FIX;
            }
            return new GpsReport(true, new GpsFix(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readBoolean()));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * An echo through the FPV channel, for the HUD's latency. The client sends its clock; the server sends the
     * same value back from its own thread.
     */
    public record Echo(long sentAt) implements CustomPacketPayload {
        public static final int INTERVAL_TICKS = 10;
        public static final Type<Echo> TYPE = new Type<>(id("fpv_echo"));
        public static final StreamCodec<FriendlyByteBuf, Echo> STREAM_CODEC =
                StreamCodec.of((buf, value) -> buf.writeLong(value.sentAt()), buf -> new Echo(buf.readLong()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server to every client that sees {@code player}, the player included: the player's goggles move (PRD 10.2,
     * the lowering and raising animations), or are already in a position when the player comes into sight.
     */
    public record GogglesPose(UUID player, GogglesMotion motion) implements CustomPacketPayload {
        public static final Type<GogglesPose> TYPE = new Type<>(id("fpv_goggles_pose"));
        public static final StreamCodec<ByteBuf, GogglesPose> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, GogglesPose::player,
                ByteBufCodecs.idMapper(id -> GogglesMotion.values()[id], GogglesMotion::ordinal), GogglesPose::motion,
                GogglesPose::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Client to server: the player is still watching (heartbeat), asks to stop, pressed the FPV key (toggle), or
     * asked for the previous or next camera of the installation (PRD 9.5). Carries no identity: the server
     * reads the goggles, the binding and the session itself.
     */
    public record Activity(Action action) implements CustomPacketPayload {
        public enum Action { HEARTBEAT, STOP, TOGGLE, CAMERA_PREVIOUS, CAMERA_NEXT }

        public static final int HEARTBEAT_INTERVAL_TICKS = 10;
        public static final Type<Activity> TYPE = new Type<>(id("fpv_activity"));
        public static final StreamCodec<FriendlyByteBuf, Activity> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> buf.writeEnum(value.action()), buf -> new Activity(buf.readEnum(Action.class)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
