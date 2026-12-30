package com.radaeli.create_rc.equipment;

import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;

/** Putting the mod's worn items on from the hand. */
public final class HandEquip {
    private HandEquip() {
    }

    /**
     * Vanilla's {@code Equipable.swapWithEquipmentSlot} with one difference: the item always leaves the hand. Vanilla
     * leaves a copy there in creative, and two copies of one bound controller or pair of goggles are two different items
     * from then on.
     */
    public static InteractionResultHolder<ItemStack> swap(Item item, EquipmentSlot slot, Level level, Player player,
                                                          InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!player.canUseSlot(slot)) {
            return InteractionResultHolder.pass(held);
        }
        ItemStack worn = player.getItemBySlot(slot);
        boolean locked = EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)
                && !player.isCreative();
        if (locked || ItemStack.matches(held, worn)) {
            return InteractionResultHolder.fail(held);
        }
        if (!level.isClientSide()) {
            player.awardStat(Stats.ITEM_USED.get(item));
        }
        ItemStack back = worn.isEmpty() ? held : worn.copyAndClear();
        player.setItemSlot(slot, held.copyAndClear());
        return InteractionResultHolder.sidedSuccess(back, level.isClientSide());
    }
}
