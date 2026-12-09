package com.radaeli.create_rc.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.radaeli.create_rc.client.fpv.RemoteView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps the remote view within the streamed radius under Sodium, which reads the render distance in its own
 * renderer. Applied only when Sodium is installed. Nothing is required: if a Sodium update moves these reads,
 * the view uses the player's render distance instead of failing to start.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumWorldRendererMixin {
    @ModifyExpressionValue(method = {"initRenderer", "setupTerrain"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I"))
    private int createRc$remoteRenderDistance(int original) {
        return RemoteView.isRemoteContext() ? RemoteView.clampRenderDistance(original) : original;
    }
}
