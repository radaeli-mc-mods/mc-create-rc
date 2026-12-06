package com.radaeli.create_rc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.radaeli.create_rc.control.ReleaseRepair;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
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

import java.util.List;
import java.util.UUID;

/**
 * Observes every press of a Linked Controller, after Create has validated the sender. Only observes: Create's
 * own handling continues unchanged.
 *
 * <p>Held controllers and lecterns both reach this call. Routing is still limited to pilot sessions, which exist
 * only while a controller is held in active mode: the client reports STOP before any lectern press can arrive,
 * so a lectern does not reach an installation through a pilot.
 *
 * <p>This hook replaces an earlier one on {@code LinkedControllerInputPacket.handleItem}. Mixing into that packet
 * class made Create's registration fail at startup ("Found unused register callbacks"), while this class does not.
 */
@Mixin(value = LinkedControllerServerHandler.class, remap = false)
abstract class LinkedControllerServerHandlerMixin {
    @Inject(method = "receivePressed", at = @At("HEAD"))
    private static void createRc$routeRemoteInput(LevelAccessor world, BlockPos pos, UUID player,
                                                  List<Couple<Frequency>> frequencies, boolean pressed,
                                                  CallbackInfo callback) {
        if (world instanceof ServerLevel level) {
            RemoteSignalRouter.INSTANCE.accept(level.getServer(), player, frequencies, pressed);
        }
    }

    /**
     * A controller's input expired or was released: Create removes it and updates only the receivers within range
     * of where it was pressed. Receivers that it powered and that have left that range since (a sublevel flying
     * away) are recomputed too, so they do not keep the last input.
     */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/redstone/link/RedstoneLinkNetworkHandler;removeFromNetwork(Lnet/minecraft/world/level/LevelAccessor;Lcom/simibubi/create/content/redstone/link/IRedstoneLinkable;)V"))
    private static void createRc$repairOutOfRange(RedstoneLinkNetworkHandler handler, LevelAccessor world,
                                                  IRedstoneLinkable entry, Operation<Void> original) {
        original.call(handler, world, entry);
        ReleaseRepair.entryRemoved(world, entry);
    }
}
