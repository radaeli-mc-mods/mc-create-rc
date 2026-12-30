package com.radaeli.create_rc.range;

import com.radaeli.create_rc.control.ConnectedStructure;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.HoldingSubLevel;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The range of remote links in the game: what the player's setup gives ({@link ReachRules}), where the
 * installation is, and the temporary goggles readout of both.
 *
 * <p>Server thread only.
 */
public final class RemoteReach {
    /** Ticks between two readouts sent to the goggles. */
    static final int STATUS_INTERVAL_TICKS = 5;

    /** Players that were last sent a visible readout, so the next empty one hides it once. */
    private static final Set<UUID> SHOWING = new HashSet<>();

    /** How far the stored place of a sublevel may be from where its RCU was seen and still be the same place. */
    private static final double SEEN_TOLERANCE = 64;
    /** Where the RCU of a sublevel was while it was last loaded, by sublevel. In memory only. */
    private static final Map<UUID, Seen> LAST_SEEN = new HashMap<>();

    private record Seen(UUID rcu, Vec3 position) {
    }

    private RemoteReach() {
    }

    /**
     * The range the installation's antenna gives an extended link; {@link LinkRange#NONE} without an antenna or for an
     * unknown installation. Read from the index entry, so it needs neither the block nor its chunk, and it follows
     * a change of antenna on the next call.
     */
    public static LinkRange installationRange(MinecraftServer server, UUID rcuId) {
        return PermissionService.entry(server, rcuId)
                .map(entry -> AntennaRanges.of(entry.antennaTier(), LoadingConfig.rangeSettings()))
                .orElse(LinkRange.NONE);
    }

    /** What the link to {@code rcuId} has: the player's view and the installation's antenna. */
    public static ReachRules.Setup setupOf(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        return new ReachRules.Setup(FpvService.isObserving(player.getUUID(), rcuId), installationRange(server, rcuId));
    }

    /**
     * The link of an FPV view.
     *
     * @param known     the installation's position is known; otherwise the other fields describe a perfect link,
     *                  because a pose that cannot be read is no reason to cut a view
     * @param quality   range, signal quality and bars at the player's distance
     * @param noAntenna the installation has no antenna, so the view reaches only Create's native range
     */
    public record FpvLink(boolean known, LinkQuality quality, boolean noAntenna) {
        public static final FpvLink UNKNOWN = new FpvLink(false, LinkQuality.FULL, false);

        public boolean outOfRange() {
            return known && !quality.inRange();
        }
    }

    /**
     * How far an FPV view reaches: the longer of Create's native range and the antenna's, in the installation's
     * dimension; only an unlimited antenna reaches other dimensions (PROPOSTA 4.1).
     */
    public static LinkRange fpvRange(MinecraftServer server, UUID rcuId) {
        return LinkRange.blocks(nativeRange()).max(installationRange(server, rcuId));
    }

    /** The FPV link between {@code player} and the installation {@code rcuId} right now. */
    public static FpvLink fpvLink(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        Optional<ReachRules.Position> position = positionOf(server, player, rcuId);
        if (position.isEmpty()) {
            return FpvLink.UNKNOWN;
        }
        LinkQuality quality = LinkQuality.of(fpvRange(server, rcuId), position.get().sameDimension(),
                position.get().distance(), LoadingConfig.rangeSettings().degradationZone());
        boolean noAntenna = PermissionService.entry(server, rcuId).map(entry -> entry.antennaTier() <= 0).orElse(true);
        return new FpvLink(true, quality, noAntenna);
    }

    /** Whether the pilot's inputs reach the installation through the extension right now. */
    public static boolean routes(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        ReachRules.Setup setup = setupOf(server, player, rcuId);
        if (ReachRules.extension(setup).isNone()) {
            return false;
        }
        return positionOf(server, player, rcuId).map(position -> ReachRules.routes(setup, position)).orElse(false);
    }

    /** Where the installation is from the player's point of view; empty when its pose is not known. */
    public static Optional<ReachRules.Position> positionOf(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        return PermissionService.entry(server, rcuId).flatMap(entry -> {
            ServerLevel level = RcuRegistry.levelOf(server, entry);
            if (level == null) {
                return Optional.empty();
            }
            if (!level.dimension().equals(player.level().dimension())) {
                return Optional.of(ReachRules.Position.ELSEWHERE);
            }
            return worldPosition(server, level, entry, player.getY())
                    .map(pos -> new ReachRules.Position(true, pos.distanceTo(player.position())));
        });
    }

    /**
     * Where the RCU is in the world of its own dimension, the same place the range is measured to; empty when its
     * pose is not known. {@code y} stands for the height when only the chunk of an unloaded sublevel is.
     */
    public static Optional<Vec3> worldPositionOf(MinecraftServer server, UUID rcuId, double y) {
        return PermissionService.entry(server, rcuId).flatMap(entry -> {
            ServerLevel level = RcuRegistry.levelOf(server, entry);
            return level == null ? Optional.empty() : worldPosition(server, level, entry, y);
        });
    }

