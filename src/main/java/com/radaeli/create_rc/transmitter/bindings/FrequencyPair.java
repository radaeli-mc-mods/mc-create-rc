package com.radaeli.create_rc.transmitter.bindings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import net.createmod.catnip.data.Couple;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * The two ghost items that name a Redstone Link frequency, the way Create's {@code Couple<Frequency>} does and the
 * Linked Controller stores them: two stacks of one item each, either of which may be empty. Equality compares the
 * items, so two pairs that tune the same link are equal whatever their stacks hold.
 */
public final class FrequencyPair {
    public static final FrequencyPair EMPTY = new FrequencyPair(ItemStack.EMPTY, ItemStack.EMPTY);

    public static final Codec<FrequencyPair> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("first", ItemStack.EMPTY).forGetter(FrequencyPair::first),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("second", ItemStack.EMPTY).forGetter(FrequencyPair::second)
    ).apply(instance, FrequencyPair::of));

    public static final StreamCodec<RegistryFriendlyByteBuf, FrequencyPair> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, FrequencyPair::first,
            ItemStack.OPTIONAL_STREAM_CODEC, FrequencyPair::second,
            FrequencyPair::of);

    private final ItemStack first;
    private final ItemStack second;

    private FrequencyPair(ItemStack first, ItemStack second) {
        this.first = first;
        this.second = second;
    }

    /** A pair of copies of count 1, the way a ghost slot keeps them. */
    public static FrequencyPair of(ItemStack first, ItemStack second) {
        ItemStack a = ghost(first);
        ItemStack b = ghost(second);
        return a.isEmpty() && b.isEmpty() ? EMPTY : new FrequencyPair(a, b);
    }

    /** The pair a Redstone Link is tuned to. */
    public static FrequencyPair of(Couple<Frequency> frequencies) {
        return of(frequencies.getFirst().getStack(), frequencies.getSecond().getStack());
    }

    private static ItemStack ghost(ItemStack stack) {
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
    }

    public ItemStack first() {
        return first;
    }

    public ItemStack second() {
        return second;
    }

    public ItemStack part(int index) {
        return index == 0 ? first : second;
    }

    public boolean isEmpty() {
        return first.isEmpty() && second.isEmpty();
    }

    /** This pair with one of its two items replaced ({@code part} 0 or 1). */
    public FrequencyPair with(int part, ItemStack stack) {
        return part == 0 ? of(stack, second) : of(first, stack);
    }

    /** The key Create's networks use for this pair. */
    public Couple<Frequency> couple() {
        return Couple.create(Frequency.of(first), Frequency.of(second));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FrequencyPair pair
                && ItemStack.isSameItem(first, pair.first) && ItemStack.isSameItem(second, pair.second);
    }

    @Override
    public int hashCode() {
        return Objects.hash(first.isEmpty() ? 0 : first.getItem().hashCode(),
                second.isEmpty() ? 0 : second.getItem().hashCode());
    }

    @Override
    public String toString() {
        return "FrequencyPair[" + first + ", " + second + "]";
    }
}
