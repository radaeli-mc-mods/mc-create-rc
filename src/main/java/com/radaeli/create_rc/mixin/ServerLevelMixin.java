package com.radaeli.create_rc.mixin;

import com.radaeli.create_rc.fpv.island.FpvIslands;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Server particles go to players near their point; a player whose FPV camera island is near it gets them too. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At("HEAD"), cancellable = true)
    private void createRc$particlesToIslands(ServerPlayer player, boolean overrideLimiter, double x, double y, double z,
                                             Packet<?> packet, CallbackInfoReturnable<Boolean> cir) {
        if (!FpvIslands.isEmpty() && FpvIslands.sendsParticles(player, (ServerLevel) (Object) this, overrideLimiter,
                x, y, z)) {
            player.connection.send(packet);
            cir.setReturnValue(true);
        }
    }
}
