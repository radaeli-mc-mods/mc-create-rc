package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.SessionRegistry;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side authority for RCU identity. It owns the persistent index and applies the rules from
 * {@link RcuReconciler} to the blocks that are actually loaded.
 *
 * <p>Block entities are checked at the end of the tick in which they load. Sable applies the NBT of
 * a moved block after placing it, so reading the identity inside {@code onLoad} would see an empty
 * value. Moves reported by {@link BlockSubLevelAssemblyListener} update the index directly: they are
 * authoritative and must not be treated as copies.
 *
 * <p>Destruction is recognised in {@code Block.onRemove}, except while a move is in progress. An
 * unloaded installation keeps its identity; it is invalidated only when its chunk is loaded and the
 * block is missing.
 */
public final class RcuRegistry {
    static final Logger LOGGER = LoggerFactory.getLogger("create_rc.rcu");

    /** How often loaded installations are compared with the index, in ticks. */
    public static final int SWEEP_INTERVAL_TICKS = 20;

    private record PendingCheck(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private static final Set<PendingCheck> PENDING = new LinkedHashSet<>();
    private static final Set<RcuLocation> MOVING = new HashSet<>();

    private RcuRegistry() {
    }

    /** The index for {@code server}, loaded from disk on first use. */
    public static RcuIndex indexOf(MinecraftServer server) {
        return data(server).index();
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!PENDING.isEmpty()) {
            List<PendingCheck> batch = List.copyOf(PENDING);
            PENDING.clear();
            for (PendingCheck check : batch) {
                ServerLevel level = server.getLevel(check.dimension());
                if (level != null && level.isLoaded(check.pos())) {
                    reconcile(server, level, check.pos());
                }
            }
        }
        if (server.getTickCount() % SWEEP_INTERVAL_TICKS == 0) {
            sweep(server);
        }
    }

    public static void onServerStopping() {
        PENDING.clear();
        MOVING.clear();
    }

    /** Diagnostics: the RCU identity stored on the block at {@code pos}, if it is an RCU. */
    @Nullable
    public static RemoteControlUnitBlockEntity unitAt(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit
                ? unit : null;
    }

    static void scheduleCheck(ServerLevel level, BlockPos pos) {
        PENDING.add(new PendingCheck(level.dimension(), pos.immutable()));
    }

    static void onRemoved(ServerLevel level, BlockPos pos) {
        RcuLocation location = locationOf(level, pos);
        if (MOVING.contains(location)) {
            return;
        }
        RcuIndex index = indexOf(level.getServer());
        Optional<UUID> id = index.idAt(location);
        if (id.isEmpty()) {
            return;
        }
        index.remove(id.get());
        markDirty(level.getServer());
        SessionRegistry.closeAllForRcu(id.get(), CloseReason.RCU_DESTROYED);
        LOGGER.info("RCU {} destroyed at {}; identity invalidated", id.get(), describe(location));
    }

    /**
     * Whether the installation can be used right now: its chunk is loaded and the block there still
     * carries the identity recorded in the index. Unloaded or missing installations are not ready.
     */
    public static boolean isReady(MinecraftServer server, RcuEntry entry) {
        ServerLevel level = levelOf(server, entry.location());
        if (level == null) {
            return false;
        }
        return level.isLoaded(posOf(entry.location()))
                && isRcuAt(server, entry.location(), entry.id());
    }

    /** The server level of an indexed installation, or {@code null} if that dimension is not known. */
    @Nullable
    public static ServerLevel levelOf(MinecraftServer server, RcuEntry entry) {
        return levelOf(server, entry.location());
    }

    /** Writes new access settings to the block and to the index. */
    public static void applyAccess(MinecraftServer server, RemoteControlUnitBlockEntity unit,
                                   AccessMode mode, Set<UUID> allowed) {
        unit.setAccess(mode, allowed);
        RcuIndex index = indexOf(server);
        UUID id = unit.rcuId();
        if (id != null) {
            index.find(id).ifPresent(entry -> index.put(entry.withAccess(mode, allowed)));
            markDirty(server);
        }
        LOGGER.info("RCU {} access set to {} with {} shared player(s)", id, mode, allowed.size());
    }

    static void beginMove(ServerLevel from, BlockPos fromPos) {
        MOVING.add(locationOf(from, fromPos));
    }

    static void endMove(ServerLevel from, BlockPos fromPos, ServerLevel to, BlockPos toPos) {
        MOVING.remove(locationOf(from, fromPos));
        if (!(to.getBlockEntity(toPos) instanceof RemoteControlUnitBlockEntity unit)) {
            return;
        }
        if (unit.rcuId() == null) {
            scheduleCheck(to, toPos);
            return;
        }
        RcuLocation destination = locationOf(to, toPos);
        UUID sublevel = sublevelAt(to, toPos);
        RcuIndex index = indexOf(to.getServer());
        RcuEntry entry = index.find(unit.rcuId())
                .map(existing -> existing.withLocation(destination, sublevel))
                .orElseGet(() -> new RcuEntry(unit.rcuId(), unit.owner(), unit.accessMode(),
                        unit.allowedPlayers(), destination, sublevel));
        put(to.getServer(), index, entry, "moved");
        // During an assembly the destination sublevel may not be registered yet, so the sublevel read above
        // can be missing; the next tick confirms it instead of waiting for the sweep.
        scheduleCheck(to, toPos);
    }

