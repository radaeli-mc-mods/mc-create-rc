package com.radaeli.create_rc.fpv.goggles;

import com.radaeli.create_rc.equipment.HandEquip;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** FPV Goggles: worn in the vanilla helmet slot, bound to an RCU like a controller. No armor, no overlay. */
public final class FpvGogglesItem extends Item implements Equipable {
    public FpvGogglesItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        InteractionResultHolder<ItemStack> result = HandEquip.swap(this, EquipmentSlot.HEAD, level, player, hand);
        if (result.getResult().consumesAction() && player instanceof ServerPlayer serverPlayer) {
            GogglesPoseService.equippedFromHand(serverPlayer, hand);
        }
        return result;
    }
}
