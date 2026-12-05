package com.radaeli.create_rc.mixin;

import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every per-tick update of a tracked entity passes through {@code broadcast}. Remote viewers paired with the
 * entity get a copy; the players who track it normally are served exactly as before.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityMixin {
    @Shadow
    @Final
    Entity entity;

    @Inject(method = "broadcast", at = @At("HEAD"))
    private void createRc$forwardToRemoteViewers(Packet<?> packet, CallbackInfo ci) {
        RemoteViewTracker.INSTANCE.forwardEntity(entity, packet);
    }
}
