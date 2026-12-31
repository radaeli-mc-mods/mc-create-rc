package com.radaeli.create_rc.labels;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The two payloads of the Label Gun. */
public final class LabelPayloads {
    private LabelPayloads() {
    }

    /** Server to client: opens the dialog for the link at {@code link}, tuned to {@code pair} and labelled {@code label}. */
    public record Offer(BlockPos link, FrequencyPair pair, String label) implements CustomPacketPayload {
        public static final Type<Offer> TYPE = new Type<>(id("label_offer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Offer> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Offer::link,
                FrequencyPair.STREAM_CODEC, Offer::pair,
                ByteBufCodecs.STRING_UTF8, Offer::label,
                Offer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: writes {@code label} on the link at {@code link}; empty takes the label off. */
    public record SetLabel(BlockPos link, String label) implements CustomPacketPayload {
        public static final Type<SetLabel> TYPE = new Type<>(id("label_set"));
        public static final StreamCodec<ByteBuf, SetLabel> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, SetLabel::link,
                ByteBufCodecs.stringUtf8(SignalLabel.MAX_LENGTH), SetLabel::label,
                SetLabel::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, path);
    }
}
