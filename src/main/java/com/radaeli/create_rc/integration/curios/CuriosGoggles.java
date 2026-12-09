package com.radaeli.create_rc.integration.curios;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesSlots;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;

/**
 * Finds FPV Goggles in the Curios slots of a player, on either side. Load only when Curios is installed.
 *
 * <p>Cosmetic slots never count: they show an item without equipping it. The slot's rendering toggle only matters
 * for drawing the goggles on the player, never for the session.
 */
public final class CuriosGoggles {
    private CuriosGoggles() {
    }

    /** The pair that counts, by {@link GogglesSlots}, or {@link ItemStack#EMPTY}. */
    public static ItemStack worn(Player player, boolean visibleOnly) {
        return CuriosApi.getCuriosInventory(player)
                .map(inventory -> pick(inventory.findCurios(FpvGoggles::isGoggles), visibleOnly))
                .orElse(ItemStack.EMPTY);
    }

    private static ItemStack pick(Iterable<SlotResult> results, boolean visibleOnly) {
        ItemStack best = ItemStack.EMPTY;
        int bestRank = GogglesSlots.NOT_ACCEPTED;
        int bestIndex = Integer.MAX_VALUE;
        for (SlotResult result : results) {
            SlotContext slot = result.slotContext();
            int rank = GogglesSlots.rank(slot.identifier());
            if (rank == GogglesSlots.NOT_ACCEPTED || slot.cosmetic() || visibleOnly && !slot.visible()) {
                continue;
            }
            if (best.isEmpty() || GogglesSlots.beats(rank, slot.index(), bestRank, bestIndex)) {
                best = result.stack();
                bestRank = rank;
                bestIndex = slot.index();
            }
        }
        return best;
    }
}
