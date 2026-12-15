package com.radaeli.create_rc.fpv.island;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;

/**
 * The difference between two tracked areas made of several circles of chunks, as vanilla's
 * {@code ChunkTrackingView.difference} cannot do it for anything but two single circles: it would drop and send
 * again every chunk of a union. Pure: no Minecraft classes. Chunks are packed as {@code ChunkPos.asLong} does.
 *
 * <p>Only chunks near a component of either area are looked at, and a chunk is reported only when it is in one area
 * and not in the other, so the chunks both areas hold are never touched.
 */
public final class AreaDiff {
    private AreaDiff() {
    }

    /** One circle of chunks, as {@code ChunkTrackingView.Positioned}: a center chunk and a view distance. */
    public record Circle(int centerX, int centerZ, int radius) {
        int minX() {
            return centerX - radius - 1;
        }

        int maxX() {
            return centerX + radius + 1;
        }

        int minZ() {
            return centerZ - radius - 1;
        }

        int maxZ() {
            return centerZ + radius + 1;
        }

        /** Vanilla's {@code ChunkTrackingView.isWithinDistance} with the outer ring included. */
        public boolean contains(int x, int z) {
            int dx = Math.max(0, Math.abs(x - centerX) - 1);
            int dz = Math.max(0, Math.abs(z - centerZ) - 1);
            long far = Math.max(0, Math.max(dx, dz) - 1);
            long near = Math.min(dx, dz);
            return near * near + far * far < (long) radius * radius;
        }

        boolean squareContains(int x, int z) {
            return x >= minX() && x <= maxX() && z >= minZ() && z <= maxZ();
        }
    }

    public static boolean contains(List<Circle> area, int x, int z) {
        for (Circle circle : area) {
            if (circle.contains(x, z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reports the chunks that entered ({@code added}) and left ({@code removed}) between {@code old} and
     * {@code next}, each once.
     */
    public static void diff(List<Circle> old, List<Circle> next, LongConsumer added, LongConsumer removed) {
        if (old.equals(next)) {
            return;
        }
        List<Circle> all = new ArrayList<>(old.size() + next.size());
        all.addAll(old);
        all.addAll(next);
        for (int i = 0; i < all.size(); i++) {
            Circle circle = all.get(i);
            for (int x = circle.minX(); x <= circle.maxX(); x++) {
                for (int z = circle.minZ(); z <= circle.maxZ(); z++) {
                    if (seenBefore(all, i, x, z)) {
                        continue;
                    }
                    boolean was = contains(old, x, z);
                    boolean is = contains(next, x, z);
                    if (was != is) {
                        (is ? added : removed).accept(pack(x, z));
                    }
                }
            }
        }
    }

    /** Whether an earlier component's square already visited this chunk. */
    private static boolean seenBefore(List<Circle> all, int index, int x, int z) {
        for (int j = 0; j < index; j++) {
            if (all.get(j).squareContains(x, z)) {
                return true;
            }
        }
        return false;
    }

    public static long pack(int x, int z) {
        return (x & 0xFFFFFFFFL) | ((z & 0xFFFFFFFFL) << 32);
    }

    public static int unpackX(long packed) {
        return (int) packed;
    }

    public static int unpackZ(long packed) {
        return (int) (packed >> 32);
    }
}
