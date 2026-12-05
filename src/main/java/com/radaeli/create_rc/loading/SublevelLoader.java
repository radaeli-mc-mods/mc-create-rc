package com.radaeli.create_rc.loading;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Decoder;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.SublevelChunk;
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
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps requested sublevels, and the world chunks around them, loaded (PRD 8.3–8.5). Adapted from POC 02
 * ({@code src/poc}, ARQUITETURA D03).
 *
 * <p>Two layers are used, and neither survives a restart:
 * <ul>
 *     <li>Vanilla region tickets around the structure's world bounds, plus one ahead of its motion. They bring
 *     world chunks in asynchronously, which also lets Sable load a stored sublevel by itself, and they keep
 *     physics, entities, block entities and redstone ticking around it.</li>
 *     <li>Sable's force-load ticket on the loaded sublevel, so that it is not put back into storage when it
 *     outruns the world chunks. The ticket key cannot be decoded, so Sable drops it on the next load.</li>
 * </ul>
 *
 * <p>Simulation (sublevel) and world chunks are separate: the sublevel is "loaded" once Sable has it in
 * memory; the world chunks are whatever the region tickets have brought in so far. Client tracking is a third
 * responsibility and is not handled here (phase 5).
 *
 * <p>This class only loads what it is told to. Who asks, and for how long, is {@link LoadReferences}' job, in
 * {@link LoadingService}. Server thread only.
 */
public final class SublevelLoader {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.loading");

    private static final TicketType<UUID> CHUNK_TICKET =
            TicketType.create(CreateRcMod.MOD_ID + "_session", UUID::compareTo);

