package com.radaeli.create_rc.fpv.island;

import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.mixin.ChunkMapAccessor;
import com.radaeli.create_rc.mixin.TrackedEntityAccessor;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The camera islands of the players who observe an FPV camera with their own level (docs/ANALISE-FPV-MODPACK.md,
 * A1): one per player, a circle of chunks around the camera that is added to what vanilla tracks for the player
 * ({@link UnionTrackingView}), so the chunks, light, block updates, entities, sounds and sublevels around the camera
 * reach the player's client by the normal path, at any distance.
 *
 * <p>The mixins ask this class where the camera is ({@link #nearerViewpoint}, {@link #forwardNearby},
 * {@link #sendsParticles}, {@link #tracksSublevel}); {@code ChunkMapMixin} asks for the island to build the view.
 * Whenever the island appears, moves to another chunk or goes away, the client is told first ({@code Island} payload,
 * same connection, so before any chunk of it), then the player's view is applied again and the entities around are
 * re-evaluated, since vanilla only does that when an entity or the player changes section.
 *
 * <p>Tracking does not load chunks. As in the remote stream, a camera on a sublevel holds a region ticket of the
 * island's radius around itself while remote loading is enabled; a static camera never loads anything (PRD 8.7).
 *
 * <p>Server thread only.
 */
public final class FpvIslands {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");

    private static final TicketType<UUID> ISLAND_TICKET =
            TicketType.create(CreateRcMod.MOD_ID + "_fpv_island", UUID::compareTo);

    /** Ticket radius beyond the island's view distance: see {@code updateTicket}. */
    static final int TICKET_MARGIN = 2;

    /** Chunks a camera moves before another INFO line about its island. */
    static final int LOG_CHUNKS = 4;
    /** Ticks between INFO lines about a moving island, at most. */
    static final int LOG_TICKS = 20;

    /**
     * One island.
     *
     * @param camera where the lens is in the world now; moves every tick without changing the area
     */
    public record Island(ServerPlayer player, ResourceKey<Level> dimension, ChunkTrackingView.Positioned area,
                         Vec3 camera) {
    }

    private record Held(ResourceKey<Level> dimension, ChunkPos center, int radius) {
    }

    private record Logged(ChunkPos center, long tick) {
    }

    private static final Map<UUID, Island> ISLANDS = new HashMap<>();
    private static final Map<UUID, Held> HELD = new HashMap<>();
    private static final Map<UUID, Logged> LOGGED = new HashMap<>();

    private FpvIslands() {
    }

    /* State. */

    public static boolean isEmpty() {
        return ISLANDS.isEmpty();
    }

    public static int count() {
        return ISLANDS.size();
    }

    /** The island of a player, in whichever dimension. */
    @Nullable
    public static Island of(UUID player) {
        return ISLANDS.get(player);
    }

    /** The island of a player in {@code level}, the one their view must hold. */
    @Nullable
    public static Island in(Player player, Level level) {
        if (ISLANDS.isEmpty()) {
            return null;
        }
        Island island = ISLANDS.get(player.getUUID());
        return island != null && island.dimension.equals(level.dimension()) ? island : null;
    }

    /** Region tickets held by islands, for diagnostics and tests. */
    public static int ticketCount() {
        return HELD.size();
    }

    /* Changes. */

    /**
     * Opens the island of {@code player} around {@code camera}, or keeps it there: moves it when the camera is in
     * another chunk or the radius changed, and always follows the lens position.
     *
     * @param ticketed whether the island may load chunks around the camera (cameras on a sublevel only)
     * @return whether the area changed (the client was told and the view applied again)
     */
    public static boolean update(ServerPlayer player, ServerLevel level, Vec3 camera, int radius, boolean ticketed,
                                 long tick) {
        UUID id = player.getUUID();
        if (!level.dimension().equals(player.level().dimension())) {
            remove(id, "the camera is in another dimension");
            return false;
        }
        ChunkPos center = new ChunkPos(BlockPos.containing(camera));
        ChunkTrackingView.Positioned area = new ChunkTrackingView.Positioned(center, radius);
        Island old = ISLANDS.get(id);
        boolean changed = old == null || old.player != player || !old.area.equals(area)
                || !old.dimension.equals(level.dimension());
        ISLANDS.put(id, new Island(player, level.dimension(), area, camera));
        updateTicket(player.getServer(), level, id, center, radius, ticketed);
        if (!changed) {
            return false;
        }
        // The client first, so its chunk storage already covers the island when its chunks come.
        send(player, new FpvPayloads.Island(true, center.x, center.z, radius));
        reapply(player, level);
        log(id, player, center, radius, old == null, tick, ticketed);
        return true;
    }

    /** Takes the island away: the view goes back to the body alone and the client is told. */
    public static void remove(UUID player, String why) {
        Island island = ISLANDS.remove(player);
        MinecraftServer server = island == null ? null : island.player.getServer();
        releaseTicket(server, player);
        LOGGED.remove(player);
        if (island == null) {
            return;
        }
        LOGGER.info("FPV island of {} closed: {}", island.player.getGameProfile().getName(), why);
        ServerPlayer holder = island.player;
        if (server != null && holder.level() instanceof ServerLevel level && level.dimension().equals(island.dimension)) {
            reapply(holder, level);
        }
        send(holder, FpvPayloads.Island.NONE);
    }

    /** Removes the islands of everyone {@code keep} does not accept; for the safety net of a missed transition. */
    public static void retainOnly(Predicate<UUID> keep) {
        if (ISLANDS.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<>(ISLANDS.keySet())) {
            if (!keep.test(id)) {
                remove(id, "no session holds it any more");
            }
        }
    }

    /** The server is going away: islands and tickets are dropped without telling anyone. */
    public static void clear(@Nullable MinecraftServer server) {
        for (UUID id : new ArrayList<>(HELD.keySet())) {
            releaseTicket(server, id);
        }
        ISLANDS.clear();
        HELD.clear();
        LOGGED.clear();
    }

    /* Applying. */

    /** Applies the player's view again, with or without the island, and re-evaluates the entities around. */
    private static void reapply(ServerPlayer player, ServerLevel level) {
        if (player.connection == null || player.level() != level) {
            return;
        }
        ChunkMap map = level.getChunkSource().chunkMap;
        ChunkMapAccessor accessor = (ChunkMapAccessor) map;
        accessor.createRc$applyChunkTrackingView(player,
                ChunkTrackingView.of(player.chunkPosition(), accessor.createRc$playerViewDistance(player)));
        for (Object tracker : List.copyOf(accessor.createRc$entityMap().values())) {
            ((TrackedEntityAccessor) tracker).createRc$updatePlayer(player);
        }
    }

    private static void send(ServerPlayer player, FpvPayloads.Island payload) {
        if (player.connection != null) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    private static void log(UUID id, ServerPlayer player, ChunkPos center, int radius, boolean created, long tick,
                            boolean ticketed) {
        Logged last = LOGGED.get(id);
        if (created) {
            LOGGER.info("FPV island of {} opened: center {},{} radius {}{}", player.getGameProfile().getName(),
                    center.x, center.z, radius, ticketed ? " (loads chunks)" : "");
        } else if (last == null || tick - last.tick >= LOG_TICKS
                || Math.abs(center.x - last.center.x) + Math.abs(center.z - last.center.z) >= LOG_CHUNKS) {
            LOGGER.info("FPV island of {} moved: center {},{} radius {}", player.getGameProfile().getName(),
                    center.x, center.z, radius);
        } else {
            return;
        }
        LOGGED.put(id, new Logged(center, tick));
    }

    /* Loading. */

    private static void updateTicket(@Nullable MinecraftServer server, ServerLevel level, UUID id, ChunkPos center,
                                     int radius, boolean ticketed) {
        if (!(ticketed && LoadingConfig.remoteLoading())) {
            releaseTicket(server, id);
            return;
        }
        Held held = HELD.get(id);
        // Vanilla sends a player only ticking chunks (ChunkHolder.getChunkToSend), and a region ticket of radius r
        // ticks up to r - 1: two more keep the whole tracked island ticking, the outer ring included.
        Held wanted = new Held(level.dimension(), center, radius + TICKET_MARGIN);
        if (wanted.equals(held)) {
            return;
        }
        // Added before the old one is removed, so the overlap never unloads.
        level.getChunkSource().addRegionTicket(ISLAND_TICKET, center, wanted.radius, id);
        releaseTicket(server, id);
        HELD.put(id, wanted);
    }

    private static void releaseTicket(@Nullable MinecraftServer server, UUID id) {
        Held held = HELD.remove(id);
        if (held == null || server == null) {
            return;
        }
        ServerLevel level = server.getLevel(held.dimension);
        if (level != null) {
            level.getChunkSource().removeRegionTicket(ISLAND_TICKET, held.center, held.radius, id);
        }
    }

    /* Hooks of the server mixins. */

    /**
     * The position the distance of {@code TrackedEntity.updatePlayer} is measured from: the player's body, or the
     * camera of their island when it is nearer to the entity.
     */
    public static Vec3 nearerViewpoint(ServerPlayer player, Entity entity, Vec3 body) {
        Island island = in(player, entity.level());
        if (island == null || !player.level().dimension().equals(island.dimension)) {
            return body;
        }
        Vec3 at = entity.position();
        double bodyDistance = horizontalSqr(body, at);
        double cameraDistance = horizontalSqr(island.camera, at);
        return cameraDistance < bodyDistance ? island.camera : body;
    }

    private static double horizontalSqr(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    /**
     * Sounds and level events broadcast around a point also go to players whose island camera is in range and whose
     * body is not (those got it from vanilla).
     */
    public static void forwardNearby(PlayerList players, @Nullable Player except, double x, double y, double z,
                                     double range, ResourceKey<Level> dimension, Packet<?> packet) {
        if (ISLANDS.isEmpty()) {
            return;
        }
        for (Island island : List.copyOf(ISLANDS.values())) {
            ServerPlayer player = island.player;
            if (player == except || !island.dimension.equals(dimension) || !player.level().dimension().equals(dimension)
                    || player.connection == null) {
                continue;
            }
            double bx = x - player.getX();
            double by = y - player.getY();
            double bz = z - player.getZ();
            boolean bodyHears = bx * bx + by * by + bz * bz < range * range;
            if (!bodyHears && island.camera.distanceToSqr(x, y, z) < range * range) {
                player.connection.send(packet);
            }
        }
    }

    /**
     * Whether a particle packet must go to {@code player} because of their island, when vanilla's own distance to
     * their body would not send it.
     */
    public static boolean sendsParticles(ServerPlayer player, ServerLevel level, boolean overrideLimiter, double x,
                                         double y, double z) {
        Island island = in(player, level);
        if (island == null || player.level() != level) {
            return false;
        }
        Vec3 at = new Vec3(x, y, z);
        double limit = overrideLimiter ? 512.0 : 32.0;
        return BlockPos.containing(island.camera).closerToCenterThan(at, limit)
                && !player.blockPosition().closerToCenterThan(at, limit);
    }

    /**
     * Whether Sable must track a sublevel at {@code position} to {@code player} because of their island: it is
     * within the island, or the player's usual tracking range, of the camera, plus a margin for the size of the
     * structure around its reference point (the camera's own vehicle is the usual case).
     */
    public static boolean tracksSublevel(Level level, Player player, double x, double y, double z, double range) {
        Island island = in(player, level);
        if (island == null) {
            return false;
        }
        double reach = Math.max(range, island.area.viewDistance() * 16.0) + 64.0;
        return island.camera.distanceToSqr(x, y, z) < reach * reach;
    }
}
