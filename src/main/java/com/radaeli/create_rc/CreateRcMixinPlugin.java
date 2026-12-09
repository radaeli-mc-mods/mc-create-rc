package com.radaeli.create_rc;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Chooses the mixins that depend on another mod: the terrain renderer (Sodium or vanilla) and the optional
 * Create: Tweaked Controllers. It runs before the mods are constructed, so it asks the loading list and must not
 * touch game classes.
 */
public final class CreateRcMixinPlugin implements IMixinConfigPlugin {
    private boolean sodium;
    private boolean tweaked;

    @Override
    public void onLoad(String mixinPackage) {
        sodium = LoadingModList.get().getModFileById("sodium") != null;
        tweaked = LoadingModList.get().getModFileById("create_tweaked_controllers") != null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".VanillaSectionGridMixin")) {
            return !sodium;
        }
        if (mixinClassName.endsWith(".SodiumWorldRendererMixin")) {
            return sodium;
        }
        if (mixinClassName.endsWith(".TweakedControllerServerHandlerMixin")) {
            return tweaked;
        }
        return true;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
