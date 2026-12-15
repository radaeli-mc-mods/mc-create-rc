package com.radaeli.create_rc.fpv.goggles;

import com.radaeli.create_rc.fpv.stream.RemoteGear;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.curios.CuriosGoggles;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * What both sides read about a player's FPV Goggles. The vanilla helmet slot counts first; with Curios installed,
 * the dedicated goggles slot and any Curios head slot count too ({@link GogglesSlots}). Only one pair is read.
 */
public final class FpvGoggles {
    private FpvGoggles() {
    }

    /** Whether {@code stack} is a pair of FPV Goggles. */
    public static boolean isGoggles(ItemStack stack) {
        return stack.getItem() instanceof FpvGogglesItem;
    }

    /** The goggles the player wears, or {@link ItemStack#EMPTY}. */
    public static ItemStack worn(Player player) {
        return worn(player, false);
    }

    /**
     * The goggles to draw on the player: the helmet slot, or a Curios slot whose rendering is on. The pair worn in
     * the helmet slot is drawn even when another one is the pair that counts.
     */
    public static ItemStack wornVisibly(Player player) {
        return worn(player, true);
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

    private static ItemStack worn(Player player, boolean visibleOnly) {
        RemoteGear.Worn copy = RemoteGear.of(player);
        if (copy != null) {
            return copy.goggles();
        }
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (isGoggles(head)) {
            return head;
        }
        return Integrations.curios() ? CuriosGoggles.worn(player, visibleOnly) : ItemStack.EMPTY;
    }
}
