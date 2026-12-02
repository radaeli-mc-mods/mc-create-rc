package com.radaeli.create_rc.pairing;

import com.radaeli.create_rc.registry.ModContent;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Items that can be bound to an RCU. Only Create's Linked Controller is supported in phase 2. Tweaked
 * Controllers join in phase 8 through an adapter, and goggles in phase 6, without changing the binding.
 */
public final class PairableItems {
    private PairableItems() {
    }

    public static boolean isPairable(ItemStack stack) {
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

    /** Whether the player holds a pairable item bound to {@code rcuId} in either hand. Read from the server's inventory. */
    public static boolean holdsBindingTo(Player player, UUID rcuId) {
        return rcuId.equals(boundRcu(player.getMainHandItem())) || rcuId.equals(boundRcu(player.getOffhandItem()));
    }
}
