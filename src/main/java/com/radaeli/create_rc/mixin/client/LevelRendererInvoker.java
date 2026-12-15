package com.radaeli.create_rc.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The two steps of a frame that find and compile the visible sections, without drawing anything. The remote view
 * runs them on its renderer while the local view is still shown, so the remote one is ready when it takes over.
 * Sodium overwrites {@code setupRender} with its own terrain setup, which then runs instead.
 */
@Mixin(LevelRenderer.class)
public interface LevelRendererInvoker {
    @Invoker("setupRender")
    void createRc$setupRender(Camera camera, Frustum frustum, boolean hasCapturedFrustum, boolean isSpectator);

    @Invoker("compileSections")
    void createRc$compileSections(Camera camera);
}