    private static Optional<Vec3> worldPosition(MinecraftServer server, ServerLevel level, RcuEntry entry, double y) {
        return loadedPosition(level, entry).or(() -> storedPosition(server, level, entry, y));
    }

    /**
     * Whether the inputs of a pilot of {@code player} reach the installation, by Create's native range or through the
     * extension. True when the installation's position is not known, which is no reason to let go of it.
     */
    public static boolean pilotReaches(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        return positionOf(server, player, rcuId)
                .map(position -> ReachRules.transmitterRoutes(setupOf(server, player, rcuId), position, nativeRange()))
                .orElse(true);
    }

    /** Create's own link range, the one that applies without the extension. */
    public static int nativeRange() {
        return AllConfigs.server().logistics.linkRange.get();
    }

    /** The centre of the RCU in the world: through its sublevel's pose, or the block itself when static. */
    private static Optional<Vec3> loadedPosition(ServerLevel level, RcuEntry entry) {
        BlockPos pos = RcuRegistry.blockPosOf(entry);
        Vec3 centre = Vec3.atCenterOf(pos);
        if (entry.sublevelId() == null) {
            return Optional.of(centre);
        }
        if (SubLevelContainer.getContainer(level).getSubLevel(entry.sublevelId()) instanceof ServerSubLevel subLevel) {
            Vec3 world = subLevel.logicalPose().transformPosition(centre);
            LAST_SEEN.put(entry.sublevelId(), new Seen(entry.id(), world));
            return Optional.of(world);
        }
        return Optional.empty();
    }

    /**
     * Where an unloaded sublevel is, from what Sable saved of it, read as {@code SublevelLoader} reads it: the bounds
     * of the stored sublevel, or the last chunk it was seen in, which has no height, so {@code y} stands for it. The
     * place where the RCU was seen last is used instead while it agrees with that, since it is exact.
     */
    private static Optional<Vec3> storedPosition(MinecraftServer server, ServerLevel level, RcuEntry entry, double y) {
        UUID sublevel = entry.sublevelId();
        if (sublevel == null) {
            return Optional.empty();
        }
        HoldingSubLevel holding = SubLevelContainer.getContainer(level) instanceof ServerSubLevelContainer container
                ? container.getHoldingChunkMap().getHoldingSubLevel(sublevel) : null;
        String dimension = level.dimension().location().toString();
        Optional<Vec3> stored = holding != null
                ? Optional.of(centreOf(holding.data().bounds()))
                : RcuRegistry.lastChunk(server, sublevel)
                        .filter(chunk -> chunk.dimension().equals(dimension))
                        .map(chunk -> new Vec3(chunk.x() * 16 + 8, y, chunk.z() * 16 + 8));
        Seen seen = LAST_SEEN.get(sublevel);
        if (seen != null && seen.rcu().equals(entry.id()) && stored
                .map(found -> Math.hypot(found.x - seen.position().x, found.z - seen.position().z) <= SEEN_TOLERANCE)
                .orElse(true)) {
            return Optional.of(seen.position());
        }
        return stored;
    }

    private static Vec3 centreOf(BoundingBox3dc bounds) {
        return new Vec3((bounds.minX() + bounds.maxX()) / 2, (bounds.minY() + bounds.maxY()) / 2,
                (bounds.minZ() + bounds.maxZ()) / 2);
    }

