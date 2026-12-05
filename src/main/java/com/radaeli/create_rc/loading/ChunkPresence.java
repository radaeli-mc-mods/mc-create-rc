package com.radaeli.create_rc.loading;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Whether a chunk has been fully generated before, for the "no terrain generation" setting (PRD 8.6). A chunk
 * that is loaded and full exists; otherwise its saved data is read asynchronously and the answer cached. Until
 * the answer arrives the chunk is treated as missing, so the setting errs on the side of not generating.
 *
 * <p>Server thread only. Results of reads that complete on the IO thread are published back through
 * {@link ServerLevel#getServer()}'s executor.
 */
final class ChunkPresence {
    private enum Known { PRESENT, MISSING, PENDING }

    private final Map<ResourceKey<Level>, Map<Long, Known>> known = new HashMap<>();

    boolean exists(ServerLevel level, ChunkPos pos) {
        if (level.hasChunk(pos.x, pos.z)) {
            return true;
        }
        Map<Long, Known> forLevel = known.computeIfAbsent(level.dimension(), key -> new HashMap<>());
        Known state = forLevel.get(pos.toLong());
        if (state == null) {
            forLevel.put(pos.toLong(), Known.PENDING);
            level.getChunkSource().chunkMap.read(pos).whenComplete((tag, error) ->
                    level.getServer().execute(() -> forLevel.put(pos.toLong(),
                            error == null && isFull(tag) ? Known.PRESENT : Known.MISSING)));
            return false;
        }
        return state == Known.PRESENT;
    }

    void clear() {
        known.clear();
    }

    private static boolean isFull(Optional<CompoundTag> tag) {
        return tag.map(data -> "minecraft:full".equals(data.getString("Status")) || "full".equals(data.getString("Status")))
                .orElse(false);
    }
}
