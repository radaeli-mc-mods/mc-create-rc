package com.radaeli.create_rc.poc.loading;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Decoder;
import com.radaeli.create_rc.poc.CreateRcPocMod;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelObserver;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.HoldingSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.holding.GlobalSavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import dev.ryanhcode.sable.sublevel.tracking_points.TrackingPoint;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * POC 02. Keeps one sublevel and the chunks around it loaded while at least one holder
 * asks for it, including a sublevel that is currently unloaded.
 *
 * <p>Two layers are needed. Vanilla region tickets bring in world chunks asynchronously,
 * which also lets Sable load a stored sublevel by itself. Sable's force-load ticket then
 * stops the loaded sublevel from being moved back to storage when it outruns the chunks.
 * Neither layer survives a restart.
 */
public final class SubLevelLoader {
    public static final int SIMULATION_RADIUS = 4;
    public static final int ANTICIPATION_CHUNKS = 2;
    public static final int GRACE_TICKS = 100;
    public static final int LOAD_TIMEOUT_TICKS = 600;
    public static final SubLevelLoader INSTANCE = new SubLevelLoader();

    private static final TicketType<UUID> CHUNK_TICKET =
            TicketType.create(CreateRcPocMod.MOD_ID + "_remote_sublevel", UUID::compareTo);

    /**
     * Sable persists force-load tickets and restores them on world load. A key that cannot
     * be decoded makes Sable discard the ticket, which also covers a crash.
     */
    private static final SubLevelLoadingTicketType<UUID> FORCE_TICKET = SubLevelLoadingTicketType.create(
            ResourceLocation.fromNamespaceAndPath(CreateRcPocMod.MOD_ID, "session"),
            Codec.of(UUIDUtil.CODEC, Decoder.error("Session tickets are not restored")));

    public enum State { LOADING, LOADED, FAILED }

    /** Where the chunk to ticket was found, from most to least precise. */
    public enum Source { LOADED, HOLDING, TRACKING_POINT, LAST_KNOWN, UNRESOLVED }

    /** What an RCU would persist to find its structure again. */
    public record Reference(ResourceKey<Level> dimension, UUID subLevelId, UUID trackingPointId) {
    }

    private record Anchor(ChunkPos chunk, int distance) {
    }

    private record Location(double x, double z, double halfExtent, Source source) {
    }

    private static final class Request {
        private final Reference reference;
        private final Set<UUID> holders = new HashSet<>();
        private final Set<Anchor> anchors = new HashSet<>();
        private State state = State.LOADING;
        private Source firstSource = Source.UNRESOLVED;
        private int loadingSince;
        private int releaseAt = -1;
        @Nullable
        private ServerSubLevel ticketed;

        private Request(Reference reference) {
            this.reference = reference;
        }
    }

    private final Map<UUID, Request> requests = new HashMap<>();
    /** Last position of every registered sublevel. The real mod persists this in its index. */
    private final Map<UUID, ChunkPos> lastKnown = new HashMap<>();
    private final Set<UUID> destroyed = new HashSet<>();
    private final Map<ServerLevel, SubLevelObserver> observed = new IdentityHashMap<>();
    private boolean keepDimensionAwake = true;
    private int simulationRadius = SIMULATION_RADIUS;

    private SubLevelLoader() {
    }

    /** Called while the sublevel is loaded, e.g. when an RCU is paired. */
    public Reference register(ServerSubLevel subLevel, Vec3 anchorInPlot) {
        ServerLevel level = subLevel.getLevel();
        observe(level);
        UUID point = SubLevelTrackingPointSavedData.getOrLoad(level).generateTrackingPoint(anchorInPlot, subLevel);
        remember(subLevel);
        return new Reference(level.dimension(), subLevel.getUniqueId(), point);
    }

    public void unregister(MinecraftServer server, Reference reference) {
        ServerLevel level = server.getLevel(reference.dimension());
        if (level != null) {
            SubLevelTrackingPointSavedData.getOrLoad(level).removeTrackingPoint(reference.trackingPointId());
        }
        lastKnown.remove(reference.subLevelId());
        destroyed.remove(reference.subLevelId());
    }

