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

/** The payloads of the worn transmitter: its interaction key, its motions, and its sticks. */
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
     * Both ways: the sticks of a transmitter in use ({@link com.radaeli.create_rc.transmitter.StickInput#pack}).
     * From the client only when they change, its own player id ignored; from the server to the clients that see
     * the player, so the sticks and thumbs move for them too.
     */
    public record Sticks(UUID player, byte state) implements CustomPacketPayload {
        public static final Type<Sticks> TYPE = new Type<>(id("transmitter_sticks"));
        public static final StreamCodec<ByteBuf, Sticks> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Sticks::player,
                ByteBufCodecs.BYTE, Sticks::state,
                Sticks::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
