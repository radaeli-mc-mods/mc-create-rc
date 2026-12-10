package com.radaeli.create_rc.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import net.minecraft.client.Camera;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Makes each sublevel compile its sections from its own level. Sable assumes there is only one client level: with
 * Sodium every sublevel shares one {@code SectionRenderDispatcher}, pointed at the level of whichever sublevel
 * built its render data last, and without it a sublevel keeps the dispatcher of the renderer that was current
 * when it was built. The FPV view adds a second level with its own copy of the vehicle, so after a view closed
 * the player's vehicle was compiled from the discarded copy, and new blocks on it stayed invisible.
 *
 * <p>Compile tasks copy their blocks as they are created, on this thread, so pointing the dispatcher at the
 * right level for the length of this call is enough. The previous level is put back, because without Sodium the
 * dispatcher is also the one compiling the terrain.
 */
@Mixin(value = VanillaChunkedSubLevelRenderData.class, remap = false)
abstract class SableSubLevelCompileMixin {
    @Shadow
    @Final
    private SectionRenderDispatcher sectionRenderDispatcher;

    @WrapMethod(method = "compileSections")
    private void createRc$compileFromOwnLevel(PrioritizeChunkUpdates priority, RenderRegionCache cache, Camera camera,
                                              Operation<Void> original) {
        ClientLevel previous = ((SectionRenderDispatcherAccessor) sectionRenderDispatcher).createRc$level();
        sectionRenderDispatcher.setLevel(((VanillaChunkedSubLevelRenderData) (Object) this).getSubLevel().getLevel());
        try {
            original.call(priority, cache, camera);
        } finally {
            sectionRenderDispatcher.setLevel(previous);
        }
    }
}