    public void acquire(MinecraftServer server, Reference reference, UUID holder) {
        Request request = requests.computeIfAbsent(reference.subLevelId(), id -> {
            Request created = new Request(reference);
            created.loadingSince = server.getTickCount();
            return created;
        });
        if (request.state == State.FAILED) {
            request.state = State.LOADING;
            request.loadingSince = server.getTickCount();
        }
        request.holders.add(holder);
        request.releaseAt = -1;
        update(server, request);
    }

    /** The structure stays loaded for the grace period after the last holder leaves. */
    public void release(MinecraftServer server, UUID subLevelId, UUID holder) {
        Request request = requests.get(subLevelId);
        if (request != null && request.holders.remove(holder) && request.holders.isEmpty()) {
            request.releaseAt = server.getTickCount() + GRACE_TICKS;
        }
    }

    public void tick(MinecraftServer server) {
        Iterator<Request> iterator = requests.values().iterator();
        while (iterator.hasNext()) {
            Request request = iterator.next();
            if (request.releaseAt >= 0 && server.getTickCount() >= request.releaseAt) {
                drop(server, request);
                iterator.remove();
            } else if (request.state != State.FAILED) {
                update(server, request);
            }
        }
    }

    public void shutdown(MinecraftServer server) {
        requests.values().forEach(request -> drop(server, request));
        requests.clear();
        lastKnown.clear();
        destroyed.clear();
        observed.clear();
        keepDimensionAwake = true;
        simulationRadius = SIMULATION_RADIUS;
    }

    @Nullable
    public State state(UUID subLevelId) {
        Request request = requests.get(subLevelId);
        return request == null ? null : request.state;
    }

    public Source firstSource(UUID subLevelId) {
        Request request = requests.get(subLevelId);
        return request == null ? Source.UNRESOLVED : request.firstSource;
    }

    public int requestCount() {
        return requests.size();
    }

    public int chunkTicketCount() {
        return requests.values().stream().mapToInt(request -> request.anchors.size()).sum();
    }

    /** Profiling knob for the radius around the structure, in chunks. */
    public void setSimulationRadius(int chunks) {
        simulationRadius = chunks;
    }

    /** Test control: shows what happens to a dimension without players when disabled. */
    public void setKeepDimensionAwake(boolean value) {
        keepDimensionAwake = value;
    }

    private void update(MinecraftServer server, Request request) {
        ServerLevel level = server.getLevel(request.reference.dimension());
        if (level == null || destroyed.contains(request.reference.subLevelId())) {
            fail(server, request);
            return;
        }
        observe(level);
        // A level without players or forced chunks stops ticking entities and block entities
        // after 300 ticks; region tickets and Sable tickets do not count.
        if (keepDimensionAwake) {
            level.resetEmptyTime();
        }

        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        ServerSubLevel subLevel = loaded(container, request.reference.subLevelId());
        Location location = locate(level, container, request.reference, subLevel);
        if (request.firstSource == Source.UNRESOLVED) {
            request.firstSource = location == null ? Source.UNRESOLVED : location.source();
        }

        Set<Anchor> wanted = new HashSet<>();
        if (location != null) {
            int distance = Mth.ceil(location.halfExtent() / 16.0) + simulationRadius + 2;
            wanted.add(anchor(location.x(), location.z(), distance));
            if (subLevel != null) {
                Vector3d velocity = RigidBodyHandle.of(subLevel).getLinearVelocity(new Vector3d());
                velocity.y = 0;
                if (velocity.lengthSquared() > 1.0) {
                    velocity.normalize(ANTICIPATION_CHUNKS * 16.0);
                    wanted.add(anchor(location.x() + velocity.x, location.z() + velocity.z, distance));
                }
            }
        }
        apply(level, request, wanted);

        if (subLevel != null) {
            if (request.ticketed != subLevel) {
                removeForceTicket(container, request);
                container.addForceLoadTicket(subLevel, FORCE_TICKET, request.reference.subLevelId());
                request.ticketed = subLevel;
            }
            remember(subLevel);
            request.state = State.LOADED;
        } else {
            if (request.state == State.LOADED) {
                request.state = State.LOADING;
                request.loadingSince = server.getTickCount();
            }
            if (server.getTickCount() - request.loadingSince > LOAD_TIMEOUT_TICKS) {
                fail(server, request);
            }
        }
    }

