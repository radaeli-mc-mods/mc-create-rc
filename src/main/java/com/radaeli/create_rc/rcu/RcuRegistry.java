package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.pilot.PilotOutput;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelObserver;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
 * block is missing, or when Sable destroys the sublevel that holds it.
 *
 * <p>Moves out of a sublevel are judged at the end of their tick: one that left the RCU static ends its pilots
 * (D05), and one that put it on a sublevel next to the RCU of another structure is a merge, in which one RCU is
 * drawn to stay and the others become aliases of it (D06).
 */
public final class RcuRegistry {
    static final Logger LOGGER = LoggerFactory.getLogger("create_rc.rcu");

    /** How often loaded installations are compared with the index, in ticks. */
    public static final int SWEEP_INTERVAL_TICKS = 20;

    private record PendingCheck(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private static final Set<PendingCheck> PENDING = new LinkedHashSet<>();
    private static final Set<RcuLocation> MOVING = new HashSet<>();

    /** An RCU that Sable moved off the sublevel {@code from}, judged once the move is over. */
    private record Arrival(UUID id, UUID from, ServerLevel level, BlockPos pos) {
    }

    private record LostSublevel(ServerLevel level, UUID id) {
    }

    private static final List<Arrival> ARRIVALS = new ArrayList<>();
    private static final Set<LostSublevel> LOST = new LinkedHashSet<>();
    private static final Set<ServerLevel> OBSERVED = Collections.newSetFromMap(new IdentityHashMap<>());

    private RcuRegistry() {
    }

    /** The index for {@code server}, loaded from disk on first use. */
    public static RcuIndex indexOf(MinecraftServer server) {
        return data(server).index();
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        server.getAllLevels().forEach(RcuRegistry::observe);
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
        judgeMoves(server);
        forgetLost(server);
        if (server.getTickCount() % SWEEP_INTERVAL_TICKS == 0) {
            sweep(server);
        }
    }

    public static void onServerStopping() {
        PENDING.clear();
        MOVING.clear();
        ARRIVALS.clear();
        LOST.clear();
        OBSERVED.clear();
    }

    /** The identity that answers for {@code id} after any merge (D06); {@code null} stays {@code null}. */
    @Nullable
    public static UUID resolve(MinecraftServer server, @Nullable UUID id) {
        return id == null ? null : indexOf(server).resolve(id);
    }

    /** Whether a merge retired {@code id}, so that the block carrying it is no installation any more. */
    public static boolean isRetired(MinecraftServer server, @Nullable UUID id) {
        return id != null && indexOf(server).isRetired(id);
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
        return isRcuAt(server, entry.location(), entry.id());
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

    /** Gives the RCU the name {@code typed}, cleaned, on the block and in the index; an empty one takes it away. */
    public static void rename(MinecraftServer server, RemoteControlUnitBlockEntity unit, String typed) {
        String name = RcuName.clean(typed);
        unit.setUnitName(name);
        RcuIndex index = indexOf(server);
        UUID id = unit.rcuId();
        if (id != null) {
            index.find(id).ifPresent(entry -> index.put(entry.withName(name)));
            markDirty(server);
        }
        LOGGER.info("RCU {} renamed", id);
    }

    /** The name of the installation that answers for {@code id}, or empty without a name or an installation. */
    public static String nameOf(MinecraftServer server, UUID id) {
        RcuIndex index = indexOf(server);
        return index.find(index.resolve(id)).map(RcuEntry::name).orElse("");
    }

    /** Whether Sable is moving the block at {@code pos} right now, so that its removal is not a destruction. */
    static boolean isMoving(ServerLevel level, BlockPos pos) {
        return MOVING.contains(locationOf(level, pos));
    }

    /**
     * The upgrades of {@code unit} changed: the block state shows them, and the index entry keeps a copy so their
     * effect can be read without the block. Takes effect on the next check of every session.
     */
    static void upgradesChanged(ServerLevel level, RemoteControlUnitBlockEntity unit) {
        unit.syncUpgradeState();
        UUID id = unit.rcuId();
        if (id == null) {
            return;
        }
        RcuAccessService.upgradesChanged(id);
        MinecraftServer server = level.getServer();
        RcuIndex index = indexOf(server);
        RcuLocation here = locationOf(level, unit.getBlockPos());
        index.find(id).filter(entry -> entry.location().equals(here) && !entry.upgrades().equals(unit.upgradeMirror()))
                .ifPresent(entry -> put(server, index, entry.withUpgrades(unit.upgradeMirror()), "upgrades changed"));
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
        if (index.isRetired(unit.rcuId())) {
            return;
        }
        UUID source = sublevelAt(from, fromPos);
        if (source == null) {
            source = index.find(unit.rcuId()).map(RcuEntry::sublevelId).orElse(null);
        }
        if (source != null) {
            ARRIVALS.add(new Arrival(unit.rcuId(), source, to, toPos.immutable()));
        }
        RcuEntry entry = index.find(unit.rcuId())
                .map(existing -> existing.withLocation(destination, sublevel))
                .map(existing -> mirrored(existing, unit))
                .orElseGet(() -> entryOf(unit, unit.rcuId(), destination, sublevel));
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

        switch (RcuReconciler.decide(blockId, existing, here, liveElsewhere, isRetired(server, blockId))) {
            case ASSIGN_NEW_ID -> mint(server, index, unit, here, sublevel, "placed");
            case REPLACE_COPIED_ID -> mint(server, index, unit, here, sublevel, "copied");
            case REGISTER -> put(server, index, entryOf(unit, blockId, here, sublevel), "registered");
            case CONFIRM -> {
                RcuEntry entry = mirrored(existing.get().withLocation(here, sublevel), unit);
                if (!entry.equals(existing.get())) {
                    put(server, index, entry, "sublevel, upgrades or name changed");
                }
            }
            case RELOCATE -> put(server, index,
                    mirrored(existing.get().withLocation(here, sublevel), unit), "relocated");
            case IGNORE_RETIRED -> {
            }
        }
    }

    /**
     * Looks at where the RCUs moved off a sublevel ended up. The blocks and the sublevels are in their final
     * place by now, which they are not necessarily while the move runs.
     */
    private static void judgeMoves(MinecraftServer server) {
        if (ARRIVALS.isEmpty()) {
            return;
        }
        List<Arrival> arrivals = List.copyOf(ARRIVALS);
        ARRIVALS.clear();
        Map<UUID, List<RcuMergeRules.Unit>> onto = new LinkedHashMap<>();
        Map<UUID, ServerLevel> levels = new LinkedHashMap<>();
        for (Arrival arrival : arrivals) {
            if (!isRcuAt(server, locationOf(arrival.level(), arrival.pos()), arrival.id())) {
                continue;
            }
            UUID sublevel = sublevelAt(arrival.level(), arrival.pos());
            if (sublevel == null) {
                disassembled(server, arrival.id());
            } else if (!sublevel.equals(arrival.from())) {
                onto.computeIfAbsent(sublevel, id -> new ArrayList<>())
                        .add(new RcuMergeRules.Unit(arrival.id(), arrival.from()));
                levels.put(sublevel, arrival.level());
            }
        }
        onto.forEach((sublevel, units) -> {
            Set<UUID> arrived = new HashSet<>();
            units.forEach(unit -> arrived.add(unit.id()));
            for (RcuEntry entry : indexOf(server).entries()) {
                if (sublevel.equals(entry.sublevelId()) && !arrived.contains(entry.id())
                        && isRcuAt(server, entry.location(), entry.id())) {
                    units.add(new RcuMergeRules.Unit(entry.id(), sublevel));
                }
            }
            if (RcuMergeRules.isMerge(units)) {
                merge(server, levels.get(sublevel), units);
            }
        });
    }

    /** Draws the RCU that stays and turns the others into aliases of it, saved so the draw never repeats. */
    private static void merge(MinecraftServer server, ServerLevel level, List<RcuMergeRules.Unit> units) {
        RcuIndex index = indexOf(server);
        UUID survivor = RcuMergeRules.survivor(units, level.random.nextInt(Integer.MAX_VALUE));
        Set<ServerPlayer> told = new LinkedHashSet<>();
        for (RcuMergeRules.Unit unit : units) {
            UUID retired = unit.id();
            Optional<RcuEntry> entry = index.find(retired);
            if (retired.equals(survivor) || entry.isEmpty() || !index.retire(retired, survivor)) {
                continue;
            }
            told.addAll(playersOn(server, retired));
            SessionRegistry.retarget(retired, survivor);
            refreshOutput(server, entry.get().location());
            LOGGER.info("RCU {} merged into {}; its identity is now an alias", retired, survivor);
        }
        markDirty(server);
        index.find(survivor).ifPresent(entry -> refreshOutput(server, entry.location()));
        // The survivor has its own access settings, which apply from now on to whoever came with an alias.
        PermissionService.reevaluate(server, survivor);
        Component message = Component.translatable("message.create_rc.rcu.merged");
        told.forEach(player -> player.displayClientMessage(message, true));
    }

    /** The installation became static: it keeps its identity, but it cannot be piloted any more (D05). */
    private static void disassembled(MinecraftServer server, UUID id) {
        Set<ServerPlayer> pilots = new LinkedHashSet<>();
        for (Session session : SessionRegistry.pilot().sessions()) {
            if (session.intent().rcuId().equals(id)) {
                playerOf(server, session).ifPresent(pilots::add);
            }
        }
        int closed = SessionRegistry.pilot().closeWhere(session -> session.intent().rcuId().equals(id),
                CloseReason.DISASSEMBLED);
        if (closed > 0) {
            Component message = Component.translatable("message.create_rc.pilot.disassembled");
            pilots.forEach(player -> player.displayClientMessage(message, true));
        }
    }

    private static Set<ServerPlayer> playersOn(MinecraftServer server, UUID rcuId) {
        Set<ServerPlayer> players = new LinkedHashSet<>();
        for (Session session : SessionRegistry.all()) {
            if (session.intent().rcuId().equals(rcuId)) {
                playerOf(server, session).ifPresent(players::add);
            }
        }
        return players;
    }

    private static Optional<ServerPlayer> playerOf(MinecraftServer server, Session session) {
        ServerPlayer player = server.getPlayerList().getPlayer(session.intent().playerId());
        return player != null ? Optional.of(player) : SessionRegistry.holderOf(session.id());
    }

    private static void observe(ServerLevel level) {
        if (OBSERVED.contains(level) || SubLevelContainer.getContainer(level) == null) {
            return;
        }
        OBSERVED.add(level);
        SubLevelContainer.getContainer(level).addObserver(new SubLevelObserver() {
            @Override
            public void onSubLevelRemoved(SubLevel subLevel, SubLevelRemovalReason reason) {
                // Unloading is not destruction: the sublevel comes back with its blocks.
                if (reason == SubLevelRemovalReason.REMOVED) {
                    LOST.add(new LostSublevel(level, subLevel.getUniqueId()));
                }
            }
        });
    }

    /**
     * Invalidates the RCUs that went down with a destroyed sublevel (PRD 7.5). Those that were moved off it
     * first, as a disassembly or a merge does, are already recorded elsewhere and are not affected.
     */
    private static void forgetLost(MinecraftServer server) {
        if (LOST.isEmpty()) {
            return;
        }
        List<LostSublevel> lost = List.copyOf(LOST);
        LOST.clear();
        for (LostSublevel sublevel : lost) {
            if (server.getLevel(sublevel.level().dimension()) != sublevel.level()) {
                continue;
            }
            RcuIndex index = indexOf(server);
            for (RcuEntry entry : index.entries()) {
                if (!sublevel.id().equals(entry.sublevelId())) {
                    continue;
                }
                index.remove(entry.id());
                markDirty(server);
                SessionRegistry.closeAllForRcu(entry.id(), CloseReason.RCU_DESTROYED);
                LOGGER.info("RCU {} went down with sublevel {}; identity invalidated", entry.id(), sublevel.id());
            }
        }
    }

    /** Makes the neighbours of the RCU at {@code location} read its output again, if its chunk is loaded. */
    private static void refreshOutput(MinecraftServer server, RcuLocation location) {
        ServerLevel level = levelOf(server, location);
        if (level != null && level.isLoaded(posOf(location))) {
            PilotOutput.refresh(level, posOf(location));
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
            if (!LoadedBlocks.isLoaded(level, pos)) {
                continue;
            }
            if (LoadedBlocks.entity(level, pos) instanceof RemoteControlUnitBlockEntity unit
                    && entry.id().equals(unit.rcuId())) {
                UUID sublevel = sublevelAt(level, pos);
                RcuEntry current = entry;
                if (!Objects.equals(sublevel, entry.sublevelId())) {
                    current = entry.withLocation(entry.location(), sublevel);
                    put(server, index, current, "sublevel changed");
                }
                // The block is the authority on its upgrades and name: a mismatch means a change that did not reach the
                // index.
                RcuEntry asBlock = mirrored(current, unit);
                if (!asBlock.equals(current)) {
                    put(server, index, asBlock, "upgrades or name changed");
                }
                unit.syncUpgradeState();
                SubLevel containing = Sable.HELPER.getContaining(level, pos);
                if (containing != null) {
                    rememberChunk(server, containing);
                }
                // A block saved while a pilot was active comes back powered, with no session behind it.
                if (PilotOutput.isStale(level, pos)) {
                    PilotOutput.refresh(level, pos);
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
        put(server, index, entryOf(unit, id, here, sublevel), reason);
    }

    /** The entry of an RCU that is not in the index yet, as its block has it. */
    private static RcuEntry entryOf(RemoteControlUnitBlockEntity unit, UUID id, RcuLocation here,
                                    @Nullable UUID sublevel) {
        return new RcuEntry(id, unit.owner(), unit.accessMode(), unit.allowedPlayers(), here, sublevel,
                unit.upgradeMirror(), unit.unitName());
    }

    /** {@code entry} with what the index copies from the block, its upgrades and its name, read again. */
    private static RcuEntry mirrored(RcuEntry entry, RemoteControlUnitBlockEntity unit) {
        return entry.withUpgrades(unit.upgradeMirror()).withName(unit.unitName());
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
        // Sessions ask this every tick: it must not keep the chunk loaded by asking.
        return LoadedBlocks.entity(level, posOf(location)) instanceof RemoteControlUnitBlockEntity unit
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
