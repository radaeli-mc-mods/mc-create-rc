package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.ButtonBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.ControlSignals;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import net.createmod.catnip.data.Couple;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Turns the input state a player's transmitter reports into frequencies, on the server, from the stack the player
 * wears: the client never says which frequency a button has. A button down sends 15 on its pair, up 0; an axis with
 * value {@code v} sends {@code max(v, 0)} on its positive pair and {@code max(-v, 0)} on its negative one (C4).
 *
 * <p>The strengths go to {@link RemoteSignalRouter} on {@code BUTTON} and {@code AXIS}, which carries them only while
 * the pilot's session is routed (see {@code PilotLink}): out of range there is no route and nothing arrives. Every
 * pair the player had a value on is sent again with 0 when it is no longer driven (a button released, a binding
 * edited), so no input is left behind. Two slots on the same pair send the stronger of the two.
 *
 * <p>Server thread only.
 */
public final class TransmitterSignals {
    /** Frequencies each player has a value on, per channel, to be zeroed when they stop being driven. */
    private static final Map<UUID, Set<Couple<Frequency>>> SENT_BUTTONS = new HashMap<>();
    private static final Map<UUID, Set<Couple<Frequency>>> SENT_AXES = new HashMap<>();

    private TransmitterSignals() {
    }

    /** Sends the state of {@code player}'s transmitter {@code stack} to the router. */
    public static void apply(MinecraftServer server, ServerPlayer player, ItemStack stack, long buttons, byte[] axes) {
        TransmitterTier tier = TransmitterBindings.tierOf(stack);
        if (tier == null) {
            return;
        }
        ControlLayout layout = ControlLayout.of(tier);
        TransmitterBindings bindings = TransmitterBindings.of(stack);
        Map<Couple<Frequency>, Integer> buttonStrengths = new LinkedHashMap<>();
        for (ControlLayout.Button button : layout.buttons()) {
            ButtonBinding binding = bindings.button(layout, button.id());
            if (!binding.frequencies().isEmpty()) {
                ControlSignals.merge(buttonStrengths, binding.frequencies().couple(),
                        ControlSignals.bit(buttons, button.index()) ? ControlSignals.MAX : 0);
            }
        }
        Map<Couple<Frequency>, Integer> axisStrengths = new LinkedHashMap<>();
        for (ControlLayout.Axis axis : layout.axes()) {
            AxisBinding binding = bindings.axis(layout, axis.id());
            int value = axis.index() < axes.length ? binding.travel().clamp(axes[axis.index()]) : 0;
            if (!binding.positive().isEmpty()) {
                ControlSignals.merge(axisStrengths, binding.positive().couple(), ControlSignals.positive(value));
            }
            if (!axis.positiveOnly() && !binding.negative().isEmpty()) {
                ControlSignals.merge(axisStrengths, binding.negative().couple(), ControlSignals.negative(value));
            }
        }
        send(server, player.getUUID(), RemoteSignalRouter.Channel.BUTTON, buttonStrengths, SENT_BUTTONS);
        send(server, player.getUUID(), RemoteSignalRouter.Channel.AXIS, axisStrengths, SENT_AXES);
    }

    /** Lets go of everything {@code player} was driving. */
    public static void release(MinecraftServer server, UUID player) {
        send(server, player, RemoteSignalRouter.Channel.BUTTON, Map.of(), SENT_BUTTONS);
        send(server, player, RemoteSignalRouter.Channel.AXIS, Map.of(), SENT_AXES);
        SENT_BUTTONS.remove(player);
        SENT_AXES.remove(player);
    }

    public static void clear() {
        SENT_BUTTONS.clear();
        SENT_AXES.clear();
    }

    private static void send(MinecraftServer server, UUID player, RemoteSignalRouter.Channel channel,
                             Map<Couple<Frequency>, Integer> strengths, Map<UUID, Set<Couple<Frequency>>> sent) {
        Set<Couple<Frequency>> before = sent.getOrDefault(player, Set.of());
        List<Couple<Frequency>> frequencies = new ArrayList<>(strengths.keySet());
        List<Integer> values = new ArrayList<>(strengths.values());
        for (Couple<Frequency> old : before) {
            if (!strengths.containsKey(old)) {
                frequencies.add(old);
                values.add(0);
            }
        }
        if (!frequencies.isEmpty()) {
            RemoteSignalRouter.INSTANCE.accept(server, player, channel, frequencies, values);
        }
        Set<Couple<Frequency>> now = new HashSet<>();
        strengths.forEach((frequency, strength) -> {
            if (strength > 0) {
                now.add(frequency);
            }
        });
        if (now.isEmpty()) {
            sent.remove(player);
        } else {
            sent.put(player, now);
        }
    }

    /** The pair a button sends, for tests and diagnostics. */
    public static FrequencyPair pairOf(ItemStack stack, String buttonId) {
        TransmitterTier tier = TransmitterBindings.tierOf(stack);
        return tier == null ? FrequencyPair.EMPTY
                : TransmitterBindings.of(stack).button(ControlLayout.of(tier), buttonId).frequencies();
    }
}
