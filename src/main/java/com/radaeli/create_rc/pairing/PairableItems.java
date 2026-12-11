package com.radaeli.create_rc.pairing;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.pilot.ControllerKind;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Items that can be bound to an RCU: the controllers of every {@link ControllerKind} and the FPV Goggles. Only
 * controllers pilot; goggles are pairable but never a controller.
 */
public final class PairableItems {
    private PairableItems() {
    }

    public static boolean isPairable(ItemStack stack) {
        return isController(stack) || FpvGoggles.isGoggles(stack);
    }

    /** Whether the item can pilot a vehicle. Goggles never can, even when bound. */
    public static boolean isController(ItemStack stack) {
        return ControllerKind.isController(stack);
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

    /**
     * Whether the player holds a controller bound to {@code rcuId} in either hand, or wears a transmitter bound to it.
     * Read from the server's inventory.
     *
     * @param resolve what a bound identity stands for now, so that a binding to a merged RCU reaches the survivor
     */
    public static boolean holdsBindingTo(Player player, UUID rcuId, UnaryOperator<UUID> resolve) {
        return holdsController(player.getMainHandItem(), rcuId, resolve)
                || holdsController(player.getOffhandItem(), rcuId, resolve)
                || holdsController(Transmitters.worn(player), rcuId, resolve);
    }

    private static boolean holdsController(ItemStack stack, UUID rcuId, UnaryOperator<UUID> resolve) {
        if (!isController(stack)) {
            return false;
        }
        UUID bound = boundRcu(stack);
        return bound != null && rcuId.equals(resolve.apply(bound));
    }
}
