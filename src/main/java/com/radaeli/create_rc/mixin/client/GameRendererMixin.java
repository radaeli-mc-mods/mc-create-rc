package com.radaeli.create_rc.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.radaeli.create_rc.client.fpv.RemoteView;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Renders the world from the remote context while an FPV view is ready. The swap lasts exactly one call of
 * {@code renderLevel}; the GUI, the player's own level and its renderer are untouched outside it.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @WrapMethod(method = "renderLevel")
    private void createRc$renderRemote(DeltaTracker deltaTracker, Operation<Void> original) {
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
