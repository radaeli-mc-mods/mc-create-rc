package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.pairing.PairableItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** The controller a player is using, read from the player's own hands. Runs on both sides. */
public final class ActiveController {
    private ActiveController() {
    }

    public static ActiveControllerRule.Hand handOf(Player player) {
        return ActiveControllerRule.select(
                PairableItems.isController(player.getMainHandItem()),
                PairableItems.isController(player.getOffhandItem()));
    }

    public static ItemStack stackOf(Player player) {
        return switch (handOf(player)) {
            case MAIN -> player.getMainHandItem();
            case OFFHAND -> player.getOffhandItem();
            case NONE -> ItemStack.EMPTY;
        };
    }

    /** The RCU bound to the controller in use, or {@code null} when none is in use or it is unbound. */
    @Nullable
    public static UUID boundRcu(Player player) {
        return PairableItems.boundRcu(stackOf(player));
    }
}
