package com.radaeli.create_rc.poc.mixin;

import com.radaeli.create_rc.poc.control.RemoteSignalRouter;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.UUID;

/**
 * Optional integration. The target is named by string and the mixin is skipped by
 * {@code PocMixinPlugin} when Create: Tweaked Controllers is absent.
 */
@Mixin(targets = "com.getitemfromblock.create_tweaked_controllers.controller.TweakedLinkedControllerServerHandler",
        remap = false)
abstract class TweakedControllerServerHandlerMixin {
    @Inject(method = "ReceivePressed", at = @At("HEAD"))
    private static void createRcPoc$remoteButtons(LevelAccessor world, BlockPos pos, UUID player,
                                                  ArrayList<Couple<Frequency>> frequencies,
                                                  ArrayList<Boolean> values, CallbackInfo callback) {
        if (world instanceof ServerLevel level) {
            RemoteSignalRouter.INSTANCE.accept(level.getServer(), player, RemoteSignalRouter.Channel.BUTTON,
                    frequencies, values.stream().map(pressed -> pressed ? 15 : 0).toList());
        }
    }

    @Inject(method = "ReceiveAxis", at = @At("HEAD"))
    private static void createRcPoc$remoteAxes(LevelAccessor world, BlockPos pos, UUID player,
                                               ArrayList<Couple<Frequency>> frequencies,
                                               ArrayList<Byte> values, CallbackInfo callback) {
        if (world instanceof ServerLevel level) {
            RemoteSignalRouter.INSTANCE.accept(level.getServer(), player, RemoteSignalRouter.Channel.AXIS,
                    frequencies, values.stream().map(Byte::intValue).toList());
        }
    }
}
