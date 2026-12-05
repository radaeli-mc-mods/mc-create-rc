package com.radaeli.create_rc.mixin;

import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sounds and level events are broadcast around a point; remote viewers whose camera is in range hear them too. */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "broadcast", at = @At("TAIL"))
    private void createRc$forwardToRemoteViewers(@Nullable Player except, double x, double y, double z, double range,
                                                 ResourceKey<Level> dimension, Packet<?> packet, CallbackInfo ci) {
        RemoteViewTracker.INSTANCE.forwardNearby(except instanceof ServerPlayer player ? player : null,
                x, y, z, range, dimension, packet);
    }
}
