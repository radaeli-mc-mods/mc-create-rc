package com.radaeli.create_rc.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The entity trackers of a level, to pair entities with remote viewers (phase 5), and the player view hooks of the FPV island. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    @Accessor("entityMap")
    Int2ObjectMap<?> createRc$entityMap();

    /** Applies a tracking view to a player the way vanilla does when they move (sends, drops, and stores it). */
    @Invoker("applyChunkTrackingView")
    void createRc$applyChunkTrackingView(ServerPlayer player, ChunkTrackingView view);

    /** The view distance vanilla tracks around this player's body. */
    @Invoker("getPlayerViewDistance")
    int createRc$playerViewDistance(ServerPlayer player);
}
