package com.radaeli.create_rc.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** {@code Minecraft.levelRenderer} is final; the remote view swaps it for one frame at a time. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Mutable
    @Accessor("levelRenderer")
    void createRc$setLevelRenderer(LevelRenderer renderer);
}