    /** Sable persists force-load tickets; a key that cannot be decoded is discarded on load, crash included. */
    private static final SubLevelLoadingTicketType<UUID> FORCE_TICKET = SubLevelLoadingTicketType.create(
            ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "session"),
            Codec.of(UUIDUtil.CODEC, Decoder.error("Session tickets are not restored")));

    public enum State {
        /** The sublevel is not in memory yet. */
        LOADING,
        /** Sable holds the sublevel, and it is force-loaded. */
        LOADED,
        /** Remote loading is disabled by the administrator; nothing is ticketed. */
        SUSPENDED,
        /** The sublevel was destroyed, or it could not be found or loaded in time. Nothing is ticketed. */
        FAILED
    }

    /** Where the structure was found, from most to least precise. */
    public enum Source { LOADED, HOLDING, LAST_KNOWN, UNRESOLVED }

    private record Location(double x, double z, double halfExtent, Source source) {
    }

    private static final class Request {
        private final String dimension;
        private final UUID sublevel;
        private final Set<LoadRegion.Anchor> anchors = new LinkedHashSet<>();
        private State state = State.LOADING;
        private Source source = Source.UNRESOLVED;
        private long loadingSince;
        @Nullable
        private ServerSubLevel ticketed;

        private Request(String dimension, UUID sublevel, long now) {
            this.dimension = dimension;
            this.sublevel = sublevel;
            this.loadingSince = now;
        }
    }

    private final Map<UUID, Request> requests = new HashMap<>();
    private final Set<UUID> destroyed = new HashSet<>();
    private final Map<ServerLevel, SubLevelObserver> observed = new IdentityHashMap<>();
    private final ChunkPresence presence = new ChunkPresence();

    /** Starts loading a sublevel, or does nothing when it is already requested. */
    public void request(MinecraftServer server, String dimension, UUID sublevel) {
        Request request = requests.computeIfAbsent(sublevel,
                id -> new Request(dimension, id, server.getTickCount()));
        if (request.state == State.FAILED) {
            // A new session tries again from scratch; the failure was reported to the previous ones.
            request.state = State.LOADING;
            request.loadingSince = server.getTickCount();
            destroyed.remove(sublevel);
        }
        update(server, request);
    }

    /** Stops loading a sublevel and removes every ticket it had. */
    public void release(MinecraftServer server, UUID sublevel) {
        Request request = requests.remove(sublevel);
        if (request != null) {
            drop(server, request);
            debug("released sublevel {}", sublevel);
        }
    }

    /** Follows every request: moves its tickets with the structure, and notices loading, failure and destruction. */
    public void tick(MinecraftServer server) {
        for (Request request : requests.values()) {
            if (request.state != State.FAILED) {
                update(server, request);
            }
        }
    }

    public void clear(MinecraftServer server) {
        requests.values().forEach(request -> drop(server, request));
        requests.clear();
        destroyed.clear();
        presence.clear();
        // Observers stay registered with their levels; forgetting them here would register them twice.
    }

    /** Forgets everything without touching the world, for a server that is already gone. */
    public void forget() {
        requests.clear();
        destroyed.clear();
        observed.clear();
        presence.clear();
    }

    @Nullable
    public State state(UUID sublevel) {
        Request request = requests.get(sublevel);
        return request == null ? null : request.state;
    }

    public Source source(UUID sublevel) {
        Request request = requests.get(sublevel);
        return request == null ? Source.UNRESOLVED : request.source;
    }

    public boolean isRequested(UUID sublevel) {
        return requests.containsKey(sublevel);
    }

    public int requestCount() {
        return requests.size();
    }

    /** Region tickets currently held, over every request. */
    public int chunkTicketCount() {
        return requests.values().stream().mapToInt(request -> request.anchors.size()).sum();
    }

    /** Sable force-load tickets currently held. */
    public int forceTicketCount() {
        return (int) requests.values().stream().filter(request -> request.ticketed != null).count();
    }

    /** The anchors of one request, for diagnostics. */
    public Set<LoadRegion.Anchor> anchorsOf(UUID sublevel) {
        Request request = requests.get(sublevel);
        return request == null ? Set.of() : Set.copyOf(request.anchors);
    }

    private void update(MinecraftServer server, Request request) {
        ServerLevel level = RcuRegistry.levelOf(server, request.dimension);
        if (level == null || destroyed.contains(request.sublevel)) {
            fail(server, request, level == null ? "unknown dimension" : "destroyed");
            return;
        }
        observe(level);
        if (!LoadingConfig.remoteLoading()) {
            if (request.state != State.SUSPENDED) {
                drop(server, request);
                request.state = State.SUSPENDED;
                debug("remote loading disabled; sublevel {} suspended", request.sublevel);
            }
            return;
        }
        if (request.state == State.SUSPENDED) {
            request.state = State.LOADING;
            request.loadingSince = server.getTickCount();
        }
        // A level without players or forced chunks stops ticking entities and block entities after 300 ticks;
        // region tickets and Sable tickets do not count as activity (POC 02).
        level.resetEmptyTime();

        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        ServerSubLevel subLevel = loaded(container, request.sublevel);
        Location location = locate(server, container, request.sublevel, subLevel);
        if (location != null && request.source == Source.UNRESOLVED) {
            request.source = location.source();
        }

        Set<LoadRegion.Anchor> wanted = new LinkedHashSet<>();
        if (location != null) {
            double velocityX = 0;
            double velocityZ = 0;
            if (subLevel != null) {
                Vector3d velocity = RigidBodyHandle.of(subLevel).getLinearVelocity(new Vector3d());
                velocityX = velocity.x;
                velocityZ = velocity.z;
            }
            wanted.addAll(LoadRegion.anchors(location.x(), location.z(), location.halfExtent(), velocityX, velocityZ,
                    LoadingConfig.simulationRadius(), LoadingConfig.anticipationChunks()));
            if (!LoadingConfig.allowTerrainGeneration()) {
                wanted.removeIf(anchor -> !presence.exists(level, new ChunkPos(anchor.chunkX(), anchor.chunkZ())));
            }
        }
        apply(level, request, wanted);

        if (subLevel != null) {
            if (request.ticketed != subLevel) {
                removeForceTicket(container, request);
                container.addForceLoadTicket(subLevel, FORCE_TICKET, request.sublevel);
                request.ticketed = subLevel;
            }
            RcuRegistry.rememberChunk(server, subLevel);
            if (request.state != State.LOADED) {
                debug("sublevel {} loaded (found by {})", request.sublevel, request.source);
            }
            request.state = State.LOADED;
        } else {
            if (request.state == State.LOADED) {
                // Unloaded under us, for instance by a command: look for it again.
                removeForceTicket(container, request);
                request.state = State.LOADING;
                request.loadingSince = server.getTickCount();
            }
            if (server.getTickCount() - request.loadingSince > LoadingConfig.loadTimeoutTicks()) {
                fail(server, request, location == null ? "not found" : "did not load in time");
            }
        }
    }

    @Nullable
    private static Location locate(MinecraftServer server, ServerSubLevelContainer container, UUID sublevel,
                                   @Nullable ServerSubLevel subLevel) {
        if (subLevel != null) {
            return of(subLevel.boundingBox(), Source.LOADED);
        }
        HoldingSubLevel holding = container.getHoldingChunkMap().getHoldingSubLevel(sublevel);
        if (holding != null) {
            return of(holding.data().bounds(), Source.HOLDING);
        }
        return RcuRegistry.lastChunk(server, sublevel)
                .map(SublevelLoader::of)
                .orElse(null);
    }

    private static Location of(BoundingBox3dc bounds, Source source) {
        double halfExtent = Math.max(bounds.maxX() - bounds.minX(), bounds.maxZ() - bounds.minZ()) / 2.0;
        return new Location((bounds.minX() + bounds.maxX()) / 2.0, (bounds.minZ() + bounds.maxZ()) / 2.0,
                halfExtent, source);
    }

    private static Location of(SublevelChunk chunk) {
        return new Location(chunk.x() * 16 + 8, chunk.z() * 16 + 8, 0, Source.LAST_KNOWN);
    }

    /** Adds before removing, so the overlap between two positions never drops to unloaded. */
    private static void apply(ServerLevel level, Request request, Set<LoadRegion.Anchor> wanted) {
        for (LoadRegion.Anchor anchor : wanted) {
            if (!request.anchors.contains(anchor)) {
                level.getChunkSource().addRegionTicket(CHUNK_TICKET, chunkOf(anchor), anchor.distance(),
                        request.sublevel);
            }
        }
        for (LoadRegion.Anchor anchor : request.anchors) {
            if (!wanted.contains(anchor)) {
                level.getChunkSource().removeRegionTicket(CHUNK_TICKET, chunkOf(anchor), anchor.distance(),
                        request.sublevel);
            }
        }
        request.anchors.clear();
        request.anchors.addAll(wanted);
    }

    private static ChunkPos chunkOf(LoadRegion.Anchor anchor) {
        return new ChunkPos(anchor.chunkX(), anchor.chunkZ());
    }

    private void fail(MinecraftServer server, Request request, String why) {
        drop(server, request);
        request.state = State.FAILED;
        LOGGER.info("Loading of sublevel {} failed: {}", request.sublevel, why);
    }

    private static void drop(MinecraftServer server, Request request) {
        ServerLevel level = RcuRegistry.levelOf(server, request.dimension);
        if (level == null) {
            request.anchors.clear();
            request.ticketed = null;
            return;
        }
        removeForceTicket(SubLevelContainer.getContainer(level), request);
        apply(level, request, Set.of());
    }

    private static void removeForceTicket(ServerSubLevelContainer container, Request request) {
        if (request.ticketed != null) {
            container.removeForceLoadTicket(request.ticketed, FORCE_TICKET, request.sublevel);
            request.ticketed = null;
        }
    }

    @Nullable
    private static ServerSubLevel loaded(ServerSubLevelContainer container, UUID id) {
        return container.getSubLevel(id) instanceof ServerSubLevel subLevel && !subLevel.isRemoved()
                ? subLevel : null;
    }

    private void observe(ServerLevel level) {
        observed.computeIfAbsent(level, key -> {
            SubLevelObserver observer = new SubLevelObserver() {
                @Override
                public void onSubLevelRemoved(SubLevel subLevel, SubLevelRemovalReason reason) {
                    MinecraftServer server = key.getServer();
                    if (reason == SubLevelRemovalReason.REMOVED) {
                        if (requests.containsKey(subLevel.getUniqueId())) {
                            destroyed.add(subLevel.getUniqueId());
                        }
                    } else {
                        // Unloaded: remember where, so it can be found again.
                        RcuRegistry.rememberChunk(server, subLevel);
                    }
                }
            };
            SubLevelContainer.getContainer(key).addObserver(observer);
            return observer;
        });
    }

    private static void debug(String message, Object... arguments) {
        if (LoadingConfig.debugLogging()) {
            LOGGER.info(message, arguments);
        }
    }
}
