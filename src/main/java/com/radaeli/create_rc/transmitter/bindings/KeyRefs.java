package com.radaeli.create_rc.transmitter.bindings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Codecs of {@link KeyRef}, kept apart so the record itself stays free of Minecraft's serialization classes. */
public final class KeyRefs {
    public static final Codec<KeyRef> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("type", KeyRef.KEYSYM).forGetter(KeyRef::type),
            Codec.INT.fieldOf("code").forGetter(KeyRef::code)
    ).apply(instance, (type, code) -> new KeyRef(type, code).sane()));

    public static final StreamCodec<ByteBuf, KeyRef> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, KeyRef::type,
            ByteBufCodecs.INT, KeyRef::code,
            (type, code) -> new KeyRef(type, code).sane());

    private KeyRefs() {
    }
}
