package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.equipment.HandEquip;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.curios.CuriosTransmitter;
import com.radaeli.create_rc.transmitter.config.TransmitterConfigService;
import com.radaeli.create_rc.transmitter.menu.StackLocator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The mod's own remote controller, a radio transmitter hung from the neck by a strap. It is worn in the vanilla
 * chestplate slot or, with Curios, in a {@code body} slot, and is used while worn: the interaction key brings it up
 * to the chest and opens the antenna (see {@link TransmitterMotion}).
 *
 * <p>Using it from the hand puts it on, with the strap animation: the chestplate slot when it is free, otherwise a
 * free Curios body slot, otherwise it swaps with the chestplate like any armour. With a transmitter worn already, the two
 * swap places, wherever that one is worn, unless it is in use or moving. Held, it hangs from the hand by its
 * side exactly as the first frame of that animation has it (display transforms from
 * blockbench/transmitter-held-display.mjs, {@link TransmitterRig#inHand}). Sneak + use opens its configuration menu
 * instead ({@link TransmitterConfigService}).
 */
public final class TransmitterItem extends Item implements Equipable {
    private final TransmitterTier tier;

    public TransmitterItem(TransmitterTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public TransmitterTier tier() {
        return tier;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            // Sneak + use configures it instead of putting it on.
            if (player instanceof ServerPlayer serverPlayer) {
                TransmitterConfigService.open(serverPlayer,
                        hand == InteractionHand.MAIN_HAND ? StackLocator.MAIN_HAND : StackLocator.OFF_HAND);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        ItemStack worn = Transmitters.worn(player);
        if (!worn.isEmpty() && (player instanceof ServerPlayer serverPlayer ? TransmitterPoseService.isBusy(serverPlayer)
                : HandEquip.transmitterBusyOnClient(player))) {
            if (player instanceof ServerPlayer serverPlayer) {
                // The client may have swapped them already, a moment ahead.
                serverPlayer.inventoryMenu.sendAllDataToRemote();
            }
            return InteractionResultHolder.fail(stack);
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        InteractionResultHolder<ItemStack> result;
        if (Transmitters.isTransmitter(chest) || worn.isEmpty() && (chest.isEmpty() || !Integrations.curios()
                || !CuriosTransmitter.hasFreeSlot(player))) {
            result = HandEquip.swap(this, EquipmentSlot.CHEST, level, player, hand);
        } else if (!worn.isEmpty()) {
            // Worn in a Curios slot, which only the server changes.
            if (HandEquip.locked(player, worn) || ItemStack.matches(stack, worn)) {
                return InteractionResultHolder.fail(stack);
            }
            player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
            result = InteractionResultHolder.sidedSuccess(
                    level.isClientSide() ? stack : CuriosTransmitter.replace(player, stack), level.isClientSide());
        } else {
            if (!level.isClientSide()) {
                CuriosTransmitter.equip(player, stack.copyAndClear());
            }
            player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
            result = InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
        if (result.getResult().consumesAction() && player instanceof ServerPlayer serverPlayer) {
            TransmitterPoseService.equippedFromHand(serverPlayer, hand);
        }
        return result;
    }
}
