package com.radaeli.create_rc.equipment;

import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Putting the mod's worn items on from the hand. */
public final class HandEquip {
    /** What the client shows of the local player's worn items; nothing on a dedicated server. */
    public interface Client {
        /** Whether the player's hands are on the worn transmitter, or it is being put on. */
        boolean transmitterBusy(Player player);

        /** The player put {@code item} on: its animation starts with it, not when the server answers. */
        void puttingOn(Player player, Item item, boolean rightHand);
    }

    @Nullable
    private static Client client;

    private HandEquip() {
    }

    public static void setClient(Client hooks) {
        client = hooks;
    }

    public static boolean transmitterBusyOnClient(Player player) {
        return client != null && client.transmitterBusy(player);
    }

    /** Whether the worn {@code stack} cannot be taken off, as with the curse of binding. */
    public static boolean locked(Player player, ItemStack stack) {
        return EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE) && !player.isCreative();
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
        if (locked(player, worn) || ItemStack.matches(held, worn)) {
            return InteractionResultHolder.fail(held);
        }
        if (!level.isClientSide()) {
            player.awardStat(Stats.ITEM_USED.get(item));
        }
        ItemStack back = worn.isEmpty() ? held : worn.copyAndClear();
        player.setItemSlot(slot, held.copyAndClear());
        if (level.isClientSide() && client != null) {
            client.puttingOn(player, item, (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT));
        }
        return InteractionResultHolder.sidedSuccess(back, level.isClientSide());
    }
}
