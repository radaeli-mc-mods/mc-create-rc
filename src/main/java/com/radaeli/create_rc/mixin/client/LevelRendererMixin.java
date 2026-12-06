package com.radaeli.create_rc.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.radaeli.create_rc.client.fpv.RemoteView;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla centres two things of the level renderer on the player's body instead of the camera: the grid of
 * render sections ({@code ViewArea}) and the dark lower half of the sky. While a remote frame is rendered the
 * body may be far from the camera, so both follow the camera instead; otherwise nothing past the player's own
 * render distance could ever be built or drawn, and the remote world would look like the void.
 *
 * <p>The remote renderer also works within the radius the server streams, not the player's render distance:
 * its section grid (built in {@code allChanged}, checked every frame in {@code setupRender}), entity view scale
 * and fog colour use the clamped value. The grid size and the per-frame check must read the same value, or the
 * renderer would rebuild itself every frame.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyExpressionValue(method = {"allChanged", "setupRender", "renderLevel"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I"))
    private int createRc$remoteRenderDistance(int original) {
        return RemoteView.isRemoteRenderer(this) ? RemoteView.clampRenderDistance(original) : original;
    }

    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"))
    private double createRc$sectionGridX(double original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.isRendering() ? camera.getPosition().x : original;
    }

    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"))
    private double createRc$sectionGridY(double original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.isRendering() ? camera.getPosition().y : original;
    }

    @ModifyExpressionValue(method = "setupRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"))
    private double createRc$sectionGridZ(double original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.isRendering() ? camera.getPosition().z : original;
    }

    @ModifyExpressionValue(method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 createRc$horizon(Vec3 original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.isRendering() ? camera.getPosition() : original;
    }
}
