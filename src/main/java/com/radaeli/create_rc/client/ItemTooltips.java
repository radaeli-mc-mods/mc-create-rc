package com.radaeli.create_rc.client;

import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.registry.ModContent;
import com.simibubi.create.foundation.item.TooltipHelper;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * What this mod's items say about themselves, in Create's style: what the item is, always, and how it is used with
 * Shift held. Create's own {@code ItemDescription} hides both behind Shift. The texts are the lang keys
 * {@code <descriptionId>.tooltip.summary}, {@code .conditionN} and {@code .behaviourN}, with what stands out between
 * underscores.
 */
public final class ItemTooltips {
    private static final FontHelper.Palette PALETTE = FontHelper.Palette.STANDARD_CREATE;

    private ItemTooltips() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ItemTooltips::onClientSetup);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> described().forEach(ItemTooltips::describe));
    }

    private static List<ItemLike> described() {
        return List.of(ModContent.REMOTE_CONTROL_UNIT, ModContent.FPV_CAMERA, ModContent.FPV_GOGGLES,
                ModContent.BASIC_CONTROLLER, ModContent.INTERMEDIATE_CONTROLLER, ModContent.ADVANCED_CONTROLLER,
                ModContent.COPPER_ANTENNA, ModContent.BRASS_ANTENNA, ModContent.DISH_ANTENNA,
                ModContent.ENDER_ANTENNA, ModContent.GPS_MODULE, ModContent.LABEL_GUN);
    }

    private static void describe(ItemLike what) {
        Item item = what.asItem();
        // Under the name, above the item's own lines: an antenna's range, what a controller is linked to.
        TooltipModifier.REGISTRY.register(item, event -> {
            boolean detailed = Screen.hasShiftDown();
            List<Component> lines = lines(item, detailed);
            if (detailed && (event.getToolTip().size() > 1 || PairableItems.isPairable(event.getItemStack()))) {
                lines.add(CommonComponents.EMPTY);
            }
            event.getToolTip().addAll(1, lines);
        });
    }

    /** The lines under the name of {@code item}, with its uses when {@code detailed}. */
    public static List<Component> lines(Item item, boolean detailed) {
        String key = item.getDescriptionId() + ".tooltip.";
        List<Component> lines = new ArrayList<>(TooltipHelper.cutStringTextComponent(I18n.get(key + "summary"), PALETTE));
        lines.add(Component.translatable("tooltip.create_rc.details", Component.literal("Shift")
                .withStyle(detailed ? ChatFormatting.WHITE : ChatFormatting.GRAY)).withStyle(ChatFormatting.DARK_GRAY));
        if (!detailed) {
            return lines;
        }
        lines.add(CommonComponents.EMPTY);
        for (int i = 1; I18n.exists(key + "condition" + i); i++) {
            lines.add(Component.translatable(key + "condition" + i).withStyle(ChatFormatting.GRAY));
            lines.addAll(TooltipHelper.cutStringTextComponent(I18n.get(key + "behaviour" + i), PALETTE.primary(),
                    PALETTE.highlight(), 1));
        }
        return lines;
    }
}
