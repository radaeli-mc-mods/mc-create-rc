package com.radaeli.create_rc.fpv.gps;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * The GPS module of the Remote Control Unit. It does nothing in the hand: installed in the RCU's GPS slot, it gives
 * the installation's FPV view a compass rose, coordinates and the distance to the player.
 */
public final class GpsModuleItem extends Item {
    public GpsModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.create_rc.gps_module").withStyle(ChatFormatting.GRAY));
    }
}
