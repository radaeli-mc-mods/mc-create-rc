package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.net.FpvPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

/**
 * The client side of the camera island (docs/ANALISE-FPV-MODPACK.md, A1 step P2).
 *
 * <p>The server adds a square of chunks around the camera to the player's own chunk tracking, so they arrive as
 * ordinary chunk packets. Vanilla's {@code ClientChunkCache} keeps chunks in a ring buffer around the view center
 * and ignores any chunk outside it, so while an island is active the buffer is made big enough to hold both the
 * body's square and the island's: the center is the midpoint of the two centers, and the radius is rounded up to a
 * multiple of {@link #STEP} and only grows while the island lasts (resizing copies the whole buffer). The values
 * the server asks for ({@code ClientboundSetChunkCacheCenterPacket}/{@code ...RadiusPacket}) are recorded by
 * {@code ClientChunkCacheMixin} and substituted while the island is active. Render thread only.
 */
@OnlyIn(Dist.CLIENT)
public final class ChunkIsland {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");

    /** The storage radius grows in steps of this many chunks, so that a camera in flight rarely resizes it. */
    private static final int STEP = 8;
    /** Chunks of slack around both squares. */
    private static final int MARGIN = 2;

    /** A square of chunks: center and half extent. */
    private record Square(int x, int z, int radius) {
        boolean contains(int chunkX, int chunkZ) {
            return Math.abs(chunkX - x) <= radius && Math.abs(chunkZ - z) <= radius;
        }
    }

    /** The cache all the state below belongs to (the player's own level's); a different one resets it. */
    @Nullable
    private static WeakReference<ClientChunkCache> owner;
    /** What the server last asked for. */
    private static int serverX;
    private static int serverZ;
    private static int serverDistance = -1;
    private static boolean serverCenterKnown;
    private static boolean active;
    private static int islandX;
    private static int islandZ;
    private static int islandRadius;
    /** The storage radius in use while the island is active (0 when none). */
    private static int effectiveRadius;
    /** Set while this class calls the cache, so that its own calls are not taken for the server's. */
    private static boolean internal;

    private ChunkIsland() {
    }

    /** Whether an island is active right now. */
    public static boolean isActive() {
        return active;
    }

    /** The island's view radius in chunks, or 0 without one. */
    public static int radius() {
        return active ? islandRadius : 0;
    }

