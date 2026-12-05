package com.radaeli.create_rc.fpv.stream;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The order in which chunks around a camera are sent: closest first, so that the view fills in from the lens
 * outwards. Pure math, free of game types; the offsets are cached per radius.
 */
public final class RemoteViewOrder {
    private static final Map<Integer, int[][]> OFFSETS = new ConcurrentHashMap<>();

    private RemoteViewOrder() {
    }

    /**
     * Every (dx, dz) with {@code max(|dx|, |dz|) <= radius}, ordered by Euclidean distance from the centre, then
     * by dx and dz so the order is stable.
     */
    public static int[][] offsets(int radius) {
        return OFFSETS.computeIfAbsent(Math.max(0, radius), RemoteViewOrder::compute);
    }

    private static int[][] compute(int radius) {
        List<int[]> all = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                all.add(new int[]{dx, dz});
            }
        }
        all.sort(Comparator.<int[]>comparingInt(o -> o[0] * o[0] + o[1] * o[1])
                .thenComparingInt(o -> o[0])
                .thenComparingInt(o -> o[1]));
        return all.toArray(int[][]::new);
    }

    /** Chunk positions around a centre, closest first. */
    public static Iterable<net.minecraft.world.level.ChunkPos> closestFirst(net.minecraft.world.level.ChunkPos center,
                                                                             int radius) {
        int[][] offsets = offsets(radius);
        List<net.minecraft.world.level.ChunkPos> positions = new ArrayList<>(offsets.length);
        for (int[] offset : offsets) {
            positions.add(new net.minecraft.world.level.ChunkPos(center.x + offset[0], center.z + offset[1]));
        }
        return positions;
    }
}
