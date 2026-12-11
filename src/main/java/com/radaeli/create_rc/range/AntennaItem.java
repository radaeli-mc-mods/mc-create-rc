package com.radaeli.create_rc.range;

import com.radaeli.create_rc.loading.LoadingConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.ChatFormatting;

import java.util.List;

/**
 * An antenna for the Remote Control Unit. It does nothing in the hand: installed in the RCU's antenna slot, its
 * tier sets the range of the installation ({@link AntennaRanges}). The four tiers share this class and differ in
 * the tier they carry.
 */
public final class AntennaItem extends Item {
    private final AntennaTier tier;

    public AntennaItem(AntennaTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public AntennaTier tier() {
        return tier;
    }

    /**
     * The range line of the tooltip. It reads the server config as this side has it: on a remote server's client the
     * values are the defaults, which only matters for a server that changed them.
     */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        LinkRange range = AntennaRanges.of(tier.level(), LoadingConfig.rangeSettings());
        Component line;
        if (range.isUnlimited()) {
            line = Component.translatable("tooltip.create_rc.antenna.unlimited");
        } else if (range.blocks() == Integer.MAX_VALUE) {
            line = Component.translatable("tooltip.create_rc.antenna.unlimited_one_dimension");
        } else {
            line = Component.translatable("tooltip.create_rc.antenna.blocks", range.blocks());
        }
        tooltip.add(line.copy().withStyle(ChatFormatting.GRAY));
    }
}
