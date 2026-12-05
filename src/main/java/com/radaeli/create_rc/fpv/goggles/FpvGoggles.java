package com.radaeli.create_rc.fpv.goggles;

import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** What the server reads about a player's FPV Goggles: only the vanilla helmet slot counts. */
public final class FpvGoggles {
    private FpvGoggles() {
    }

    /** Whether {@code stack} is a pair of FPV Goggles. */
    public static boolean isGoggles(ItemStack stack) {
        return stack.getItem() instanceof FpvGogglesItem;
    }

    /** The goggles the player wears in the vanilla helmet slot, or {@link ItemStack#EMPTY}. */
    public static ItemStack worn(Player player) {
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        return isGoggles(head) ? head : ItemStack.EMPTY;
    }

    /** The RCU the worn goggles are bound to, or {@code null} when none are worn or they are unbound. */
    @Nullable
    public static UUID wornBinding(Player player) {
        ItemStack worn = worn(player);
        if (worn.isEmpty()) {
            return null;
        }
        RcuBinding binding = worn.get(ModContent.RCU_BINDING.get());
        return binding == null ? null : binding.rcuId();
    }
}
