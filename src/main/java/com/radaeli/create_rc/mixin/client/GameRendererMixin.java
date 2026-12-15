package com.radaeli.create_rc.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.radaeli.create_rc.client.fpv.RemoteView;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Renders the world from the remote context while an FPV view is ready. The swap lasts exactly one call of
 * {@code renderLevel}; the GUI, the player's own level and its renderer are untouched outside it. During that
 * frame the fog and far plane use the streamed radius, so the edge of the remote world fades like vanilla's.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @ModifyExpressionValue(method = "renderLevel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I"))
    private int createRc$remoteFogDistance(int original) {
        return RemoteView.isRendering() ? RemoteView.clampRenderDistance(original) : original;
    }

    @WrapMethod(method = "renderLevel")
    private void createRc$renderRemote(DeltaTracker deltaTracker, Operation<Void> original) {
        // A remote view filling behind the local one prepares its sections, and may take over for this frame.
        RemoteView.warmPending();
        if (!RemoteView.beginRender()) {
            original.call(deltaTracker);
            return;
        }
        try {
            original.call(deltaTracker);
        } finally {
            RemoteView.endRender();
        }
    }
}
