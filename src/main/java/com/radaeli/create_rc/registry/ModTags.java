package com.radaeli.create_rc.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import static com.radaeli.create_rc.neoforge.CreateRcMod.MOD_ID;

/** The tags this mod reads. Their contents live in {@code data/create_rc/tags}. */
public final class ModTags {
    /** Items that fit the antenna slot of an RCU. */
    public static final TagKey<Item> ANTENNAS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "antennas"));

    private ModTags() {
    }
}
