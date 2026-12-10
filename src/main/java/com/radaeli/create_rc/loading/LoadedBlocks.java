package com.radaeli.create_rc.loading;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/**
 * Reads blocks of chunks that are already loaded without asking for them. {@code Level.getBlockState} and
 * {@code Level.getBlockEntity} put a one-tick ticket on the chunk they read, so code that reads the same block
 * every tick, as an open session does, would keep that chunk loaded for good once whatever else held it let go.
 * Server thread only.
 */
public final class LoadedBlocks {
    private LoadedBlocks() {
    }

    public static boolean isLoaded(ServerLevel level, BlockPos pos) {
        return chunk(level, pos) != null;
    }

    /** The block state at {@code pos}, or {@code null} if its chunk is not loaded. */
    @Nullable
    public static BlockState state(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = chunk(level, pos);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    /** The block entity at {@code pos}, or {@code null} if there is none or its chunk is not loaded. */
    @Nullable
    public static BlockEntity entity(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = chunk(level, pos);
        return chunk == null ? null : chunk.getBlockEntity(pos);
    }

    @Nullable
    private static LevelChunk chunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
    }
}
