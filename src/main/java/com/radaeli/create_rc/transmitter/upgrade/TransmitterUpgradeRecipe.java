package com.radaeli.create_rc.transmitter.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * A shaped crafting recipe whose result inherits the transmitter in the grid (C5). 1.21.1 has no
 * {@code crafting_transmute}, and a plain shaped recipe would hand out a blank controller and throw away the
 * player's bindings and pairing. It stays a {@link ShapedRecipe} (so the crafting table, the recipe book and recipe
 * viewers read it as any shaped recipe) and only changes {@link #assemble}: see {@link TransmitterUpgrades}.
 *
 * <p>JSON is the vanilla shaped format with the type {@code create_rc:transmitter_upgrade}; the lower tier's
 * transmitter is an ordinary ingredient.
 */
public final class TransmitterUpgradeRecipe extends ShapedRecipe {
    public TransmitterUpgradeRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern,
                                    ItemStack result, boolean showNotification) {
        super(group, category, pattern, result, showNotification);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = super.assemble(input, registries);
        ItemStack old = TransmitterUpgrades.source(input, result);
        return old.isEmpty() ? result : TransmitterUpgrades.carry(old, result);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModContent.TRANSMITTER_UPGRADE_SERIALIZER.get();
    }

    public static final class Serializer implements RecipeSerializer<TransmitterUpgradeRecipe> {
        private static final MapCodec<TransmitterUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
                instance.group(
                        Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                        CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC)
                                .forGetter(ShapedRecipe::category),
                        ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                        ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.getResultItem(null)),
                        Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
                ).apply(instance, TransmitterUpgradeRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, TransmitterUpgradeRecipe> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, ShapedRecipe::getGroup,
                        CraftingBookCategory.STREAM_CODEC, ShapedRecipe::category,
                        ShapedRecipePattern.STREAM_CODEC, recipe -> recipe.pattern,
                        ItemStack.STREAM_CODEC, recipe -> recipe.getResultItem(null),
                        ByteBufCodecs.BOOL, ShapedRecipe::showNotification,
                        TransmitterUpgradeRecipe::new);

        @Override
        public MapCodec<TransmitterUpgradeRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, TransmitterUpgradeRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
