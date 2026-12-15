package com.radaeli.create_rc.fpv.island;

import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

import java.util.List;
import java.util.function.Consumer;

/**
 * What a player tracks while an FPV camera island is open: the vanilla circle around their body and the circle
 * around the camera (docs/ANALISE-FPV-MODPACK.md, A1). Every vanilla consumer of the tracking view, from the chunk
 * sender to {@code ChunkMap.getPlayers}, sees both areas as one, so block, light and block entity updates and any
 * mod's per-chunk packets reach the island by the normal path.
 *
 * <p>Vanilla's {@code ChunkTrackingView.difference} only works incrementally between two {@code Positioned} views;
 * for this one it would drop and send everything, so {@code ChunkMapMixin} diffs with {@link AreaDiff} instead.
 * Two equal unions are equal, so a union that did not change is recognised and costs nothing.
 */
public record UnionTrackingView(ChunkTrackingView.Positioned body, ChunkTrackingView.Positioned island)
        implements ChunkTrackingView {
    @Override
    public boolean contains(int x, int z, boolean includeOuter) {
        return body.contains(x, z, includeOuter) || island.contains(x, z, includeOuter);
    }

    /** Every chunk of either area once; the island's overlap with the body is skipped. */
    @Override
    public void forEach(Consumer<ChunkPos> consumer) {
        body.forEach(consumer);
        island.forEach(pos -> {
            if (!body.contains(pos.x, pos.z, true)) {
                consumer.accept(pos);
            }
        });
    }

    /** The circles of a tracking view, or {@code null} for a kind this mod does not know (then vanilla decides). */
    public static List<AreaDiff.Circle> circlesOf(ChunkTrackingView view) {
        if (view == ChunkTrackingView.EMPTY) {
            return List.of();
        }
        if (view instanceof ChunkTrackingView.Positioned positioned) {
            return List.of(circle(positioned));
        }
        if (view instanceof UnionTrackingView union) {
            return List.of(circle(union.body), circle(union.island));
        }
        return null;
    }

    private static AreaDiff.Circle circle(ChunkTrackingView.Positioned positioned) {
        return new AreaDiff.Circle(positioned.center().x, positioned.center().z, positioned.viewDistance());
    }
}
