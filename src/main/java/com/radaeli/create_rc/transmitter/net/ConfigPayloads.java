package com.radaeli.create_rc.transmitter.net;

import com.radaeli.create_rc.labels.SignalCatalog;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.KeyRefs;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The payloads that configure a transmitter. There is no container menu: the server opens a configuration session
 * ({@code TransmitterConfigService}) for the transmitter at one place on the player, numbers it, and sends a
 * {@link View} that opens the screen. Every edit goes client to server carrying that number and is checked on the
 * server: the session must be the player's open one and its transmitter still where it was, of the same tier; a slot
 * that does not exist on the tier is ignored. The server answers each edit with a fresh {@link View}, so the screen
 * always shows the stack as the server has it.
 *
 * <p>A slot is the string of {@link com.radaeli.create_rc.transmitter.control.ControlLayout.Slot#ref}: a button id,
 * or {@code <axis>+} / {@code <axis>-} for the two directions of an axis (which also says which of the axis's two keys
 * a {@link SetKey} is about).
 *
 * <p>Learning a Redstone Link has no session: right-clicking a link with a transmitter in hand makes the server send
 * a {@link LearnOffer}, and the control the player picks comes back as a {@link Learn}.
 */
public final class ConfigPayloads {
    private ConfigPayloads() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, path);
    }

    /* Client to server. */

    /** The configure key: opens the configuration of the worn transmitter. */
    public record OpenConfig() implements CustomPacketPayload {
        public static final OpenConfig INSTANCE = new OpenConfig();
        public static final Type<OpenConfig> TYPE = new Type<>(id("transmitter_open_config"));
        public static final StreamCodec<ByteBuf, OpenConfig> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The screen closed: the session ends. */
    public record CloseConfig(int session) implements CustomPacketPayload {
        public static final Type<CloseConfig> TYPE = new Type<>(id("transmitter_close_config"));
        public static final StreamCodec<ByteBuf, CloseConfig> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CloseConfig::session,
                CloseConfig::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Puts {@code item} (stored as a copy of count 1, like a ghost slot) in item {@code part} (0 first, 1 second) of
     * the slot's pair; an empty stack clears that item.
     */
    public record SetFrequency(int session, String slot, int part, ItemStack item) implements CustomPacketPayload {
        public static final Type<SetFrequency> TYPE = new Type<>(id("transmitter_set_frequency"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetFrequency> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetFrequency::session,
                ByteBufCodecs.STRING_UTF8, SetFrequency::slot,
                ByteBufCodecs.VAR_INT, SetFrequency::part,
                ItemStack.OPTIONAL_STREAM_CODEC, SetFrequency::item,
                SetFrequency::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Sets the key of a slot ({@link KeyRef#NONE} to unbind it); a key drives one slot, so it leaves any other. */
    public record SetKey(int session, String slot, KeyRef key) implements CustomPacketPayload {
        public static final Type<SetKey> TYPE = new Type<>(id("transmitter_set_key"));
        public static final StreamCodec<ByteBuf, SetKey> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetKey::session,
                ByteBufCodecs.STRING_UTF8, SetKey::slot,
                KeyRefs.STREAM_CODEC, SetKey::key,
                SetKey::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Exchanges the frequency pairs of two slots, a button's with an axis direction's too. Keys stay put. */
    public record Swap(int session, String a, String b) implements CustomPacketPayload {
        public static final Type<Swap> TYPE = new Type<>(id("transmitter_swap"));
        public static final StreamCodec<ByteBuf, Swap> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Swap::session,
                ByteBufCodecs.STRING_UTF8, Swap::a,
                ByteBufCodecs.STRING_UTF8, Swap::b,
                Swap::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Sets how an axis behaves.
     *
     * @param axis        the axis id, without a direction
     * @param source      the ordinal of {@code AxisSource.Kind}
     * @param gamepadAxis the GLFW gamepad axis (0 to 5) for the gamepad source
     * @param travel      the ordinal of {@code Travel}
     * @param sensitivity 1 to 10
     * @param deadZone    0 to 10
     */
    public record SetAxis(int session, String axis, int source, int gamepadAxis, int travel, int sensitivity,
                          int deadZone, boolean springBack, int springDelayMs) implements CustomPacketPayload {
        public static final Type<SetAxis> TYPE = new Type<>(id("transmitter_set_axis"));
        public static final StreamCodec<ByteBuf, SetAxis> STREAM_CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.session);
                    ByteBufCodecs.STRING_UTF8.encode(buffer, payload.axis);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.source);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.gamepadAxis);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.travel);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.sensitivity);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.deadZone);
                    buffer.writeBoolean(payload.springBack);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.springDelayMs);
                },
                buffer -> new SetAxis(ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.STRING_UTF8.decode(buffer),
                        ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
                        ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
                        ByteBufCodecs.VAR_INT.decode(buffer), buffer.readBoolean(), ByteBufCodecs.VAR_INT.decode(buffer)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Flips whether a button toggles (a press holds it down, the next lets go). Buttons only. */
    public record ToggleButton(int session, String slot) implements CustomPacketPayload {
        public static final Type<ToggleButton> TYPE = new Type<>(id("transmitter_toggle_button"));
        public static final StreamCodec<ByteBuf, ToggleButton> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ToggleButton::session,
                ByteBufCodecs.STRING_UTF8, ToggleButton::slot,
                ToggleButton::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Empties a slot: its pair, its toggle, and its key back to the default (for a direction, only that direction's). */
    public record Clear(int session, String slot) implements CustomPacketPayload {
        public static final Type<Clear> TYPE = new Type<>(id("transmitter_clear"));
        public static final StreamCodec<ByteBuf, Clear> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Clear::session,
                ByteBufCodecs.STRING_UTF8, Clear::slot,
                Clear::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Fills the free buttons with the pairs of the listening receivers on the bound RCU's sublevel (C8). */
    public record Discover(int session) implements CustomPacketPayload {
        public static final Type<Discover> TYPE = new Type<>(id("transmitter_discover"));
        public static final StreamCodec<ByteBuf, Discover> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Discover::session,
                Discover::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Asks for the signals that can be picked, answered with {@link Signals}. */
    public record RequestSignals(int session) implements CustomPacketPayload {
        public static final Type<RequestSignals> TYPE = new Type<>(id("transmitter_request_signals"));
        public static final StreamCodec<ByteBuf, RequestSignals> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, RequestSignals::session,
                RequestSignals::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Imports the controller in the player's own inventory slot {@code inventorySlot} (0 to 35: the hotbar, then the
     * main inventory). The original stays where it is, unchanged.
     */
    public record Import(int session, int inventorySlot) implements CustomPacketPayload {
        public static final Type<Import> TYPE = new Type<>(id("transmitter_import"));
        public static final StreamCodec<ByteBuf, Import> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Import::session,
                ByteBufCodecs.VAR_INT, Import::inventorySlot,
                Import::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * The control the player picked for the Redstone Link at {@code link} on the choosing screen: {@code slot} is a
     * button or a direction of an axis of the transmitter in the hand {@code mainHand} says. The server reads the
     * link's frequency pair itself.
     */
    public record Learn(BlockPos link, boolean mainHand, String slot) implements CustomPacketPayload {
        public static final Type<Learn> TYPE = new Type<>(id("transmitter_learn"));
        public static final StreamCodec<ByteBuf, Learn> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Learn::link,
                ByteBufCodecs.BOOL, Learn::mainHand,
                ByteBufCodecs.STRING_UTF8, Learn::slot,
                Learn::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /* Server to client. */

    /**
     * The configuration as the server has it: the transmitter's tier (ordinal) and bindings. With {@code open} it
     * opens the configuration screen for {@code session}; without, it refreshes the screen if that session's is open.
     */
    public record View(int session, int tier, TransmitterBindings bindings, boolean open)
            implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(id("transmitter_config_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, View> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, View::session,
                ByteBufCodecs.VAR_INT, View::tier,
                TransmitterBindings.STREAM_CODEC, View::bindings,
                ByteBufCodecs.BOOL, View::open,
                View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Opens the choosing screen: the Redstone Link at {@code link} sends {@code pair}, and the transmitter in the hand
     * {@code mainHand} says (of {@code tier}, an ordinal) has {@code bindings}.
     */
    public record LearnOffer(BlockPos link, boolean mainHand, int tier, FrequencyPair pair,
                             TransmitterBindings bindings) implements CustomPacketPayload {
        public static final Type<LearnOffer> TYPE = new Type<>(id("transmitter_learn_offer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LearnOffer> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, LearnOffer::link,
                ByteBufCodecs.BOOL, LearnOffer::mainHand,
                ByteBufCodecs.VAR_INT, LearnOffer::tier,
                FrequencyPair.STREAM_CODEC, LearnOffer::pair,
                TransmitterBindings.STREAM_CODEC, LearnOffer::bindings,
                LearnOffer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * A command of an import that did not fit: where it was in the original ({@code source}: {@code linked.<n>},
     * {@code tweaked.button.<n>}, {@code tweaked.axis.<n>} or {@code typewriter}), its key (the Typewriter's), and the
     * pair it would have sent.
     */
    public record LeftOut(String source, KeyRef key, FrequencyPair pair) {
        public static final StreamCodec<RegistryFriendlyByteBuf, LeftOut> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, LeftOut::source,
                KeyRefs.STREAM_CODEC, LeftOut::key,
                FrequencyPair.STREAM_CODEC, LeftOut::pair,
                LeftOut::new);
    }

    /**
     * What an import did: the original's kind (the ordinal of {@code ImportSources.Kind}), how many commands were
     * copied, and the ones that were left out. {@code session} is -1 for an import with no screen (a placed Typewriter).
     */
    public record ImportReport(int session, int origin, int imported, List<LeftOut> leftOut)
            implements CustomPacketPayload {
        public static final Type<ImportReport> TYPE = new Type<>(id("transmitter_import_report"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ImportReport> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ImportReport::session,
                ByteBufCodecs.VAR_INT, ImportReport::origin,
                ByteBufCodecs.VAR_INT, ImportReport::imported,
                LeftOut.STREAM_CODEC.apply(ByteBufCodecs.list(512)), ImportReport::leftOut,
                ImportReport::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * A signal to pick from: its label, or empty, how many links have it, and whether one of them is on the vehicle the
     * transmitter is bound to.
     */
    public record SignalEntry(FrequencyPair pair, String label, List<String> blocks, int links, boolean aboard) {
        public static final StreamCodec<RegistryFriendlyByteBuf, SignalEntry> STREAM_CODEC = StreamCodec.composite(
                FrequencyPair.STREAM_CODEC, SignalEntry::pair,
                ByteBufCodecs.STRING_UTF8, SignalEntry::label,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(SignalCatalog.MAX_BLOCKS)), SignalEntry::blocks,
                ByteBufCodecs.VAR_INT, SignalEntry::links,
                ByteBufCodecs.BOOL, SignalEntry::aboard,
                SignalEntry::new);
    }

    /** The signals that can be picked, the labelled ones first and by label. */
    public record Signals(int session, List<SignalEntry> signals) implements CustomPacketPayload {
        /** Most signals sent at once. */
        public static final int MAX = 512;
        public static final Type<Signals> TYPE = new Type<>(id("transmitter_signals"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Signals> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Signals::session,
                SignalEntry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX)), Signals::signals,
                Signals::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What a discovery did: pairs found, put on free buttons, skipped because already bound, and left over. */
    public record DiscoveryResult(int session, int found, int added, int alreadyBound, int notFit)
            implements CustomPacketPayload {
        public static final Type<DiscoveryResult> TYPE = new Type<>(id("transmitter_discovery_result"));
        public static final StreamCodec<ByteBuf, DiscoveryResult> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DiscoveryResult::session,
                ByteBufCodecs.VAR_INT, DiscoveryResult::found,
                ByteBufCodecs.VAR_INT, DiscoveryResult::added,
                ByteBufCodecs.VAR_INT, DiscoveryResult::alreadyBound,
                ByteBufCodecs.VAR_INT, DiscoveryResult::notFit,
                DiscoveryResult::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