    /** Applies the server's word on the island: synchronously, before the chunks that follow it. */
    public static void apply(FpvPayloads.Island island) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        ClientChunkCache cache = level.getChunkSource();
        adopt(cache);
        Square oldBody = body();
        Square oldIsland = islandSquare();
        if (!island.active()) {
            if (!active) {
                return;
            }
            LOGGER.info("Chunk island removed (was at chunk {}, {} radius {}); storage back to center {}, {} view distance {}",
                    islandX, islandZ, islandRadius, serverX, serverZ, serverDistance());
            active = false;
            effectiveRadius = 0;
            forgetStale(oldBody, oldIsland, body(), null);
            restore(cache);
            return;
        }
        boolean wasActive = active;
        active = true;
        islandX = island.centerX();
        islandZ = island.centerZ();
        islandRadius = island.radius();
        if (!wasActive && !serverCenterKnown) {
            // The server's own center has not been seen on this level: take the player's chunk.
            if (minecraft.player != null) {
                serverX = minecraft.player.chunkPosition().x;
                serverZ = minecraft.player.chunkPosition().z;
            }
        }
        Square newIsland = islandSquare();
        if (wasActive) {
            forgetStale(oldBody, oldIsland, body(), newIsland);
        }
        int before = effectiveRadius;
        layout(cache);
        if (!wasActive) {
            LOGGER.info("Chunk island applied: center {}, {} radius {}; body center {}, {} view distance {}; "
                            + "storage center {}, {} radius {}", islandX, islandZ, islandRadius, serverX, serverZ,
                    serverDistance(), storageX(), storageZ(), effectiveRadius);
        } else {
            LOGGER.debug("Chunk island moved to {}, {} radius {}; storage center {}, {} radius {}{}", islandX,
                    islandZ, islandRadius, storageX(), storageZ(), effectiveRadius,
                    effectiveRadius != before ? " (grown)" : "");
        }
    }

    /** The connection ended or the level was replaced. */
    public static void reset() {
        owner = null;
        serverCenterKnown = false;
        serverDistance = -1;
        active = false;
        effectiveRadius = 0;
    }

    /** Whether a cache belongs to a level the player does not stand in (the remote view's): left alone. */
    private static boolean foreign(ClientChunkCache cache) {
        Object level = cache.getLevel();
        return RemoteView.isRemoteLevel(level) || RemoteView.isPendingLevel(level);
    }

    /**
     * The server asks for a view center. Returns whether the call must not reach vanilla (the island is active and
     * the effective values were applied instead).
     */
    public static boolean onServerCenter(ClientChunkCache cache, int x, int z) {
        if (internal || foreign(cache)) {
            return false;
        }
        adopt(cache);
        Square oldBody = body();
        serverX = x;
        serverZ = z;
        serverCenterKnown = true;
        if (!active) {
            return false;
        }
        forgetStale(oldBody, islandSquare(), body(), islandSquare());
        layout(cache);
        return true;
    }

    /** The server asks for a view distance. Same contract as {@link #onServerCenter}. */
    public static boolean onServerRadius(ClientChunkCache cache, int distance) {
        if (internal || foreign(cache)) {
            return false;
        }
        adopt(cache);
        Square oldBody = body();
        serverDistance = distance;
        if (!active) {
            return false;
        }
        forgetStale(oldBody, islandSquare(), body(), islandSquare());
        layout(cache);
        return true;
    }

    /** Forgets everything when the cache is not the one the state was built for (new level, new connection). */
    private static void adopt(ClientChunkCache cache) {
        WeakReference<ClientChunkCache> current = owner;
        if (current == null || current.get() != cache) {
            if (active) {
                LOGGER.info("Chunk island dropped: the player's level was replaced");
            }
            reset();
            owner = new WeakReference<>(cache);
        }
    }

    private static int serverDistance() {
        if (serverDistance >= 0) {
            return serverDistance;
        }
        return Math.max(2, Minecraft.getInstance().options.getEffectiveRenderDistance());
    }

    private static Square body() {
        return new Square(serverX, serverZ, serverDistance() + 1);
    }

    @Nullable
    private static Square islandSquare() {
        return active ? new Square(islandX, islandZ, islandRadius + 1) : null;
    }

    private static int storageX() {
        return Math.floorDiv(serverX + islandX, 2);
    }

    private static int storageZ() {
        return Math.floorDiv(serverZ + islandZ, 2);
    }

    /** Makes the storage hold both squares: recenters, and grows (never shrinks) when they no longer fit. */
    private static void layout(ClientChunkCache cache) {
        int centerX = storageX();
        int centerZ = storageZ();
        int reach = Math.max(
                Math.max(Math.abs(serverX - centerX), Math.abs(serverZ - centerZ)) + serverDistance() + 1,
                Math.max(Math.abs(islandX - centerX), Math.abs(islandZ - centerZ)) + islandRadius + 1) + 1 + MARGIN;
        int radius = Math.max(effectiveRadius, (reach + STEP - 1) / STEP * STEP);
        internal = true;
        try {
            // The center first: the copy of a resize keeps what is in range of the new storage around it.
            cache.updateViewCenter(centerX, centerZ);
            if (radius != effectiveRadius) {
                // The storage radius is max(2, distance) + 3.
                cache.updateViewRadius(radius - 3);
                effectiveRadius = radius;
            }
        } finally {
            internal = false;
        }
    }

    /** Puts back what the server asked for. */
    private static void restore(ClientChunkCache cache) {
        internal = true;
        try {
            cache.updateViewCenter(serverX, serverZ);
            cache.updateViewRadius(serverDistance());
        } finally {
            internal = false;
        }
    }

    /**
     * Forgets, through vanilla's own packet handler, the chunks of the old squares that no new square covers: the
     * server forgets them too, but its packet could land outside the storage by then (vanilla ignores those and
     * would leave the chunk loaded for good), and resizing the storage drops chunks without unloading them.
     */
    private static void forgetStale(Square oldBody, @Nullable Square oldIsland, Square newBody,
                                    @Nullable Square newIsland) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        ClientLevel level = minecraft.level;
        if (connection == null || level == null || connection.getLevel() != level) {
            return;
        }
        if (!oldBody.equals(newBody)) {
            forgetOutside(connection, level, oldBody, newBody, newIsland);
        }
        if (oldIsland != null && !oldIsland.equals(newIsland)) {
            forgetOutside(connection, level, oldIsland, newBody, newIsland);
        }
    }

    private static void forgetOutside(ClientPacketListener connection, ClientLevel level, Square old, Square body,
                                      @Nullable Square island) {
        int forgotten = 0;
        for (int z = old.z - old.radius; z <= old.z + old.radius; z++) {
            for (int x = old.x - old.radius; x <= old.x + old.radius; x++) {
                if (body.contains(x, z) || island != null && island.contains(x, z)) {
                    continue;
                }
                if (level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null) {
                    connection.handleForgetLevelChunk(new ClientboundForgetLevelChunkPacket(new ChunkPos(x, z)));
                    forgotten++;
                }
            }
        }
        if (forgotten > 0) {
            LOGGER.debug("Chunk island forgot {} chunks that left every tracked square", forgotten);
        }
    }
}
