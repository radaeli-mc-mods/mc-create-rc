package com.radaeli.create_rc.poc.mixin;

import com.radaeli.create_rc.poc.control.RemoteSignalRouter;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerServerHandler;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Single choke point for held-item and lectern input of the original Linked Controller,
 * reached after Create has validated the sender. Observes only; native handling continues.
 */
@Mixin(value = LinkedControllerServerHandler.class, remap = false)
abstract class LinkedControllerServerHandlerMixin {
    @Inject(method = "receivePressed", at = @At("HEAD"))
    private static void createRcPoc$remoteButtons(LevelAccessor world, BlockPos pos, UUID player,
                                                  List<Couple<Frequency>> frequencies, boolean pressed,
                                                  CallbackInfo callback) {
        if (world instanceof ServerLevel level) {
            RemoteSignalRouter.INSTANCE.accept(level.getServer(), player, RemoteSignalRouter.Channel.BUTTON,
                    frequencies, Collections.nCopies(frequencies.size(), pressed ? 15 : 0));
        }
    }
}
