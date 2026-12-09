package com.radaeli.create_rc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.radaeli.create_rc.control.ReleaseRepair;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.UUID;

/**
 * The Tweaked Controller's counterpart of {@link LinkedControllerServerHandlerMixin}: it observes every button and
 * axis packet after the mod has validated the sender, and Tweaked's own handling continues unchanged. Buttons
 * arrive as on/off, axes as their 0..15 value, so analog intensities reach the installation as they are.
 *
 * <p>Applied by {@code CreateRcMixinPlugin} only when Create: Tweaked Controllers is installed. The target is named
 * by string and only Create types appear here, so this class holds no reference to the optional mod.
 */
@Pseudo
@Mixin(targets = "com.getitemfromblock.create_tweaked_controllers.controller.TweakedLinkedControllerServerHandler",
        remap = false)
abstract class TweakedControllerServerHandlerMixin {
    @Inject(method = "ReceivePressed", at = @At("HEAD"))
    private static void createRc$routeRemoteButtons(LevelAccessor world, BlockPos pos, UUID player,
                                                    ArrayList<Couple<Frequency>> frequencies,
                                                    ArrayList<Boolean> values, CallbackInfo callback) {
        if (world instanceof ServerLevel level) {
            RemoteSignalRouter.INSTANCE.accept(level.getServer(), player, RemoteSignalRouter.Channel.BUTTON,
                    frequencies, values.stream().map(pressed -> Boolean.TRUE.equals(pressed) ? 15 : 0).toList());
        }
    }

    @Inject(method = "ReceiveAxis", at = @At("HEAD"))
    private static void createRc$routeRemoteAxes(LevelAccessor world, BlockPos pos, UUID player,
                                                 ArrayList<Couple<Frequency>> frequencies,
                                                 ArrayList<Byte> values, CallbackInfo callback) {
        if (world instanceof ServerLevel level) {
            RemoteSignalRouter.INSTANCE.accept(level.getServer(), player, RemoteSignalRouter.Channel.AXIS,
                    frequencies, values.stream().map(value -> value == null ? 0 : (int) value).toList());
        }
    }

    /** Same repair as for the Linked Controller: receivers that left the range still hear the release. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/redstone/link/RedstoneLinkNetworkHandler;removeFromNetwork(Lnet/minecraft/world/level/LevelAccessor;Lcom/simibubi/create/content/redstone/link/IRedstoneLinkable;)V"))
    private static void createRc$repairOutOfRange(RedstoneLinkNetworkHandler handler, LevelAccessor world,
                                                  IRedstoneLinkable entry, Operation<Void> original) {
        original.call(handler, world, entry);
        ReleaseRepair.entryRemoved(world, entry);
    }
}
