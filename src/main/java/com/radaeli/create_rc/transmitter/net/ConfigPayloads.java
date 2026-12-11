package com.radaeli.create_rc.transmitter.net;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.KeyRefs;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * The payloads that configure a transmitter. Every edit goes client to server and is checked on the server against the
 * menu the player has open: {@code containerId} must be the open
 * {@link com.radaeli.create_rc.transmitter.menu.TransmitterConfigMenu}'s, and a slot that does not exist on the
 * transmitter's tier is ignored. A slot is the string of {@link com.radaeli.create_rc.transmitter.control.ControlLayout.Slot#ref}:
 * a button id, or {@code <axis>+} / {@code <axis>-} for the two directions of an axis (which also says which of the
 * axis's two keys a {@link SetKey} is about). The server answers with an action-bar message, and with
 * {@link ImportReport} and {@link DiscoveryResult} where there is something to show.
 */
public final class ConfigPayloads {
    private ConfigPayloads() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, path);
    }

    /** The configure key: opens the menu of the worn transmitter. */
    public record OpenConfig() implements CustomPacketPayload {
        public static final OpenConfig INSTANCE = new OpenConfig();
        public static final Type<OpenConfig> TYPE = new Type<>(id("transmitter_open_config"));
        public static final StreamCodec<ByteBuf, OpenConfig> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Puts a copy (count 1) of the stack on the player's cursor in item {@code part} (0 first, 1 second) of the
     * slot's pair, like a ghost slot; with {@code clear}, or an empty cursor, it empties that item instead.
     */
    public record SetFrequency(int containerId, String slot, int part, boolean clear) implements CustomPacketPayload {
        public static final Type<SetFrequency> TYPE = new Type<>(id("transmitter_set_frequency"));
        public static final StreamCodec<ByteBuf, SetFrequency> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetFrequency::containerId,
                ByteBufCodecs.STRING_UTF8, SetFrequency::slot,
                ByteBufCodecs.VAR_INT, SetFrequency::part,
                ByteBufCodecs.BOOL, SetFrequency::clear,
                SetFrequency::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Sets the key of a slot ({@link KeyRef#NONE} to unbind it); a key drives one slot, so it leaves any other. */
    public record SetKey(int containerId, String slot, KeyRef key) implements CustomPacketPayload {
        public static final Type<SetKey> TYPE = new Type<>(id("transmitter_set_key"));
        public static final StreamCodec<ByteBuf, SetKey> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetKey::containerId,
                ByteBufCodecs.STRING_UTF8, SetKey::slot,
                KeyRefs.STREAM_CODEC, SetKey::key,
                SetKey::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Exchanges the frequency pairs of two slots, a button's with an axis direction's too. Keys stay put. */
    public record Swap(int containerId, String a, String b) implements CustomPacketPayload {
        public static final Type<Swap> TYPE = new Type<>(id("transmitter_swap"));
        public static final StreamCodec<ByteBuf, Swap> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Swap::containerId,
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
    public record SetAxis(int containerId, String axis, int source, int gamepadAxis, int travel, int sensitivity,
                          int deadZone, boolean springBack, int springDelayMs) implements CustomPacketPayload {
        public static final Type<SetAxis> TYPE = new Type<>(id("transmitter_set_axis"));
        public static final StreamCodec<ByteBuf, SetAxis> STREAM_CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeInt(payload.containerId);
                    ByteBufCodecs.STRING_UTF8.encode(buffer, payload.axis);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.source);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.gamepadAxis);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.travel);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.sensitivity);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.deadZone);
                    buffer.writeBoolean(payload.springBack);
                    ByteBufCodecs.VAR_INT.encode(buffer, payload.springDelayMs);
                },
                buffer -> new SetAxis(buffer.readInt(), ByteBufCodecs.STRING_UTF8.decode(buffer),
                        ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
                        ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
                        ByteBufCodecs.VAR_INT.decode(buffer), buffer.readBoolean(), ByteBufCodecs.VAR_INT.decode(buffer)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Flips whether a button toggles (a press holds it down, the next lets go). Buttons only. */
    public record ToggleButton(int containerId, String slot) implements CustomPacketPayload {
        public static final Type<ToggleButton> TYPE = new Type<>(id("transmitter_toggle_button"));
        public static final StreamCodec<ByteBuf, ToggleButton> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ToggleButton::containerId,
                ByteBufCodecs.STRING_UTF8, ToggleButton::slot,
                ToggleButton::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Empties a slot: its pair, its toggle, and its key back to the default (for a direction, only that direction's). */
    public record Clear(int containerId, String slot) implements CustomPacketPayload {
        public static final Type<Clear> TYPE = new Type<>(id("transmitter_clear"));
        public static final StreamCodec<ByteBuf, Clear> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Clear::containerId,
                ByteBufCodecs.STRING_UTF8, Clear::slot,
                Clear::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Fills the free buttons with the pairs of the listening receivers on the bound RCU's sublevel (C8). */
    public record Discover(int containerId) implements CustomPacketPayload {
        public static final Type<Discover> TYPE = new Type<>(id("transmitter_discover"));
        public static final StreamCodec<ByteBuf, Discover> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Discover::containerId,
                Discover::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The client enters or leaves learn mode (C9); the server only accepts {@link Learn} while it is on. */
    public record LearnMode(boolean active) implements CustomPacketPayload {
        public static final Type<LearnMode> TYPE = new Type<>(id("transmitter_learn_mode"));
        public static final StreamCodec<ByteBuf, LearnMode> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, LearnMode::active,
                LearnMode::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Learn mode: the player right-clicked the Redstone Link at {@code link} and then pressed a button or pushed an
     * axis past half its travel; {@code slot} is that button, or that direction of the axis. The server reads the
     * link's frequency pair itself.
     */
    public record Learn(BlockPos link, String slot) implements CustomPacketPayload {
        public static final Type<Learn> TYPE = new Type<>(id("transmitter_learn"));
        public static final StreamCodec<ByteBuf, Learn> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Learn::link,
                ByteBufCodecs.STRING_UTF8, Learn::slot,
                Learn::new);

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
     * copied, and the ones that were left out.
     */
    public record ImportReport(int containerId, int origin, int imported, List<LeftOut> leftOut)
            implements CustomPacketPayload {
        public static final Type<ImportReport> TYPE = new Type<>(id("transmitter_import_report"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ImportReport> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ImportReport::containerId,
                ByteBufCodecs.VAR_INT, ImportReport::origin,
                ByteBufCodecs.VAR_INT, ImportReport::imported,
                LeftOut.STREAM_CODEC.apply(ByteBufCodecs.list(512)), ImportReport::leftOut,
                ImportReport::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What a discovery did: pairs found, put on free buttons, skipped because already bound, and left over. */
    public record DiscoveryResult(int containerId, int found, int added, int alreadyBound, int notFit)
            implements CustomPacketPayload {
        public static final Type<DiscoveryResult> TYPE = new Type<>(id("transmitter_discovery_result"));
        public static final StreamCodec<ByteBuf, DiscoveryResult> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DiscoveryResult::containerId,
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
