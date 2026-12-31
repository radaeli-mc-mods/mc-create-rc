package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.labels.SignalSurvey;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterSignals;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.menu.StackLocator;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The server side of configuring a transmitter. There is no container menu: opening the configuration starts a session
 * for the transmitter at one place on the player ({@link StackLocator}), numbered so that payloads of a screen that has
 * already closed are told apart, and sends the client a {@link ConfigPayloads.View} with the bindings. Every edit
 * payload is checked against the player's open session: the number must match and the transmitter must still be at
 * that place, of the same tier; anything else is ignored and a session whose transmitter has gone ends. The edit is
 * applied to that stack in place, and the client gets a fresh view after every edit, changed or not, so the screen
 * always shows what the server has. After an edit the player's held inputs are let go, since the pair a button sent may
 * have changed under it.
 *
 * <p>Editing the stack where it is (and not a copy kept by a menu) is what makes the change stick: with no menu open
 * the player's inventory menu, Curios and the equipment slots sync the stack the usual way.
 */
public final class TransmitterConfigService {
    /** A player's open configuration. */
    public record Session(int id, StackLocator where, TransmitterTier tier) {
    }

    private static final Map<UUID, Session> OPEN = new HashMap<>();
    private static int nextId = 1;

    private TransmitterConfigService() {
    }

    /** Opens the configuration of the transmitter at {@code where}; false when there is none there. */
    public static boolean open(ServerPlayer player, StackLocator where) {
        ItemStack stack = where.resolve(player);
        if (!(stack.getItem() instanceof TransmitterItem item)) {
            return false;
        }
        Session session = new Session(nextId++, where, item.tier());
        OPEN.put(player.getUUID(), session);
        send(player, session, stack, true);
        return true;
    }

    /** The configure key: the worn transmitter's configuration. */
    public static void openWorn(ServerPlayer player) {
        if (!open(player, StackLocator.WORN)) {
            player.displayClientMessage(Component.translatable("message.create_rc.transmitter.not_worn"), true);
        }
    }

    /** The screen of {@code session} closed. */
    public static void close(ServerPlayer player, int session) {
        Session open = OPEN.get(player.getUUID());
        if (open != null && open.id() == session) {
            OPEN.remove(player.getUUID());
        }
    }

    /** The player's open session, for tests; or {@code null}. */
    @Nullable
    public static Session sessionOf(UUID player) {
        return OPEN.get(player);
    }

    /**
     * The transmitter of the player's session {@code session}, or {@link ItemStack#EMPTY} when that is not the open
     * session or its transmitter is no longer where it was (which ends the session).
     */
    public static ItemStack stackOf(ServerPlayer player, int session) {
        Session open = OPEN.get(player.getUUID());
        if (open == null || open.id() != session) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = open.where().resolve(player);
        if (stack.getItem() instanceof TransmitterItem item && item.tier() == open.tier()) {
            return stack;
        }
        OPEN.remove(player.getUUID());
        return ItemStack.EMPTY;
    }

    public static void forget(UUID player) {
        OPEN.remove(player);
    }

    public static void clear() {
        OPEN.clear();
    }

    private static void send(ServerPlayer player, Session session, ItemStack stack, boolean open) {
        PacketDistributor.sendToPlayer(player, new ConfigPayloads.View(session.id(), session.tier().ordinal(),
                TransmitterBindings.of(stack), open));
    }

    private static void edit(ServerPlayer player, int session, Predicate<ItemStack> change) {
        ItemStack stack = stackOf(player, session);
        if (stack.isEmpty()) {
            return;
        }
        if (change.test(stack)) {
            TransmitterSignals.release(player.server, player.getUUID());
        }
        send(player, OPEN.get(player.getUUID()), stack, false);
    }

    public static void setFrequency(ServerPlayer player, ConfigPayloads.SetFrequency payload) {
        // The item is only a reference (a ghost, as in the Linked Controller's slots): nothing leaves the inventory.
        ItemStack ghost = payload.item().isEmpty() ? ItemStack.EMPTY : payload.item().copyWithCount(1);
        edit(player, payload.session(), stack -> TransmitterEdits.setFrequency(stack, payload.slot(), payload.part(), ghost));
    }

    public static void setKey(ServerPlayer player, ConfigPayloads.SetKey payload) {
        edit(player, payload.session(), stack -> TransmitterEdits.setKey(stack, payload.slot(), payload.key()));
    }

    public static void swap(ServerPlayer player, ConfigPayloads.Swap payload) {
        edit(player, payload.session(), stack -> TransmitterEdits.swap(stack, payload.a(), payload.b()));
    }

    public static void setAxis(ServerPlayer player, ConfigPayloads.SetAxis payload) {
        edit(player, payload.session(), stack -> TransmitterEdits.setAxis(stack, payload.axis(), payload.source(),
                payload.gamepadAxis(), payload.travel(), payload.sensitivity(), payload.deadZone(),
                payload.springBack(), payload.springDelayMs()));
    }

    public static void toggle(ServerPlayer player, ConfigPayloads.ToggleButton payload) {
        edit(player, payload.session(), stack -> TransmitterEdits.toggle(stack, payload.slot()));
    }

    public static void clear(ServerPlayer player, ConfigPayloads.Clear payload) {
        edit(player, payload.session(), stack -> TransmitterEdits.clear(stack, payload.slot()));
    }

    public static void discover(ServerPlayer player, ConfigPayloads.Discover payload) {
        edit(player, payload.session(), stack -> {
            TransmitterDiscovery.run(player, payload.session(), stack);
            return true;
        });
    }

    /** Answers with the signals of the bound vehicle and of the links near the player. */
    public static void sendSignals(ServerPlayer player, ConfigPayloads.RequestSignals payload) {
        ItemStack stack = stackOf(player, payload.session());
        if (stack.isEmpty()) {
            return;
        }
        List<ConfigPayloads.SignalEntry> signals = SignalSurvey
                .around(player, RcuRegistry.resolve(player.server, PairableItems.boundRcu(stack))).stream()
                .limit(ConfigPayloads.Signals.MAX)
                .map(entry -> new ConfigPayloads.SignalEntry(entry.signal(), entry.label(), entry.blocks(), entry.links(), entry.aboard()))
                .toList();
        PacketDistributor.sendToPlayer(player, new ConfigPayloads.Signals(payload.session(), signals));
    }

    /** Imports the controller in the player's inventory slot the payload names; the original is not touched. */
    public static void importFrom(ServerPlayer player, ConfigPayloads.Import payload) {
        int slot = payload.inventorySlot();
        if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) {
            return;
        }
        ItemStack original = player.getInventory().getItem(slot);
        edit(player, payload.session(), stack -> ImportSources.isImportable(original, TransmitterBindings.tierOf(stack))
                && TransmitterImport.run(player, payload.session(), stack, original));
    }
}
