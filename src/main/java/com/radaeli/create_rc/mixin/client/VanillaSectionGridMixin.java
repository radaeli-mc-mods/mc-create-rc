package com.radaeli.create_rc.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.radaeli.create_rc.client.fpv.RemoteView;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla centres the grid of render sections ({@code ViewArea}) on the player's body instead of the camera.
 * While a remote frame is rendered the body may be far from the camera, so the grid follows the camera;
 * otherwise nothing past the player's own render distance could ever be built or drawn, and the remote world
 * would look like the void. The per-frame render distance check must read the same value the grid was built
 * with ({@link LevelRendererMixin}), or the renderer would rebuild itself every frame.
 *
 * <p>Not applied with Sodium, which replaces {@code setupRender} and has no section grid.
 */
@Mixin(LevelRenderer.class)
abstract class VanillaSectionGridMixin {
    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I"))
    private int createRc$remoteGridDistance(int original) {
        return RemoteView.isRemoteRenderer(this) ? RemoteView.clampRenderDistance(original) : original;
    }

    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"))
    private double createRc$sectionGridX(double original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.followsCamera() ? camera.getPosition().x : original;
    }

    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"))
    private double createRc$sectionGridY(double original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.followsCamera() ? camera.getPosition().y : original;
    }

    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"))
    private double createRc$sectionGridZ(double original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.followsCamera() ? camera.getPosition().z : original;
    }
}