    @Nullable
    private Location locate(ServerLevel level, ServerSubLevelContainer container, Reference reference,
                            @Nullable ServerSubLevel subLevel) {
        if (subLevel != null) {
            return of(subLevel.boundingBox(), Source.LOADED);
        }
        HoldingSubLevel holding = container.getHoldingChunkMap().getHoldingSubLevel(reference.subLevelId());
        if (holding != null) {
            return of(holding.data().bounds(), Source.HOLDING);
        }
        TrackingPoint point = SubLevelTrackingPointSavedData.getOrLoad(level)
                .getTrackingPoint(reference.trackingPointId());
        if (point != null) {
            GlobalSavedSubLevelPointer pointer = point.lastSavedSubLevelPointer();
            if (pointer != null) {
                return of(pointer.chunkPos(), Source.TRACKING_POINT);
            }
        }
        ChunkPos chunk = lastKnown.get(reference.subLevelId());
        return chunk == null ? null : of(chunk, Source.LAST_KNOWN);
    }

    private static Location of(BoundingBox3dc bounds, Source source) {
        double halfExtent = Math.max(bounds.maxX() - bounds.minX(), bounds.maxZ() - bounds.minZ()) / 2.0;
        return new Location((bounds.minX() + bounds.maxX()) / 2.0, (bounds.minZ() + bounds.maxZ()) / 2.0,
                halfExtent, source);
    }

    private static Location of(ChunkPos chunk, Source source) {
        return new Location(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 0, source);
    }

    private static Anchor anchor(double x, double z, int distance) {
        return new Anchor(new ChunkPos(Mth.floor(x) >> 4, Mth.floor(z) >> 4), distance);
    }

    /** Adds before removing so that the overlap between two positions never unloads. */
    private static void apply(ServerLevel level, Request request, Set<Anchor> wanted) {
        UUID key = request.reference.subLevelId();
        for (Anchor anchor : wanted) {
            if (!request.anchors.contains(anchor)) {
                level.getChunkSource().addRegionTicket(CHUNK_TICKET, anchor.chunk(), anchor.distance(), key);
            }
        }
        for (Anchor anchor : request.anchors) {
            if (!wanted.contains(anchor)) {
                level.getChunkSource().removeRegionTicket(CHUNK_TICKET, anchor.chunk(), anchor.distance(), key);
            }
        }
        request.anchors.clear();
        request.anchors.addAll(wanted);
    }

    private void fail(MinecraftServer server, Request request) {
        drop(server, request);
        request.state = State.FAILED;
    }

    private void drop(MinecraftServer server, Request request) {
        ServerLevel level = server.getLevel(request.reference.dimension());
        if (level == null) {
            return;
        }
        removeForceTicket(SubLevelContainer.getContainer(level), request);
        apply(level, request, Set.of());
    }

    private static void removeForceTicket(ServerSubLevelContainer container, Request request) {
        if (request.ticketed != null) {
            container.removeForceLoadTicket(request.ticketed, FORCE_TICKET, request.reference.subLevelId());
            request.ticketed = null;
        }
    }

    @Nullable
    private static ServerSubLevel loaded(ServerSubLevelContainer container, UUID id) {
        return container.getSubLevel(id) instanceof ServerSubLevel subLevel && !subLevel.isRemoved()
                ? subLevel : null;
    }

    private void remember(SubLevel subLevel) {
        Vector3d position = new Vector3d(subLevel.logicalPose().position());
        lastKnown.put(subLevel.getUniqueId(),
                new ChunkPos(Mth.floor(position.x) >> 4, Mth.floor(position.z) >> 4));
    }

    private void observe(ServerLevel level) {
        observed.computeIfAbsent(level, key -> {
            SubLevelObserver observer = new SubLevelObserver() {
                @Override
                public void onSubLevelRemoved(SubLevel subLevel, SubLevelRemovalReason reason) {
                    if (!lastKnown.containsKey(subLevel.getUniqueId())) {
                        return;
                    }
                    if (reason == SubLevelRemovalReason.REMOVED) {
                        destroyed.add(subLevel.getUniqueId());
                    } else {
                        remember(subLevel);
                    }
                }
            };
            SubLevelContainer.getContainer(key).addObserver(observer);
            return observer;
        });
    }
}