    private static void reconcile(MinecraftServer server, ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit) || unit.isRemoved()) {
            return;
        }
        RcuIndex index = indexOf(server);
        RcuLocation here = locationOf(level, pos);
        UUID blockId = unit.rcuId();
        Optional<RcuEntry> existing = blockId == null ? Optional.empty() : index.find(blockId);
        boolean liveElsewhere = existing.isPresent()
                && !existing.get().location().equals(here)
                && isRcuAt(server, existing.get().location(), blockId);
        UUID sublevel = sublevelAt(level, pos);

        switch (RcuReconciler.decide(blockId, existing, here, liveElsewhere)) {
            case ASSIGN_NEW_ID -> mint(server, index, unit, here, sublevel, "placed");
            case REPLACE_COPIED_ID -> mint(server, index, unit, here, sublevel, "copied");
            case REGISTER -> put(server, index,
                    new RcuEntry(blockId, unit.owner(), unit.accessMode(), unit.allowedPlayers(), here, sublevel),
                    "registered");
            case CONFIRM -> {
                RcuEntry entry = existing.get();
                if (!Objects.equals(entry.sublevelId(), sublevel)) {
                    put(server, index, entry.withLocation(here, sublevel), "sublevel changed");
                }
            }
            case RELOCATE -> put(server, index, existing.get().withLocation(here, sublevel), "relocated");
        }
    }

    /** Compares loaded installations with the index. Only loaded chunks are judged. */
    private static void sweep(MinecraftServer server) {
        RcuIndex index = indexOf(server);
        if (index.pruneChunks()) {
            markDirty(server);
        }
        for (RcuEntry entry : index.entries()) {
            ServerLevel level = levelOf(server, entry.location());
            if (level == null) {
                continue;
            }
            BlockPos pos = posOf(entry.location());
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit
                    && entry.id().equals(unit.rcuId())) {
                UUID sublevel = sublevelAt(level, pos);
                if (!Objects.equals(sublevel, entry.sublevelId())) {
                    put(server, index, entry.withLocation(entry.location(), sublevel), "sublevel changed");
                }
                SubLevel containing = Sable.HELPER.getContaining(level, pos);
                if (containing != null) {
                    rememberChunk(server, containing);
                }
                continue;
            }
            index.remove(entry.id());
            markDirty(server);
            SessionRegistry.closeAllForRcu(entry.id(), CloseReason.RCU_DESTROYED);
            LOGGER.info("RCU {} is not present at {} although the chunk is loaded; identity invalidated",
                    entry.id(), describe(entry.location()));
        }
    }

    /**
     * Records the world chunk where {@code sublevel} is now, if an indexed RCU sits on it. Cheap when the
     * chunk did not change: the index is only marked dirty on a change.
     */
    public static void rememberChunk(MinecraftServer server, SubLevel sublevel) {
        Vector3dc position = sublevel.logicalPose().position();
        SublevelChunk chunk = new SublevelChunk(sublevel.getLevel().dimension().location().toString(),
                Mth.floor(position.x()) >> 4, Mth.floor(position.z()) >> 4);
        RcuIndex index = indexOf(server);
        UUID id = sublevel.getUniqueId();
        boolean used = index.entries().stream().anyMatch(entry -> id.equals(entry.sublevelId()));
        if (used && index.rememberChunk(id, chunk)) {
            markDirty(server);
        }
    }

    /** The last world chunk recorded for {@code sublevel}, used to find it while it is unloaded. */
    public static Optional<SublevelChunk> lastChunk(MinecraftServer server, UUID sublevel) {
        return indexOf(server).lastChunk(sublevel);
    }

    /** The server level of a dimension recorded as a string, or {@code null} if it is not known. */
    @Nullable
    public static ServerLevel levelOf(MinecraftServer server, String dimension) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    private static void mint(MinecraftServer server, RcuIndex index, RemoteControlUnitBlockEntity unit,
                             RcuLocation here, @Nullable UUID sublevel, String reason) {
        UUID id = UUID.randomUUID();
        unit.setRcuId(id);
        put(server, index, new RcuEntry(id, unit.owner(), unit.accessMode(), unit.allowedPlayers(), here, sublevel),
                reason);
    }

    private static void put(MinecraftServer server, RcuIndex index, RcuEntry entry, String reason) {
        Optional<RcuEntry> displaced = index.put(entry);
        markDirty(server);
        LOGGER.info("RCU {} {} at {}", entry.id(), reason, describe(entry.location()));
        displaced.ifPresent(stale -> LOGGER.info("RCU {} replaced at {} by {}; stale entry removed",
                stale.id(), describe(stale.location()), entry.id()));
    }

    private static boolean isRcuAt(MinecraftServer server, RcuLocation location, UUID id) {
        ServerLevel level = levelOf(server, location);
        if (level == null) {
            return false;
        }
        BlockPos pos = posOf(location);
        return level.isLoaded(pos)
                && level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit
                && id.equals(unit.rcuId());
    }

    @Nullable
    private static UUID sublevelAt(Level level, BlockPos pos) {
        SubLevel sublevel = Sable.HELPER.getContaining(level, pos);
        return sublevel == null ? null : sublevel.getUniqueId();
    }

    private static RcuSavedData data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RcuSavedData.FACTORY, RcuSavedData.DATA_NAME);
    }

    private static void markDirty(MinecraftServer server) {
        data(server).setDirty();
    }

    @Nullable
    private static ServerLevel levelOf(MinecraftServer server, RcuLocation location) {
        ResourceLocation id = ResourceLocation.tryParse(location.dimension());
        if (id == null) {
            return null;
        }
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    static RcuLocation locationOf(Level level, BlockPos pos) {
        return new RcuLocation(level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    static BlockPos posOf(RcuLocation location) {
        return new BlockPos(location.x(), location.y(), location.z());
    }

    /** Where the block of an indexed installation was last seen. */
    public static BlockPos blockPosOf(RcuEntry entry) {
        return posOf(entry.location());
    }

    static String describe(RcuLocation location) {
        return location.dimension() + " " + location.x() + " " + location.y() + " " + location.z();
    }
}
