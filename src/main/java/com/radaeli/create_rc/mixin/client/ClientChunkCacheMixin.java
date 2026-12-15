package com.radaeli.create_rc.mixin.client;

import com.radaeli.create_rc.client.fpv.ChunkIsland;
import net.minecraft.client.multiplayer.ClientChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets {@link ChunkIsland} see the view center and distance the server asks for, and, while the camera island is
 * active, replace them with the values that make the storage hold the body's chunks and the island's.
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
    @Inject(method = "updateViewCenter", at = @At("HEAD"), cancellable = true)
    private void createRc$center(int x, int z, CallbackInfo ci) {
        if (ChunkIsland.onServerCenter((ClientChunkCache) (Object) this, x, z)) {
            ci.cancel();
        }
    }

    @Inject(method = "updateViewRadius", at = @At("HEAD"), cancellable = true)
    private void createRc$radius(int distance, CallbackInfo ci) {
        if (ChunkIsland.onServerRadius((ClientChunkCache) (Object) this, distance)) {
            ci.cancel();
        }
    }
}
