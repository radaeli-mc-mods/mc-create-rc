package com.radaeli.create_rc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.radaeli.create_rc.fpv.island.FpvIslands;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every per-tick update of a tracked entity passes through {@code broadcast}. Remote viewers paired with the
 * entity get a copy; the players who track it normally are served exactly as before. A player with an FPV camera
 * island is also within reach of an entity near that camera: the distance of {@code updatePlayer} is measured from
 * the nearer of their body and the camera.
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

    @WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 createRc$nearerViewpoint(ServerPlayer player, Operation<Vec3> original) {
        return FpvIslands.nearerViewpoint(player, entity, original.call(player));
    }
}
