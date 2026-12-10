package com.radaeli.create_rc.mixin.client;

import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The dispatcher a sublevel's sections are compiled with; with Sodium, one shared by every sublevel. */
@Mixin(value = VanillaChunkedSubLevelRenderData.class, remap = false)
public interface SableRenderDataAccessor {
    @Accessor("sectionRenderDispatcher")
    SectionRenderDispatcher createRc$dispatcher();
}
