package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.ButtonBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.Travel;
import net.minecraft.world.item.ItemStack;

/**
 * The edits a player makes to a transmitter's bindings, applied to the stack. Each one answers whether it changed
 * anything, so the caller only syncs and releases what moved. They hold no menu, player or network: the server checks
 * those first ({@link TransmitterConfigService}), these only know the stack and its tier's layout.
 */
public final class TransmitterEdits {
    private TransmitterEdits() {
    }

    /** Puts {@code ghost} (a copy of count 1; empty clears) in item {@code part} of the slot's pair. */
    public static boolean setFrequency(ItemStack transmitter, String slotRef, int part, ItemStack ghost) {
        return edit(transmitter, slotRef, (layout, bindings, slot) -> {
            FrequencyPair pair = bindings.pair(layout, slot);
            return bindings.withPair(layout, slot, pair.with(part == 0 ? 0 : 1, ghost));
        });
    }

    public static boolean setKey(ItemStack transmitter, String slotRef, KeyRef key) {
        return edit(transmitter, slotRef, (layout, bindings, slot) -> bindings.withKey(layout, slot, key.sane()));
    }

    public static boolean toggle(ItemStack transmitter, String slotRef) {
        return edit(transmitter, slotRef, (layout, bindings, slot) -> {
            if (slot.isAxis()) {
                return bindings;
            }
            ButtonBinding binding = bindings.button(layout, slot.id());
            return bindings.withButton(layout, slot.id(), binding.withToggle(!binding.toggle()));
        });
    }

    public static boolean clear(ItemStack transmitter, String slotRef) {
        return edit(transmitter, slotRef, (layout, bindings, slot) -> bindings.clear(layout, slot));
    }

    public static boolean swap(ItemStack transmitter, String a, String b) {
        TransmitterBindings before = TransmitterBindings.of(transmitter);
        var tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null) {
            return false;
        }
        ControlLayout layout = ControlLayout.of(tier);
        var first = layout.slot(a);
        var second = layout.slot(b);
        if (first.isEmpty() || second.isEmpty() || first.equals(second)) {
            return false;
        }
        TransmitterBindings after = before.swap(layout, first.get(), second.get());
        return store(transmitter, before, after);
    }

    /** Changes how an axis behaves. Out of range numbers are brought into range; a trigger keeps a positive travel. */
    public static boolean setAxis(ItemStack transmitter, String axisId, int source, int gamepadAxis, int travel,
                                  int sensitivity, int deadZone, boolean springBack, int springDelayMs) {
        var tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null) {
            return false;
        }
        ControlLayout layout = ControlLayout.of(tier);
        ControlLayout.Axis axis = layout.axis(axisId);
        if (axis == null) {
            return false;
        }
        TransmitterBindings before = TransmitterBindings.of(transmitter);
        Travel wanted = axis.positiveOnly() ? Travel.POSITIVE : Travel.byOrdinal(travel);
        AxisBinding next = before.axis(layout, axisId).withSettings(AxisSource.of(source, gamepadAxis), wanted,
                sensitivity, deadZone, springBack, springDelayMs);
        return store(transmitter, before, before.withAxis(layout, axisId, next));
    }

    @FunctionalInterface
    private interface SlotEdit {
        TransmitterBindings apply(ControlLayout layout, TransmitterBindings bindings, ControlLayout.Slot slot);
    }

    private static boolean edit(ItemStack transmitter, String slotRef, SlotEdit edit) {
        var tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null) {
            return false;
        }
        ControlLayout layout = ControlLayout.of(tier);
        var slot = layout.slot(slotRef);
        if (slot.isEmpty()) {
            return false;
        }
        TransmitterBindings before = TransmitterBindings.of(transmitter);
        return store(transmitter, before, edit.apply(layout, before, slot.get()));
    }

    private static boolean store(ItemStack transmitter, TransmitterBindings before, TransmitterBindings after) {
        if (before.equals(after)) {
            return false;
        }
        TransmitterBindings.store(transmitter, after);
        return true;
    }
}
