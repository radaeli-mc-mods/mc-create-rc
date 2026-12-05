package com.radaeli.create_rc.pairing;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.registry.ModContent;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Items that can be bound to an RCU. Create's Linked Controller and the FPV Goggles. Tweaked Controllers join
 * in phase 8 through an adapter. Only controllers pilot; goggles are pairable but never a controller.
 */
public final class PairableItems {
    private PairableItems() {
    }

    public static boolean isPairable(ItemStack stack) {
        return isController(stack) || FpvGoggles.isGoggles(stack);
    }

    /** Whether the item can pilot a vehicle. Goggles never can, even when bound. */
    public static boolean isController(ItemStack stack) {
        return stack.getItem() instanceof LinkedControllerItem;
    }

    /** The RCU this item is bound to, or {@code null} when it is unbound or cannot be bound. */
    @Nullable
    public static UUID boundRcu(ItemStack stack) {
        if (!isPairable(stack)) {
            return null;
        }
        RcuBinding binding = stack.get(ModContent.RCU_BINDING.get());
        return binding == null ? null : binding.rcuId();
    }

    /** Whether the player holds a controller bound to {@code rcuId} in either hand. Read from the server's inventory. */
    public static boolean holdsBindingTo(Player player, UUID rcuId) {
        return holdsController(player.getMainHandItem(), rcuId) || holdsController(player.getOffhandItem(), rcuId);
    }

    private static boolean holdsController(ItemStack stack, UUID rcuId) {
        return isController(stack) && rcuId.equals(boundRcu(stack));
    }
}
