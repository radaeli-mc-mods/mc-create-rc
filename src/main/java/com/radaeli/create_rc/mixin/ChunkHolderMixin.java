package com.radaeli.create_rc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.fpv.stream.WatchedPlayers;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Block, light and block entity updates of a chunk are built and sent in {@code ChunkHolder.broadcastChanges}
 * only when someone tracks the chunk. A chunk that only a remote viewer receives must still have its changes
 * built, so the player list is marked as watched (never empty) and carries where it belongs; {@code broadcast}
 * then sends to the real players as before and gives the remote viewers a wrapped copy.
 */
@Mixin(ChunkHolder.class)
abstract class ChunkHolderMixin {
    @WrapOperation(method = "broadcastChanges", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder$PlayerProvider;getPlayers(Lnet/minecraft/world/level/ChunkPos;Z)Ljava/util/List;"))
    private List<ServerPlayer> createRc$markWatched(ChunkHolder.PlayerProvider provider, ChunkPos pos, boolean boundaryOnly,
                                                    Operation<List<ServerPlayer>> original,
                                                    @Local(argsOnly = true) LevelChunk chunk) {
        List<ServerPlayer> players = original.call(provider, pos, boundaryOnly);
        long packed = pos.toLong();
        return RemoteViewTracker.INSTANCE.isWatched(chunk.getLevel(), packed)
                ? new WatchedPlayers(players, chunk.getLevel(), packed)
                : players;
    }

    @Inject(method = "broadcast", at = @At("HEAD"))
    private void createRc$forwardToRemoteViewers(List<ServerPlayer> players, Packet<?> packet, CallbackInfo ci) {
        if (players instanceof WatchedPlayers watched) {
            RemoteViewTracker.INSTANCE.forwardChunk(watched.level(), watched.chunk(), packet);
        }
    }
}
