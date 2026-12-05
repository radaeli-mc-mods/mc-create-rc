package com.radaeli.create_rc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.radaeli.create_rc.control.LinkRevival;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The only place where Create hands a network value to a receiver. Every delivery passes through the router,
 * which returns the native value unchanged unless a pilot routes into that receiver's sublevel.
 */
@Mixin(value = RedstoneLinkNetworkHandler.class, remap = false)
abstract class RedstoneLinkNetworkHandlerMixin {
    @WrapOperation(method = "updateNetworkOf", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/redstone/link/LinkBehaviour;setReceivedStrength(I)V"))
    private void createRc$deliverToActor(LinkBehaviour receiver, int power, Operation<Void> original,
                                         @Local(argsOnly = true) LevelAccessor world) {
        original.call(receiver, RemoteSignalRouter.INSTANCE.combine(world, receiver, power));
    }

    @WrapOperation(method = "updateNetworkOf", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/redstone/link/IRedstoneLinkable;setReceivedStrength(I)V"))
    private void createRc$deliverToPeer(IRedstoneLinkable receiver, int power, Operation<Void> original,
                                        @Local(argsOnly = true) LevelAccessor world) {
        original.call(receiver, RemoteSignalRouter.INSTANCE.combine(world, receiver, power));
    }

    /** A link Create finds dead is about to be dropped for good; it gets a few ticks to prove it is alive. */
    @WrapOperation(method = "updateNetworkOf", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/redstone/link/IRedstoneLinkable;isAlive()Z"))
    private boolean createRc$rememberDropped(IRedstoneLinkable link, Operation<Boolean> original,
                                             @Local(argsOnly = true) LevelAccessor world) {
        boolean alive = original.call(link);
        if (!alive) {
            LinkRevival.droppedAsDead(world, link);
        }
        return alive;
    }
}
