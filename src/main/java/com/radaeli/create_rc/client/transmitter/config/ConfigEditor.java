package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterPoses;
import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.ruilib.ui.Toast;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What the parts of the configuration screen share: the transmitter as the server last described it, what the player
 * has picked, and the requests. Nothing here changes the bindings by itself; every request is answered with a fresh
 * view of the stack ({@link #receive}).
 */
final class ConfigEditor {
    final int session;
    final TransmitterTier tier;
    final ControlLayout layout;
    private final Consumer<Toast> toasts;
    /** Redraws the screen from here after what is picked changed. */
    private final Runnable changed;

    private TransmitterBindings bindings;
    /** The slot whose details show and which a shift-click fills. */
    private String selected;
    /** The slot whose key is being captured. */
    @Nullable
    private String capturing;
    /** The slot whose signal waits for the other one to be picked. */
    @Nullable
    private String swapping;
    /** The slot a signal is being picked for, from the request until the list closes. */
    @Nullable
    private String picking;
    /** Slots the last search filled and the player has not touched since. */
    private final Set<String> fresh = new HashSet<>();
    /** The bindings when the search was asked for, until the next change. */
    @Nullable
    private TransmitterBindings beforeSearch;

    ConfigEditor(ConfigPayloads.View view, Consumer<Toast> toasts, Runnable changed) {
        TransmitterTier[] tiers = TransmitterTier.values();
        this.session = view.session();
        this.tier = tiers[Math.max(0, Math.min(tiers.length - 1, view.tier()))];
        this.layout = ControlLayout.of(tier);
        this.bindings = view.bindings();
        this.toasts = toasts;
        this.changed = changed;
        this.selected = layout.slots().get(0).ref();
    }

    /* The transmitter. */

    /** Takes the transmitter as it is now; after a search, returns the first slot it filled and marks them all as new. */
    @Nullable
    String receive(TransmitterBindings next) {
        String first = null;
        if (beforeSearch != null) {
            for (ControlLayout.Slot slot : layout.slots()) {
                if (beforeSearch.pair(layout, slot).isEmpty() && !next.pair(layout, slot).isEmpty()) {
                    fresh.add(slot.ref());
                    first = first == null ? slot.ref() : first;
                }
            }
            beforeSearch = null;
        }
        bindings = next;
        return first;
    }

    TransmitterBindings bindings() {
        return bindings;
    }

    FrequencyPair pair(ControlLayout.Slot slot) {
        return bindings.pair(layout, slot);
    }

    KeyRef key(ControlLayout.Slot slot) {
        return bindings.key(layout, slot);
    }

    AxisBinding axis(String id) {
        return bindings.axis(layout, id);
    }

    /** What moves the slot's axis in place of keys, or {@code null}. */
    @Nullable
    AxisSource sourceOf(ControlLayout.Slot slot) {
        if (!slot.isAxis()) {
            return null;
        }
        AxisSource source = axis(slot.id()).source();
        return source.kind() == AxisSource.Kind.KEYS ? null : source;
    }

    /** Whether the control is held right now on the worn transmitter. */
    boolean isHeld(ControlLayout.Slot slot) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        float value = slot.isAxis() ? TransmitterPoses.axis(player.getUUID(), slot.id())
                : TransmitterPoses.press(player.getUUID(), slot.id());
        return switch (slot.kind()) {
            case BUTTON, AXIS_POSITIVE -> value > 0.5F;
            case AXIS_NEGATIVE -> value < -0.5F;
        };
    }

    /* What the player is doing. */

    String selected() {
        return selected;
    }

    void select(String ref) {
        selected = ref;
        changed.run();
    }

    boolean isFresh(ControlLayout.Slot slot) {
        return fresh.contains(slot.ref());
    }

    @Nullable
    String capturing() {
        return capturing;
    }

    void capture(@Nullable String ref) {
        capturing = ref;
        swapping = null;
    }

    @Nullable
    String swapping() {
        return swapping;
    }

    void startSwap(@Nullable String ref) {
        swapping = ref;
        capturing = null;
        changed.run();
    }

    /* Requests. */

    void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    /** A request that changes {@code refs}: they are no longer news, and a later view is no longer the search's. */
    private void change(CustomPacketPayload payload, String... refs) {
        beforeSearch = null;
        fresh.removeAll(Set.of(refs));
        send(payload);
    }

    void setFrequency(ControlLayout.Slot slot, ItemStack first, ItemStack second) {
        FrequencyPair pair = pair(slot);
        if (!ItemStack.isSameItemSameComponents(pair.first(), first)) {
            change(new ConfigPayloads.SetFrequency(session, slot.ref(), 0, first), slot.ref());
        }
        if (!ItemStack.isSameItemSameComponents(pair.second(), second)) {
            change(new ConfigPayloads.SetFrequency(session, slot.ref(), 1, second), slot.ref());
        }
    }

    /** Asks for the signals around; the screen lists them when they arrive ({@link #picking}). */
    void pickSignal(ControlLayout.Slot slot) {
        capturing = null;
        swapping = null;
        picking = slot.ref();
        send(new ConfigPayloads.RequestSignals(session));
    }

    /** The slot the asked signals are for, once: a late answer opens nothing. */
    @Nullable
    ControlLayout.Slot takePicking() {
        String ref = picking;
        picking = null;
        return ref == null ? null : layout.slot(ref).orElse(null);
    }

    void clearSignal(ControlLayout.Slot slot) {
        setFrequency(slot, ItemStack.EMPTY, ItemStack.EMPTY);
    }

    /** Exchanges two signals; onto an empty slot that is a move. */
    void swap(String from, String to) {
        swapping = null;
        if (from.equals(to)) {
            changed.run();
            return;
        }
        change(new ConfigPayloads.Swap(session, from, to), from, to);
        select(to);
        click();
    }

    /** Gives a key to a slot, and says so when another slot loses it. */
    void setKey(ControlLayout.Slot slot, KeyRef key) {
        capturing = null;
        if (!key.isNone()) {
            for (ControlLayout.Slot other : layout.slots()) {
                if (!other.equals(slot) && key.equals(key(other))) {
                    toasts.accept(Toast.warning(Component.translatable("gui.create_rc.transmitter.key.taken",
                            TransmitterUi.keyName(key), TransmitterUi.slotName(slot), TransmitterUi.slotName(other))));
                    break;
                }
            }
        }
        send(new ConfigPayloads.SetKey(session, slot.ref(), key));
    }

    void toggle(ControlLayout.Slot slot) {
        send(new ConfigPayloads.ToggleButton(session, slot.ref()));
    }

    void setAxis(String id, AxisBinding axis) {
        send(new ConfigPayloads.SetAxis(session, id, axis.source().kind().ordinal(), axis.source().gamepadAxis(),
                axis.travel().ordinal(), axis.sensitivity(), axis.deadZone(), axis.springBack(), axis.springDelayMs()));
    }

    void search() {
        fresh.clear();
        beforeSearch = bindings;
        send(new ConfigPayloads.Discover(session));
    }

    void copyFrom(int inventorySlot) {
        change(new ConfigPayloads.Import(session, inventorySlot));
    }

    static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }
}