    /* Temporary goggles readout (debug aid for the range work). */

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % STATUS_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            FpvPayloads.ReachStatus status = statusFor(server, player);
            if (status != null) {
                SHOWING.add(player.getUUID());
                PacketDistributor.sendToPlayer(player, status);
            } else if (SHOWING.remove(player.getUUID())) {
                PacketDistributor.sendToPlayer(player, FpvPayloads.ReachStatus.HIDDEN);
            }
        }
    }

    public static void onServerStopping() {
        SHOWING.clear();
        LAST_SEEN.clear();
    }

    /**
     * The readout for a player who observes an installation or wears goggles bound to one; {@code null} for
     * everyone else.
     */
    @Nullable
    static FpvPayloads.ReachStatus statusFor(MinecraftServer server, ServerPlayer player) {
        UUID rcuId = FpvService.observedRcu(player.getUUID())
                .orElseGet(() -> RcuRegistry.resolve(server, FpvGoggles.wornBinding(player)));
        if (rcuId == null) {
            return null;
        }
        Optional<ReachRules.Position> position = positionOf(server, player, rcuId);
        LinkRange extension = ReachRules.extension(setupOf(server, player, rcuId));
        boolean routed = SessionRegistry.pilot().sessions().stream()
                .anyMatch(session -> isPilotOf(session, player.getUUID(), rcuId)
                        && RemoteSignalRouter.INSTANCE.isBound(session.id()));
        int[] census = receiverCensus(server, rcuId);
        return new FpvPayloads.ReachStatus(true,
                position.map(found -> (float) found.distance()).orElse(-1f),
                position.map(ReachRules.Position::sameDimension).orElse(true),
                extension.encode(), nativeRange(), routed, census[0], census[1]);
    }

    /** How far from the installation the receivers of other structures are counted. */
    static final double NEARBY_SUBLEVEL_RANGE = 64;

    /**
     * Redstone Link receivers on the installation's structure (its sublevel and those joined to it), and on other
     * sublevels near it. The extension only reaches the first group (PRD 5.3). Debug aid for the range work.
     */
    static int[] receiverCensus(MinecraftServer server, UUID rcuId) {
        int[] census = new int[2];
        Optional<RcuEntry> found = PermissionService.entry(server, rcuId);
        if (found.isEmpty() || found.get().sublevelId() == null) {
            return census;
        }
        RcuEntry entry = found.get();
        ServerLevel level = RcuRegistry.levelOf(server, entry);
        Optional<Vec3> centre = level == null ? Optional.empty() : loadedPosition(level, entry);
        if (centre.isEmpty()) {
            return census;
        }
        Set<UUID> structure = ConnectedStructure.of(level, entry.sublevelId());
        Set<IRedstoneLinkable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Set<IRedstoneLinkable> network : Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(level).values()) {
            for (IRedstoneLinkable link : network) {
                if (!link.isListening() || !seen.add(link)) {
                    continue;
                }
                SubLevel containing = Sable.HELPER.getContaining(level, link.getLocation());
                if (containing == null) {
                    continue;
                }
                if (structure.contains(containing.getUniqueId())) {
                    census[0]++;
                } else if (containing.logicalPose().position().distance(centre.get().x, centre.get().y, centre.get().z)
                        <= NEARBY_SUBLEVEL_RANGE) {
                    census[1]++;
                }
            }
        }
        return census;
    }

    /** Why a pilot of {@code player} on {@code rcuId} is not routed now, or {@code null} when it is routable. */
    @Nullable
    public static String routeBlocker(MinecraftServer server, @Nullable ServerPlayer player, UUID rcuId) {
        if (player == null) {
            return "player unknown";
        }
        ReachRules.Setup setup = setupOf(server, player, rcuId);
        if (!setup.fpvConnected()) {
            return "no active FPV view of this installation";
        }
        Optional<ReachRules.Position> position = positionOf(server, player, rcuId);
        if (position.isEmpty()) {
            return "installation pose unknown";
        }
        if (ReachRules.extension(setup).isNone()) {
            return "the RCU has no antenna";
        }
        if (!ReachRules.routes(setup, position.get())) {
            return "out of range (" + ReachRules.extension(setup) + ", " + (int) position.get().distance() + " blocks)";
        }
        return null;
    }

    /**
     * Why a worn transmitter of {@code player} is not routed to {@code rcuId} now, or {@code null} when it is: out
     * of both Create's native range and the view's extension.
     */
    @Nullable
    public static String transmitterRouteBlocker(MinecraftServer server, @Nullable ServerPlayer player, UUID rcuId) {
        if (player == null) {
            return "player unknown";
        }
        Optional<ReachRules.Position> position = positionOf(server, player, rcuId);
        if (position.isEmpty()) {
            return "installation pose unknown";
        }
        if (ReachRules.transmitterRoutes(setupOf(server, player, rcuId), position.get(), nativeRange())) {
            return null;
        }
        return "out of range (native " + nativeRange() + ", " + ReachRules.extension(setupOf(server, player, rcuId))
                + ", " + (int) position.get().distance() + " blocks)";
    }

    /**
     * The frequency pairs the listening Redstone Links on the installation's structure are tuned to, for
     * discovery: its own sublevel and those joined to it, like a wing on a swivel bearing. Reads Create's in-memory networks, so it loads nothing and has no side effect.
     */
    public static List<Couple<Frequency>> receiverPairs(MinecraftServer server, UUID rcuId) {
        List<Couple<Frequency>> pairs = new ArrayList<>();
        Optional<RcuEntry> found = PermissionService.entry(server, rcuId);
        if (found.isEmpty() || found.get().sublevelId() == null) {
            return pairs;
        }
        ServerLevel level = RcuRegistry.levelOf(server, found.get());
        if (level == null) {
            return pairs;
        }
        Set<UUID> structure = ConnectedStructure.of(level, found.get().sublevelId());
        Set<IRedstoneLinkable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Set<IRedstoneLinkable> network : Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(level).values()) {
            for (IRedstoneLinkable link : network) {
                if (!link.isListening() || !seen.add(link)) {
                    continue;
                }
                SubLevel containing = Sable.HELPER.getContaining(level, link.getLocation());
                if (containing != null && structure.contains(containing.getUniqueId())) {
                    pairs.add(link.getNetworkKey());
                }
            }
        }
        return pairs;
    }

    private static boolean isPilotOf(Session session, UUID player, UUID rcuId) {
        return session.state() == SessionState.ACTIVE
                && session.intent().playerId().equals(player)
                && session.intent().rcuId().equals(rcuId);
    }
}
