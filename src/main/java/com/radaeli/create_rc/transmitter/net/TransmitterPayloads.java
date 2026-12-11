package com.radaeli.create_rc.transmitter.net;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** The payloads of the worn transmitter: its interaction key, its motions, and its input. */
public final class TransmitterPayloads {
    private TransmitterPayloads() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, path);
    }

    /** Client to server: the interaction key was pressed. The server decides whether the transmitter comes up. */
    public record Toggle() implements CustomPacketPayload {
        public static final Toggle INSTANCE = new Toggle();
        public static final Type<Toggle> TYPE = new Type<>(id("transmitter_toggle"));
        public static final StreamCodec<ByteBuf, Toggle> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server to every client that sees {@code player}, the player included: the transmitter moves, or already is
     * somewhere when the player comes into sight.
     *
     * @param rightHand for {@link TransmitterMotion#EQUIP}, whether the right hand held the item
     */
    public record Pose(UUID player, TransmitterMotion motion, boolean rightHand) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(id("transmitter_pose"));
        public static final StreamCodec<ByteBuf, Pose> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Pose::player,
                ByteBufCodecs.idMapper(i -> TransmitterMotion.values()[i], TransmitterMotion::ordinal), Pose::motion,
                ByteBufCodecs.BOOL, Pose::rightHand,
                Pose::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Both ways: the input of a transmitter in use. {@code buttons} has one bit per button of the tier's
     * {@link com.radaeli.create_rc.transmitter.control.ControlLayout} (the keypad included, 62 in all on the T3) and
     * {@code axes} one signed value from -15 to 15 per axis of the tier, in the layout's order; an empty array means
     * every axis centred. From the client when it changes and, while a button or axis is held, every
     * {@link #REFRESH_TICKS} ticks (the server lets an input expire if it stops hearing it), its own player id
     * ignored; from the server to the clients that see the player, so the sticks, switches and keys of the drawn
     * controller move for them too. The server never reads a frequency from it.
     */
    public record Input(UUID player, long buttons, byte[] axes) implements CustomPacketPayload {
        /** Ticks between two sends of a held input; well inside {@code RemoteInputBook.TIMEOUT_TICKS} (30). */
        public static final int REFRESH_TICKS = 10;
        public static final Type<Input> TYPE = new Type<>(id("transmitter_input"));
        public static final StreamCodec<ByteBuf, Input> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Input::player,
                ByteBufCodecs.VAR_LONG, Input::buttons,
                ByteBufCodecs.byteArray(8), Input::axes,
                Input::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
