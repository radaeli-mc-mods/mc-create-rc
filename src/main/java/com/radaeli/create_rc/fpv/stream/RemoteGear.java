package com.radaeli.create_rc.fpv.stream;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * The goggles and transmitter of the player copies in the remote level. Those copies only get vanilla equipment
 * from entity pairing, and nothing from Curios, whose own sync never reaches the remote level. So the server says
 * what each paired player visibly wears, and {@link FpvGoggles} and {@link Transmitters} answer for a copy with
 * that instead of reading its slots.
 */
public final class RemoteGear {
    /** What a player visibly wears; either stack may be empty. */
    public record Worn(ItemStack goggles, ItemStack transmitter) {
        boolean matches(Worn other) {
            return ItemStack.matches(goggles, other.goggles) && ItemStack.matches(transmitter, other.transmitter);
        }
    }

    private static Function<Player, Worn> copies = player -> null;

    private RemoteGear() {
    }

    /** The client's lookup of its remote copies, which returns {@code null} for any other player. */
    public static void source(Function<Player, Worn> lookup) {
        copies = lookup;
    }

    /** What the server told about {@code player}, or {@code null} when it is not a remote copy. */
    @Nullable
    public static Worn of(Player player) {
        return player.level().isClientSide() ? copies.apply(player) : null;
    }

    /** What {@code player} visibly wears, copied, so that a later change to the stacks can be told apart. */
    static Worn wornBy(Player player) {
        return new Worn(FpvGoggles.wornVisibly(player).copy(), Transmitters.wornVisibly(player).copy());
    }
}
