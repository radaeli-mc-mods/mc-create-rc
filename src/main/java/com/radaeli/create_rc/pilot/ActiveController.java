package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.pairing.PairableItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * The controller a player is using, read from the player's own hands. Runs on both sides.
 *
 * <p>Each kind chooses its hand on its own, as its mod does: a Linked Controller in the main hand and a Tweaked
 * Controller in the off hand are both in use, each for its own mod.
 */
public final class ActiveController {
    private ActiveController() {
    }

    public static ActiveControllerRule.Hand handOf(Player player, ControllerKind kind) {
        if (kind == ControllerKind.TRANSMITTER) {
            // Worn, not held: see TransmitterPilot.
            return ActiveControllerRule.Hand.NONE;
        }
        return ActiveControllerRule.select(kind.matches(player.getMainHandItem()), kind.matches(player.getOffhandItem()));
    }

    public static ItemStack stackOf(Player player, ControllerKind kind) {
        return switch (handOf(player, kind)) {
            case MAIN -> player.getMainHandItem();
            case OFFHAND -> player.getOffhandItem();
            case NONE -> ItemStack.EMPTY;
        };
    }

    /** The RCU bound to the controller of {@code kind} in use, or {@code null} when none is in use or it is unbound. */
    @Nullable
    public static UUID boundRcu(Player player, ControllerKind kind) {
        return PairableItems.boundRcu(stackOf(player, kind));
    }

    /** The RCU bound to the first controller in use, Linked before Tweaked, or {@code null}. */
    @Nullable
    public static UUID boundRcu(Player player) {
        for (ControllerKind kind : ControllerKind.all()) {
            if (handOf(player, kind) != ActiveControllerRule.Hand.NONE) {
                return boundRcu(player, kind);
            }
        }
        return null;
    }

    /**
     * Whether a controller of any kind that the player is using is bound to {@code rcuId}.
     *
     * @param resolve what a bound identity stands for now (see {@link PairableItems#holdsBindingTo})
     */
    public static boolean inUseBoundTo(Player player, UUID rcuId, UnaryOperator<UUID> resolve) {
        for (ControllerKind kind : ControllerKind.all()) {
            UUID bound = boundRcu(player, kind);
            if (bound != null && rcuId.equals(resolve.apply(bound))) {
                return true;
            }
        }
        return false;
    }

    /** Whether the player holds a controller of any kind. */
    public static boolean holdsAny(Player player) {
        return ControllerKind.isController(player.getMainHandItem()) || ControllerKind.isController(player.getOffhandItem());
    }
}
