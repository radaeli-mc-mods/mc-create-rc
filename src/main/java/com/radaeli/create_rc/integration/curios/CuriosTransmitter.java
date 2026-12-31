package com.radaeli.create_rc.integration.curios;

import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.Optional;

/**
 * The transmitter in the Curios {@code body} slots, on either side. Load only when Curios is installed. Only the
 * slots' own stacks count, never the cosmetic ones; the rendering toggle only decides whether it is drawn.
 */
public final class CuriosTransmitter {
    private CuriosTransmitter() {
    }

    public static ItemStack worn(Player player, boolean visibleOnly) {
        return handler(player).map(handler -> {
            IDynamicStackHandler stacks = handler.getStacks();
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack stack = stacks.getStackInSlot(i);
                boolean shown = i >= handler.getRenders().size() || handler.getRenders().get(i);
                if (Transmitters.isTransmitter(stack) && (!visibleOnly || shown)) {
                    return stack;
                }
            }
            return ItemStack.EMPTY;
        }).orElse(ItemStack.EMPTY);
    }

    /** Whether the player has an empty body slot for a transmitter. */
    public static boolean hasFreeSlot(Player player) {
        return freeSlot(player) >= 0;
    }

    /** Puts {@code stack} in the first empty body slot; returns whether it went in. */
    public static boolean equip(Player player, ItemStack stack) {
        int slot = freeSlot(player);
        Optional<IDynamicStackHandler> stacks = handler(player).map(ICurioStacksHandler::getStacks);
        if (slot < 0 || stacks.isEmpty()) {
            return false;
        }
        stacks.get().setStackInSlot(slot, stack);
        return true;
    }

    /** Puts {@code stack} where the worn transmitter is and returns that one; with none worn, nothing is moved. */
    public static ItemStack replace(Player player, ItemStack stack) {
        return handler(player).map(handler -> {
            IDynamicStackHandler stacks = handler.getStacks();
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack worn = stacks.getStackInSlot(i);
                if (Transmitters.isTransmitter(worn)) {
                    ItemStack back = worn.copy();
                    stacks.setStackInSlot(i, stack.copyAndClear());
                    return back;
                }
            }
            return stack;
        }).orElse(stack);
    }

    private static int freeSlot(Player player) {
        return handler(player).map(handler -> {
            IDynamicStackHandler stacks = handler.getStacks();
            for (int i = 0; i < stacks.getSlots(); i++) {
                if (stacks.getStackInSlot(i).isEmpty()) {
                    return i;
                }
            }
            return -1;
        }).orElse(-1);
    }

    private static Optional<ICurioStacksHandler> handler(Player player) {
        return CuriosApi.getCuriosInventory(player).flatMap(inventory -> inventory.getStacksHandler(Transmitters.CURIOS_SLOT));
    }
}
