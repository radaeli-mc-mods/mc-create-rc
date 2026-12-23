package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Which models and strap texture a transmitter is drawn with: its tier's, or the tier's preview while the visual
 * remodel is under review (docs/PLANO-REMODELAGEM-VISUAL.md). A preview changes nothing but the drawing, and is asked
 * for on the stack with vanilla's own component: {@code /give @s create_rc:basic_controller[custom_model_data=1]}.
 * The item's model JSON answers to the same value.
 */
public record TransmitterLook(TransmitterTier tier, boolean preview) {
    /** The {@code custom_model_data} that asks for the preview. */
    public static final int PREVIEW = 1;

    private static final ResourceLocation STRAP = strap("transmitter_strap");
    private static final ResourceLocation PREVIEW_STRAP = strap("new_transmitter_strap");

    public TransmitterLook {
        preview = preview && hasPreview(tier);
    }

    /** The look of a stack, or {@code null} when it is not a transmitter. */
    public static TransmitterLook of(ItemStack stack) {
        if (!(stack.getItem() instanceof TransmitterItem item)) {
            return null;
        }
        CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return new TransmitterLook(item.tier(), data != null && data.value() == PREVIEW);
    }

    /** The tiers that have a {@code new_<id>} model to review. */
    public static boolean hasPreview(TransmitterTier tier) {
        return tier == TransmitterTier.BASIC;
    }

    /** The folder of the part models under {@code models/item}. */
    public String modelId() {
        return preview ? "new_" + tier.modelId() : tier.modelId();
    }

    public ResourceLocation strapTexture() {
        return preview ? PREVIEW_STRAP : STRAP;
    }

    private static ResourceLocation strap(String name) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "textures/entity/" + name + ".png");
    }
}
