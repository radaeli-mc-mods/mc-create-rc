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
 * The parts of the remote frame that hold with any terrain renderer. Vanilla centres the dark lower half of the
 * sky on the player's body, so while a remote frame is rendered it follows the camera. The remote renderer also
 * works within the radius the server streams, not the player's render distance: its section grid (built in
 * {@code allChanged}), entity view scale and fog colour use the clamped value.
 *
 * <p>{@code setupRender} is handled elsewhere, because Sodium replaces it: {@link VanillaSectionGridMixin}
 * without Sodium, {@link SodiumWorldRendererMixin} with it.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyExpressionValue(method = {"allChanged", "renderLevel"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I"))
    private int createRc$remoteRenderDistance(int original) {
        return RemoteView.isRemoteRenderer(this) ? RemoteView.clampRenderDistance(original) : original;
    }

    @ModifyExpressionValue(method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 createRc$horizon(Vec3 original, @Local(argsOnly = true) Camera camera) {
        return RemoteView.isRendering() ? camera.getPosition() : original;
    }
}
