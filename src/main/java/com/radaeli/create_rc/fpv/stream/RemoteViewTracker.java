package com.radaeli.create_rc.fpv.stream;

import com.radaeli.create_rc.fpv.net.RemoteBatchPayload;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.mixin.ChunkMapAccessor;
import com.radaeli.create_rc.mixin.TrackedEntityAccessor;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelTrackingPlugin;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotDualPacket;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotInfoDualPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundChangeBoundsSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFinalizeSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStartTrackingSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStopTrackingSubLevelPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.ryanhcode.sable.sublevel.plot.SubLevelPlayerChunkSender;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.bundle.PacketAndPayloadAcceptor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2i;
import org.joml.Vector3f;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The server half of remote world streaming (PRD 8.3 "remote client tracking", 11.3; ARQUITETURA D06): a
 * mini-tracker per FPV viewer that sends what a player standing at the camera would receive, wrapped in
 * {@link RemoteBatchPayload} so that the client applies it to its remote context and never to the world around
 * the player's body. The body's own chunk and entity tracking are left untouched.
 *
 * <p>What is streamed, around the camera, up to the session's radius:
 * <ul>
 *     <li>world chunks with light, closest first, within a byte budget a tick ({@link LoadingConfig#fpvBytesPerTick}),
 *     several to a payload, and the order to forget them when they leave the radius. A chunk the player's own
 *     client already holds (same dimension, tracked and not pending) is not sent again: a copy order tells the
 *     client to copy it from its own level, and the client asks for it in full if it cannot;</li>
 *     <li>block, light and block entity updates of those chunks, forwarded from {@code ChunkHolder};</li>
 *     <li>entities: pairing data when they come into range, their per-tick updates forwarded from
 *     {@code ChunkMap.TrackedEntity}, and removal;</li>
 *     <li>sounds and level events broadcast near the camera, forwarded from {@code PlayerList.broadcast};</li>
 *     <li>Sable sublevels: start/finalize with their plot chunks, bounds changes, snapshots of their poses each
 *     tick, and stop;</li>
 *     <li>day time and weather.</li>
 * </ul>
 * Server-sent particles are not streamed (ARQUITETURA F5-08).
 *
 * <p>The chunks around the camera are requested with a region ticket of the session's radius, so that they are
 * loaded (not necessarily ticking) on the server. That ticket is only taken for cameras on a sublevel and while
 * remote loading is enabled: a static installation is never loaded as a side effect (PRD 8.7).
 *
 * <p>Server thread only.
 */
public final class RemoteViewTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");
    public static final RemoteViewTracker INSTANCE = new RemoteViewTracker();

    /** Chunks sent in full to one viewer per tick at most, whatever the byte budget. Provisional (D08). */
    public static final int CHUNKS_PER_TICK = 32;
    /** Copy orders to one viewer per tick; each costs the client a local copy. Provisional (D08). */
    public static final int COPIES_PER_TICK = 32;
    /** Chunk bytes after which a batch is flushed, well under the payload limit. */
    static final int MAX_BATCH_BYTES = 512 * 1024;
    /** Ticks between entity range checks. */
    static final int ENTITY_SCAN_INTERVAL = 5;
    /** Ticks between time packets, as vanilla does. */
    static final int TIME_SYNC_INTERVAL = 20;
    /** Entities paired with one viewer at most. */
    static final int MAX_ENTITIES = 256;
    /** Messages after which a batch is flushed even without a chunk in it. */
    static final int MAX_BATCH = 128;

    private static final TicketType<UUID> VIEW_TICKET =
            TicketType.create(CreateRcMod.MOD_ID + "_fpv_view", UUID::compareTo);

    private static final class Viewer {
        private final UUID session;
        private final ServerPlayer player;
        private ResourceKey<Level> dimension;
        private Vec3 camera;
        private final int radius;
        private boolean ticketed;
        @Nullable
        private ChunkPos center;
        @Nullable
        private ChunkPos ticketCenter;
        private final LongSet chunks = new LongOpenHashSet();
        private final LongSet plotChunks = new LongOpenHashSet();
        /** Chunks the client could not copy from its own level: always sent in full. */
        private final LongSet noCopy = new LongOpenHashSet();
        /** Tracked sublevels: id to plot coordinate. */
        private final Map<UUID, Long> sublevels = new LinkedHashMap<>();
        private final Map<UUID, BoundingBox3i> bounds = new HashMap<>();
        private final IntSet entities = new IntOpenHashSet();
        private final List<RemoteBatchPayload.Message> pending = new ArrayList<>();
        private int pendingBytes;
        /** Game time of the last time packet; far enough back for the first tick to send one, without overflowing. */
        private long lastTimeSync = -TIME_SYNC_INTERVAL;
        /** What was last told about the gear of each paired player, by entity id. */
        private final Map<Integer, RemoteGear.Worn> gear = new HashMap<>();

        private Viewer(UUID session, ServerPlayer player, ResourceKey<Level> dimension, Vec3 camera, int radius,
                       boolean ticketed) {
            this.session = session;
            this.player = player;
            this.dimension = dimension;
            this.camera = camera;
            this.radius = radius;
            this.ticketed = ticketed;
        }
    }

    private final Map<UUID, Viewer> viewers = new LinkedHashMap<>();
    private final Map<ServerLevel, SubLevelTrackingPlugin> plugins = new IdentityHashMap<>();

    private RemoteViewTracker() {
    }

    /**
     * Starts streaming for an FPV session. The client must already have been told to open its remote context
     * (so the first batch has somewhere to go).
     *
     * @param ticketed whether the view may load chunks around the camera (cameras on a sublevel only)
     */
    public void open(UUID session, ServerPlayer player, ServerLevel level, Vec3 camera, int radius, boolean ticketed) {
        close(session);
        plugin(level);
        Viewer viewer = new Viewer(session, player, level.dimension(), camera, radius, ticketed);
        viewers.put(session, viewer);
        sendWeather(level, viewer);
    }

    /**
     * Moves the camera of a session. A change of dimension restarts the stream from nothing.
     *
     * @param ticketed as in {@link #open}; it changes when the structure holding the camera is assembled or
     *                 disassembled, and a static camera must stop loading chunks at once
     */
    public void move(UUID session, ServerLevel level, Vec3 camera, boolean ticketed) {
        Viewer viewer = viewers.get(session);
        if (viewer == null) {
            return;
        }
        viewer.ticketed = ticketed;
        if (viewer.dimension != level.dimension()) {
            int radius = viewer.radius;
            ServerPlayer player = viewer.player;
            close(session);
            open(session, player, level, camera, radius, ticketed);
            return;
        }
        viewer.camera = camera;
    }

    /** Stops streaming. The client discards its remote context when told by the session, not by this. */
    public void close(UUID session) {
        Viewer viewer = viewers.remove(session);
        if (viewer != null) {
            releaseTicket(viewer);
        }
    }

    public boolean isOpen(UUID session) {
        return viewers.containsKey(session);
    }

    /**
     * The client of {@code player} could not copy these chunks from its own level: they are forgotten and sent in
     * full from the next tick. Requests for a session of another player are ignored.
     */
    public void resend(UUID session, ServerPlayer player, long[] chunks) {
        Viewer viewer = viewers.get(session);
        if (viewer == null || viewer.player != player) {
            return;
        }
        for (long chunk : chunks) {
            if (viewer.chunks.remove(chunk)) {
                viewer.noCopy.add(chunk);
            }
        }
    }

    /** Diagnostics: world chunks sent to a session and still in range. */
    public int sentChunks(UUID session) {
        Viewer viewer = viewers.get(session);
        return viewer == null ? 0 : viewer.chunks.size();
    }

    /** Diagnostics: sublevels whose data a session currently receives. */
    public int trackedSublevels(UUID session) {
        Viewer viewer = viewers.get(session);
        return viewer == null ? 0 : viewer.sublevels.size();
    }

    /** Diagnostics: entities paired with a session. */
    public int pairedEntities(UUID session) {
        Viewer viewer = viewers.get(session);
        return viewer == null ? 0 : viewer.entities.size();
    }

    /** Diagnostics: view tickets held, over every session. */
    public int viewTicketCount() {
        return (int) viewers.values().stream().filter(viewer -> viewer.ticketCenter != null).count();
    }

    public int viewerCount() {
        return viewers.size();
    }

    /**
     * Sends each view its share of this tick.
     *
     * @return the sessions whose stream failed; they are closed here, and what happens to them is the caller's
     */
    public List<UUID> tick(MinecraftServer server) {
        List<UUID> failed = new ArrayList<>();
        for (Viewer viewer : List.copyOf(viewers.values())) {
            ServerLevel level = server.getLevel(viewer.dimension);
            if (level == null || viewer.player.hasDisconnected()) {
                close(viewer.session);
                continue;
            }
            try {
                stream(server, level, viewer);
            } catch (RuntimeException failure) {
                // One broken view must neither stop the server nor leave its ticket behind.
                LOGGER.warn("The stream of FPV session {} failed", viewer.session, failure);
                close(viewer.session);
                failed.add(viewer.session);
            }
        }
        return failed;
    }

    private void stream(MinecraftServer server, ServerLevel level, Viewer viewer) {
        updateTicket(level, viewer);
        updateChunks(level, viewer);
        updateSublevels(level, viewer);
        if (server.getTickCount() % ENTITY_SCAN_INTERVAL == 0) {
            updateEntities(level, viewer);
        }
        if (level.getGameTime() - viewer.lastTimeSync >= TIME_SYNC_INTERVAL) {
            viewer.lastTimeSync = level.getGameTime();
            queue(viewer, new ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(),
                    level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
        }
        flush(viewer);
    }

    /** The server is going away: tickets and state are dropped. */
    public void clear(MinecraftServer server) {
        for (UUID session : List.copyOf(viewers.keySet())) {
            close(session);
        }
        plugins.clear();
    }

    /* Forwarding from the game's own broadcast points (mixins). */

    /** Whether any viewer receives chunk {@code chunk} of {@code level}; the hot path of the chunk hook. */
    public boolean isWatched(Level level, long chunk) {
        if (viewers.isEmpty()) {
            return false;
        }
        for (Viewer viewer : viewers.values()) {
            if (viewer.dimension == level.dimension()
                    && (viewer.chunks.contains(chunk) || viewer.plotChunks.contains(chunk))) {
                return true;
            }
        }
        return false;
    }

    /** A block, light or block entity update of a chunk, forwarded to the viewers that have that chunk. */
    public void forwardChunk(Level level, long chunk, Packet<?> packet) {
        for (Viewer viewer : viewers.values()) {
            if (viewer.dimension == level.dimension()
                    && (viewer.chunks.contains(chunk) || viewer.plotChunks.contains(chunk))) {
                queue(viewer, packet);
            }
        }
    }

    /** A per-tick update of an entity, forwarded to the viewers paired with it. */
    public void forwardEntity(Entity entity, Packet<?> packet) {
        if (viewers.isEmpty()) {
            return;
        }
        for (Viewer viewer : viewers.values()) {
            if (viewer.dimension == entity.level().dimension() && viewer.entities.contains(entity.getId())) {
                queue(viewer, packet);
            }
        }
    }

    /** A sound or level event broadcast around a point, forwarded to viewers whose camera is in range. */
    public void forwardNearby(@Nullable ServerPlayer except, double x, double y, double z, double range,
                              ResourceKey<Level> dimension, Packet<?> packet) {
        if (viewers.isEmpty()) {
            return;
        }
        for (Viewer viewer : viewers.values()) {
            if (viewer.dimension == dimension && viewer.player != except
                    && viewer.camera.distanceToSqr(x, y, z) < range * range) {
                queue(viewer, packet);
            }
        }
    }

    /* Chunks. */

    private void updateTicket(ServerLevel level, Viewer viewer) {
        ChunkPos center = new ChunkPos(net.minecraft.core.BlockPos.containing(viewer.camera));
        boolean wanted = viewer.ticketed && LoadingConfig.remoteLoading();
        if (!wanted) {
            releaseTicket(viewer);
            return;
        }
        if (center.equals(viewer.ticketCenter)) {
            return;
        }
        // Added before the old one is removed, so the overlap never unloads.
        level.getChunkSource().addRegionTicket(VIEW_TICKET, center, viewer.radius, viewer.session);
        releaseTicket(viewer);
        viewer.ticketCenter = center;
    }

    private void releaseTicket(Viewer viewer) {
        if (viewer.ticketCenter == null) {
            return;
        }
        MinecraftServer server = viewer.player.getServer();
        ServerLevel level = server == null ? null : server.getLevel(viewer.dimension);
        if (level != null) {
            level.getChunkSource().removeRegionTicket(VIEW_TICKET, viewer.ticketCenter, viewer.radius, viewer.session);
        }
        viewer.ticketCenter = null;
    }

    private void updateChunks(ServerLevel level, Viewer viewer) {
        ChunkPos center = new ChunkPos(net.minecraft.core.BlockPos.containing(viewer.camera));
        if (!center.equals(viewer.center)) {
            viewer.center = center;
            queue(viewer, new ClientboundSetChunkCacheCenterPacket(center.x, center.z));
        }
        // Forget what left the radius, with one chunk of hysteresis so a camera on a border does not flap.
        viewer.chunks.removeIf(packed -> {
            int dx = Math.abs(ChunkPos.getX(packed) - center.x);
            int dz = Math.abs(ChunkPos.getZ(packed) - center.z);
            if (Math.max(dx, dz) <= viewer.radius + 1) {
                return false;
            }
            queue(viewer, new ClientboundForgetLevelChunkPacket(new ChunkPos(packed)));
            return true;
        });
        viewer.noCopy.removeIf(packed -> !viewer.chunks.contains(packed) && outside(packed, center, viewer.radius + 1));
        boolean sameLevel = viewer.player.level().dimension() == viewer.dimension;
        int budget = LoadingConfig.fpvBytesPerTick();
        int bytes = 0;
        int sent = 0;
        int copies = 0;
        for (ChunkPos pos : RemoteViewOrder.closestFirst(center, viewer.radius)) {
            boolean canSend = sent < CHUNKS_PER_TICK && bytes < budget;
            boolean canCopy = sameLevel && copies < COPIES_PER_TICK;
            if (!canSend && !canCopy) {
                break;
            }
            long packed = pos.toLong();
            if (viewer.chunks.contains(packed)) {
                continue;
            }
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) {
                continue;
            }
            if (sameLevel && !viewer.noCopy.contains(packed) && heldByClient(viewer.player, pos)) {
                if (canCopy) {
                    viewer.pending.add(new RemoteBatchPayload.CopyChunk(packed));
                    viewer.chunks.add(packed);
                    copies++;
                }
                continue;
            }
            if (!canSend) {
                continue;
            }
            ClientboundLevelChunkWithLightPacket packet =
                    new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
            int size = size(packet);
            bytes += size;
            viewer.pendingBytes += size;
            queue(viewer, chunk.getAuxLightManager(pos).sendLightDataTo(packet));
            viewer.chunks.add(packed);
            sent++;
        }
    }

    private static boolean outside(long packed, ChunkPos center, int radius) {
        return Math.max(Math.abs(ChunkPos.getX(packed) - center.x), Math.abs(ChunkPos.getZ(packed) - center.z)) > radius;
    }

    /**
     * Whether the player's own client holds this chunk: the same test vanilla uses to decide who receives a
     * chunk's block updates ({@code ChunkMap.isChunkTracked}). The chunk was sent on the same connection
     * before any copy order can be, so it is there when the order arrives, unless the client dropped it.
     */
    private static boolean heldByClient(ServerPlayer player, ChunkPos pos) {
        return player.connection != null && player.getChunkTrackingView().contains(pos.x, pos.z)
                && !player.connection.chunkSender.isPending(pos.toLong());
    }

    /** Uncompressed size of a chunk packet, close enough to pace the stream. */
    private static int size(ClientboundLevelChunkWithLightPacket packet) {
        int size = packet.getChunkData().getReadBuffer().readableBytes();
        for (byte[] layer : packet.getLightData().getSkyUpdates()) {
            size += layer.length;
        }
        for (byte[] layer : packet.getLightData().getBlockUpdates()) {
            size += layer.length;
        }
        return size;
    }

    /* Sublevels. */

    private SubLevelTrackingPlugin plugin(ServerLevel level) {
        return plugins.computeIfAbsent(level, key -> {
            SubLevelTrackingPlugin plugin = new SubLevelTrackingPlugin() {
                @Override
                public Iterable<UUID> neededPlayers() {
                    // Players listed here get Sable's own packets on their main connection; viewers must not.
                    return List.of();
                }

                @Override
                public void sendTrackingData(int tick) {
                    sendSnapshots(key, tick);
                }
            };
            ServerSubLevelContainer container = SubLevelContainer.getContainer(key);
            container.trackingSystem().addTrackingPlugin(plugin);
            return plugin;
        });
    }

    private void updateSublevels(ServerLevel level, Viewer viewer) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        double range = (viewer.radius + 1) * 16.0;
        Map<UUID, ServerSubLevel> inRange = new LinkedHashMap<>();
        for (SubLevel subLevel : container.getAllSubLevels()) {
            if (subLevel.isRemoved() || !(subLevel instanceof ServerSubLevel server)) {
                continue;
            }
            BoundingBox3dc box = server.boundingBox();
            double cx = (box.minX() + box.maxX()) / 2.0;
            double cz = (box.minZ() + box.maxZ()) / 2.0;
            double half = Math.max(box.maxX() - box.minX(), box.maxZ() - box.minZ()) / 2.0;
            double dx = Math.abs(cx - viewer.camera.x) - half;
            double dz = Math.abs(cz - viewer.camera.z) - half;
            if (dx <= range && dz <= range) {
                inRange.put(server.getUniqueId(), server);
            }
        }
        // Stop what left the range, or was removed.
        for (UUID id : List.copyOf(viewer.sublevels.keySet())) {
            if (!inRange.containsKey(id)) {
                long plot = viewer.sublevels.remove(id);
                viewer.bounds.remove(id);
                queue(viewer, new ClientboundStopTrackingSubLevelPacket(plot));
                forgetPlotChunks(viewer, container, id);
            }
        }
        int interpolationTick = container.trackingSystem().getInterpolationTick();
        for (ServerSubLevel subLevel : inRange.values()) {
            UUID id = subLevel.getUniqueId();
            long plot = plotCoordinate(container, subLevel);
            LevelPlot levelPlot = subLevel.getPlot();
            if (!viewer.sublevels.containsKey(id)) {
                startSublevel(viewer, subLevel, levelPlot, plot, interpolationTick);
                continue;
            }
            BoundingBox3i last = viewer.bounds.get(id);
            if (last != null && !last.equals(levelPlot.getBoundingBox())) {
                last.set(levelPlot.getBoundingBox());
                queue(viewer, new ClientboundChangeBoundsSubLevelPacket(plot, levelPlot.getBoundingBox()));
            }
            // Plot chunks added after the start (the structure grew) are sent as they appear.
            for (PlotChunkHolder holder : levelPlot.getLoadedChunks()) {
                LevelChunk chunk = holder.getChunk();
                if (chunk != null && viewer.plotChunks.add(chunk.getPos().toLong())) {
                    SubLevelPlayerChunkSender.sendChunk(packet -> queue(viewer, packet), levelPlot.getLightEngine(), chunk);
                }
            }
        }
    }

    private void startSublevel(Viewer viewer, ServerSubLevel subLevel, LevelPlot levelPlot, long plot,
                               int interpolationTick) {
        UUID id = subLevel.getUniqueId();
        queue(viewer, new ClientboundStartTrackingSubLevelPacket(plot, id, subLevel.lastPose(),
                subLevel.logicalPose(), levelPlot.getBoundingBox(), subLevel.getName(), interpolationTick));
        for (PlotChunkHolder holder : levelPlot.getLoadedChunks()) {
            LevelChunk chunk = holder.getChunk();
            if (chunk != null) {
                SubLevelPlayerChunkSender.sendChunk(packet -> queue(viewer, packet), levelPlot.getLightEngine(), chunk);
                viewer.plotChunks.add(chunk.getPos().toLong());
            }
        }
        queue(viewer, new ClientboundFinalizeSubLevelPacket(plot));
        viewer.sublevels.put(id, plot);
        viewer.bounds.put(id, new BoundingBox3i(levelPlot.getBoundingBox()));
    }

    private static void forgetPlotChunks(Viewer viewer, ServerSubLevelContainer container, UUID id) {
        SubLevel subLevel = container.getSubLevel(id);
        if (subLevel == null) {
            // Gone: its plot chunks cannot be listed any more; the client drops them with the sublevel.
            return;
        }
        for (PlotChunkHolder holder : subLevel.getPlot().getLoadedChunks()) {
            LevelChunk chunk = holder.getChunk();
            if (chunk != null) {
                viewer.plotChunks.remove(chunk.getPos().toLong());
            }
        }
    }

    /** Called by Sable once per tick per level, after its own snapshots; poses for the remote views. */
    private void sendSnapshots(ServerLevel level, int tick) {
        if (viewers.isEmpty()) {
            return;
        }
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        int msPerTick = (int) (1000.0 / level.getServer().tickRateManager().tickrate());
        for (Viewer viewer : viewers.values()) {
            if (viewer.dimension != level.dimension() || viewer.sublevels.isEmpty()) {
                continue;
            }
            queue(viewer, new ClientboundSableSnapshotInfoDualPacket(msPerTick, tick, false));
            List<ClientboundSableSnapshotDualPacket.Entry> entries = new ArrayList<>();
            for (Map.Entry<UUID, Long> tracked : viewer.sublevels.entrySet()) {
                if (!(container.getSubLevel(tracked.getKey()) instanceof ServerSubLevel subLevel) || subLevel.isRemoved()) {
                    continue;
                }
                entries.add(new ClientboundSableSnapshotDualPacket.Entry(tracked.getValue(), subLevel.logicalPose(),
                        new Vector3f((float) subLevel.latestLinearVelocity.x, (float) subLevel.latestLinearVelocity.y,
                                (float) subLevel.latestLinearVelocity.z),
                        new Vector3f((float) subLevel.latestAngularVelocity.x, (float) subLevel.latestAngularVelocity.y,
                                (float) subLevel.latestAngularVelocity.z)));
                if (entries.size() == 16) {
                    queue(viewer, new ClientboundSableSnapshotDualPacket(tick, List.copyOf(entries)));
                    entries.clear();
                }
            }
            if (!entries.isEmpty()) {
                queue(viewer, new ClientboundSableSnapshotDualPacket(tick, List.copyOf(entries)));
            }
        }
    }

    private static long plotCoordinate(SubLevelContainer container, ServerSubLevel subLevel) {
        Vector2i origin = container.getOrigin();
        ChunkPos plotPos = subLevel.getPlot().plotPos;
        return ChunkPos.asLong(plotPos.x - origin.x, plotPos.z - origin.y);
    }

    /* Entities. */

    private void updateEntities(ServerLevel level, Viewer viewer) {
        double range = viewer.radius * 16.0;
        AABB box = new AABB(viewer.camera, viewer.camera).inflate(range, Math.max(range, 64), range);
        // The viewer's own body is included: the remote level is a separate ClientLevel, so it holds no copy of the
        // player, and the camera must be able to see them like any other player.
        List<Entity> found = new ArrayList<>(level.getEntities((Entity) null, box, entity -> !entity.isRemoved()));
        found.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(viewer.camera)));
        if (found.size() > MAX_ENTITIES) {
            found = found.subList(0, MAX_ENTITIES);
        }
        IntSet present = new IntOpenHashSet();
        Map<Integer, ?> tracked = ((ChunkMapAccessor) level.getChunkSource().chunkMap).createRc$entityMap();
        for (Entity entity : found) {
            present.add(entity.getId());
            if (viewer.entities.contains(entity.getId())) {
                updateGear(viewer, entity);
                continue;
            }
            Object trackedEntity = tracked.get(entity.getId());
            if (trackedEntity == null) {
                continue;
            }
            List<Packet<? super ClientGamePacketListener>> pairing = new ArrayList<>();
            ((TrackedEntityAccessor) trackedEntity).createRc$serverEntity()
                    .sendPairingData(viewer.player, new PacketAndPayloadAcceptor<>(pairing::add));
            pairing.forEach(packet -> queue(viewer, packet));
            viewer.entities.add(entity.getId());
            updateGear(viewer, entity);
        }
        IntSet gone = new IntOpenHashSet(viewer.entities);
        gone.removeAll(present);
        if (!gone.isEmpty()) {
            viewer.entities.removeAll(gone);
            gone.forEach(viewer.gear::remove);
            queue(viewer, new ClientboundRemoveEntitiesPacket(gone.toIntArray()));
        }
    }

    /** Tells the viewer what a paired player wears, on pairing and whenever it changes ({@link RemoteGear}). */
    private void updateGear(Viewer viewer, Entity entity) {
        if (!(entity instanceof Player player)) {
            return;
        }
        RemoteGear.Worn worn = RemoteGear.wornBy(player);
        RemoteGear.Worn told = viewer.gear.get(entity.getId());
        if (told != null && told.matches(worn)) {
            return;
        }
        viewer.gear.put(entity.getId(), worn);
        viewer.pending.add(new RemoteBatchPayload.Gear(entity.getId(), worn));
    }

    /* Weather. */

    private void sendWeather(ServerLevel level, Viewer viewer) {
        if (level.isRaining()) {
            queue(viewer, new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0.0F));
            queue(viewer, new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, level.getRainLevel(1.0F)));
            queue(viewer, new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, level.getThunderLevel(1.0F)));
        }
    }

    /* Batching. */

    @SuppressWarnings("unchecked")
    private void queue(Viewer viewer, Packet<?> packet) {
        if (packet instanceof ClientboundBundlePacket bundle) {
            for (Packet<? super ClientGamePacketListener> inner : bundle.subPackets()) {
                queue(viewer, inner);
            }
            return;
        }
        if (packet instanceof ClientboundCustomPayloadPacket custom) {
            queue(viewer, custom.payload());
            return;
        }
        viewer.pending.add(new RemoteBatchPayload.Vanilla((Packet<? super ClientGamePacketListener>) packet));
        // Chunks are large: a batch carries several, up to a size well under the payload limit.
        if (viewer.pendingBytes >= MAX_BATCH_BYTES || viewer.pending.size() >= MAX_BATCH) {
            flush(viewer);
        }
    }

    private void queue(Viewer viewer, CustomPacketPayload payload) {
        // Only Sable's sublevel payloads are understood by the remote context; other mods' payloads are not
        // forwarded, because their handlers would act on the player's own level.
        if (RemoteBatchPayload.supports(payload)) {
            viewer.pending.add(new RemoteBatchPayload.Sable(payload));
        }
    }

    private void flush(Viewer viewer) {
        if (viewer.pending.isEmpty()) {
            return;
        }
        RemoteBatchPayload batch = new RemoteBatchPayload(viewer.session, viewer.pending);
        viewer.pending.clear();
        viewer.pendingBytes = 0;
        PacketDistributor.sendToPlayer(viewer.player, batch);
    }
}
