package com.radaeli.create_rc.transmitter.bindings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.Travel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The bindings of a transmitter, the data component every transmitter carries. It holds only what differs from the
 * tier's defaults ({@link ControlLayout}): a slot without an entry sends nothing and uses its default key. That keeps
 * a fresh controller's component empty (and out of the item's save and sync), and lets a player's own keys survive a
 * change of the defaults.
 *
 * <p>The frequencies are the player's own choice and live on the item, so they follow it through chests and
 * trades; the client reads the keys and settings from the same item to drive its input, and never sends frequencies
 * (the server reads them from the worn stack). Immutable: every {@code with} returns a new value, normalised so that
 * an entry equal to its default is dropped.
 */
public record TransmitterBindings(Map<String, ButtonBinding> buttons, Map<String, AxisBinding> axes) {
    public static final TransmitterBindings EMPTY = new TransmitterBindings(Map.of(), Map.of());

    public static final Codec<TransmitterBindings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, ButtonBinding.CODEC).optionalFieldOf("buttons", Map.of())
                    .forGetter(TransmitterBindings::buttons),
            Codec.unboundedMap(Codec.STRING, AxisBinding.CODEC).optionalFieldOf("axes", Map.of())
                    .forGetter(TransmitterBindings::axes)
    ).apply(instance, TransmitterBindings::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, TransmitterBindings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ButtonBinding.STREAM_CODEC),
            TransmitterBindings::buttons,
            ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, AxisBinding.STREAM_CODEC),
            TransmitterBindings::axes,
            TransmitterBindings::new);

    public TransmitterBindings {
        buttons = Map.copyOf(buttons);
        axes = Map.copyOf(axes);
    }

    /* Reading. */

    /** The bindings on {@code stack}; the defaults of its tier when it has none, and for any other item. */
    public static TransmitterBindings of(ItemStack stack) {
        TransmitterBindings bindings = stack.get(ModContent.TRANSMITTER_BINDINGS.get());
        return bindings == null ? EMPTY : bindings;
    }

    /** The tier of a transmitter stack, or {@code null}. */
    public static TransmitterTier tierOf(ItemStack stack) {
        return stack.getItem() instanceof TransmitterItem item ? item.tier() : null;
    }

    /** Writes the bindings back to the item; an empty set removes the component. */
    public static void store(ItemStack stack, TransmitterBindings bindings) {
        if (bindings.buttons.isEmpty() && bindings.axes.isEmpty()) {
            stack.remove(ModContent.TRANSMITTER_BINDINGS.get());
        } else {
            stack.set(ModContent.TRANSMITTER_BINDINGS.get(), bindings);
        }
    }

    public static ButtonBinding defaultButton(ControlLayout.Button button) {
        return new ButtonBinding(FrequencyPair.EMPTY, button.defaultKey(), false);
    }

    public static AxisBinding defaultAxis(ControlLayout.Axis axis) {
        return new AxisBinding(FrequencyPair.EMPTY, FrequencyPair.EMPTY, AxisSource.KEYS, axis.defaultNegative(),
                axis.defaultPositive(), axis.defaultTravel(), AxisDriver.DEFAULT_SENSITIVITY,
                AxisDriver.DEFAULT_DEAD_ZONE, true, AxisDriver.DEFAULT_SPRING_DELAY_MS);
    }

    /** The binding of button {@code id}: the stored one, or the layout's default. */
    public ButtonBinding button(ControlLayout layout, String id) {
        ButtonBinding stored = buttons.get(id);
        if (stored != null) {
            return stored;
        }
        ControlLayout.Button button = layout.button(id);
        return button == null ? null : defaultButton(button);
    }

    public AxisBinding axis(ControlLayout layout, String id) {
        AxisBinding stored = axes.get(id);
        if (stored != null) {
            return stored;
        }
        ControlLayout.Axis axis = layout.axis(id);
        return axis == null ? null : defaultAxis(axis);
    }

    public FrequencyPair pair(ControlLayout layout, ControlLayout.Slot slot) {
        return switch (slot.kind()) {
            case BUTTON -> button(layout, slot.id()).frequencies();
            case AXIS_POSITIVE -> axis(layout, slot.id()).positive();
            case AXIS_NEGATIVE -> axis(layout, slot.id()).negative();
        };
    }

    public KeyRef key(ControlLayout layout, ControlLayout.Slot slot) {
        return switch (slot.kind()) {
            case BUTTON -> button(layout, slot.id()).key();
            case AXIS_POSITIVE -> axis(layout, slot.id()).positiveKey();
            case AXIS_NEGATIVE -> axis(layout, slot.id()).negativeKey();
        };
    }

    /** Whether any slot already sends this pair, so that discovery and import do not add it twice. */
    public boolean hasPair(ControlLayout layout, FrequencyPair pair) {
        for (ControlLayout.Slot slot : layout.slots()) {
            if (pair.equals(pair(layout, slot))) {
                return true;
            }
        }
        return false;
    }

    /** The buttons without a frequency, body first and then the keypad, in the layout's order. */
    public List<String> freeButtons(ControlLayout layout) {
        List<String> free = new ArrayList<>();
        for (ControlLayout.Button button : layout.buttons()) {
            if (button(layout, button.id()).frequencies().isEmpty()) {
                free.add(button.id());
            }
        }
        return free;
    }

    /** Every key some slot uses right now. */
    public Set<KeyRef> usedKeys(ControlLayout layout) {
        Set<KeyRef> keys = new HashSet<>();
        for (ControlLayout.Slot slot : layout.slots()) {
            KeyRef key = key(layout, slot);
            if (!key.isNone()) {
                keys.add(key);
            }
        }
        return keys;
    }

    /* Changing. */

    public TransmitterBindings withButton(ControlLayout layout, String id, ButtonBinding binding) {
        Map<String, ButtonBinding> next = new HashMap<>(buttons);
        ControlLayout.Button button = layout.button(id);
        if (button == null) {
            return this;
        }
        if (binding.equals(defaultButton(button))) {
            next.remove(id);
        } else {
            next.put(id, binding);
        }
        return new TransmitterBindings(next, axes);
    }

    public TransmitterBindings withAxis(ControlLayout layout, String id, AxisBinding binding) {
        Map<String, AxisBinding> next = new HashMap<>(axes);
        ControlLayout.Axis axis = layout.axis(id);
        if (axis == null) {
            return this;
        }
        if (binding.equals(defaultAxis(axis))) {
            next.remove(id);
        } else {
            next.put(id, binding);
        }
        return new TransmitterBindings(buttons, next);
    }

    public TransmitterBindings withPair(ControlLayout layout, ControlLayout.Slot slot, FrequencyPair pair) {
        return switch (slot.kind()) {
            case BUTTON -> withButton(layout, slot.id(), button(layout, slot.id()).withFrequencies(pair));
            case AXIS_POSITIVE -> withAxis(layout, slot.id(), axis(layout, slot.id()).withPositive(pair));
            case AXIS_NEGATIVE -> withAxis(layout, slot.id(), axis(layout, slot.id()).withNegative(pair));
        };
    }

    /** Sets the key of one slot without looking at the others. */
    private TransmitterBindings withRawKey(ControlLayout layout, ControlLayout.Slot slot, KeyRef key) {
        return switch (slot.kind()) {
            case BUTTON -> withButton(layout, slot.id(), button(layout, slot.id()).withKey(key));
            case AXIS_POSITIVE -> withAxis(layout, slot.id(), axis(layout, slot.id()).withPositiveKey(key));
            case AXIS_NEGATIVE -> withAxis(layout, slot.id(), axis(layout, slot.id()).withNegativeKey(key));
        };
    }

    /**
     * Gives {@code key} to {@code slot}. A key drives one slot: any other slot that had it is left without a key.
     * {@link KeyRef#NONE} just unbinds the slot.
     */
    public TransmitterBindings withKey(ControlLayout layout, ControlLayout.Slot slot, KeyRef key) {
        TransmitterBindings result = this;
        if (!key.isNone()) {
            for (ControlLayout.Slot other : layout.slots()) {
                if (!other.equals(slot) && key.equals(result.key(layout, other))) {
                    result = result.withRawKey(layout, other, KeyRef.NONE);
                }
            }
        }
        return result.withRawKey(layout, slot, key);
    }

    /** Exchanges the frequency pairs of two slots, the way a player reorganises commands; keys stay where they are. */
    public TransmitterBindings swap(ControlLayout layout, ControlLayout.Slot a, ControlLayout.Slot b) {
        FrequencyPair first = pair(layout, a);
        FrequencyPair second = pair(layout, b);
        return withPair(layout, a, second).withPair(layout, b, first);
    }

    /**
     * Empties a slot: its pair, its toggle and its key back to the default. For an axis direction it is the pair and
     * the key of that direction only.
     */
    public TransmitterBindings clear(ControlLayout layout, ControlLayout.Slot slot) {
        return switch (slot.kind()) {
            case BUTTON -> withButton(layout, slot.id(), defaultButton(layout.button(slot.id())));
            case AXIS_POSITIVE -> withAxis(layout, slot.id(), axis(layout, slot.id()).withPositive(FrequencyPair.EMPTY)
                    .withPositiveKey(layout.axis(slot.id()).defaultPositive()));
            case AXIS_NEGATIVE -> withAxis(layout, slot.id(), axis(layout, slot.id()).withNegative(FrequencyPair.EMPTY)
                    .withNegativeKey(layout.axis(slot.id()).defaultNegative()));
        };
    }

    /**
     * Takes away the default key of every slot that still has it when that key is one of {@code claimed}: the keys
     * that carried or imported slots now use (the carry rule of {@link ControlLayout#dropConflicting}).
     */
    public TransmitterBindings dropDefaultKeys(ControlLayout layout, Set<KeyRef> claimed, Set<String> exceptSlots) {
        TransmitterBindings result = this;
        for (ControlLayout.Slot slot : layout.slots()) {
            if (exceptSlots.contains(slot.ref())) {
                continue;
            }
            KeyRef current = result.key(layout, slot);
            if (current.equals(defaultKeyOf(layout, slot)) && ControlLayout.dropConflicting(current, claimed).isNone()) {
                result = result.withRawKey(layout, slot, KeyRef.NONE);
            }
        }
        return result;
    }

    public static KeyRef defaultKeyOf(ControlLayout layout, ControlLayout.Slot slot) {
        return switch (slot.kind()) {
            case BUTTON -> layout.button(slot.id()).defaultKey();
            case AXIS_POSITIVE -> layout.axis(slot.id()).defaultPositive();
            case AXIS_NEGATIVE -> layout.axis(slot.id()).defaultNegative();
        };
    }

    /**
     * These bindings carried to a higher tier: every command keeps its piece of the controller ({@link
     * ControlLayout#upgradedButton}), the keys the player chose go with it, and a slot that only had its default key
     * takes the new slot's default, unless a carried key already uses that one.
     */
    public TransmitterBindings upgraded(TransmitterTier from, TransmitterTier to) {
        ControlLayout source = ControlLayout.of(from);
        ControlLayout target = ControlLayout.of(to);
        TransmitterBindings result = EMPTY;
        Set<KeyRef> claimed = new HashSet<>();
        Set<String> custom = new HashSet<>();
        for (ControlLayout.Button button : source.buttons()) {
            String id = ControlLayout.upgradedButton(from, to, button.id());
            ButtonBinding binding = button(source, button.id());
            if (id == null) {
                continue;
            }
            boolean chosen = !binding.key().equals(button.defaultKey());
            KeyRef key = chosen ? binding.key() : target.button(id).defaultKey();
            if (chosen) {
                claimed.add(key);
                custom.add(id);
            }
            result = result.withButton(target, id, new ButtonBinding(binding.frequencies(), key, binding.toggle()));
        }
        for (ControlLayout.Axis axis : source.axes()) {
            String id = ControlLayout.upgradedAxis(from, to, axis.id());
            if (id == null) {
                continue;
            }
            AxisBinding binding = axis(source, axis.id());
            ControlLayout.Axis next = target.axis(id);
            KeyRef negative = binding.negativeKey().equals(axis.defaultNegative()) ? next.defaultNegative() : binding.negativeKey();
            KeyRef positive = binding.positiveKey().equals(axis.defaultPositive()) ? next.defaultPositive() : binding.positiveKey();
            if (!binding.negativeKey().equals(axis.defaultNegative())) {
                claimed.add(negative);
                custom.add(id + "-");
            }
            if (!binding.positiveKey().equals(axis.defaultPositive())) {
                claimed.add(positive);
                custom.add(id + "+");
            }
            result = result.withAxis(target, id, new AxisBinding(binding.positive(), binding.negative(),
                    binding.source(), negative, positive, binding.travel(), binding.sensitivity(), binding.deadZone(),
                    binding.springBack(), binding.springDelayMs()));
        }
        // A slot that kept a default key which a carried custom key already uses gives it up.
        return result.dropDefaultKeys(target, claimed, custom);
    }
}
