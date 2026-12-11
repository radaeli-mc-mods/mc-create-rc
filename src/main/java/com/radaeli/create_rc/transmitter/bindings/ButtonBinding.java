package com.radaeli.create_rc.transmitter.bindings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What one button of the transmitter does: the frequency pair it sends while it is down, the key (or mouse button)
 * that presses it, and whether a press toggles it (the first press holds it down, the next lets go).
 */
public record ButtonBinding(FrequencyPair frequencies, KeyRef key, boolean toggle) {
    public static final Codec<ButtonBinding> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FrequencyPair.CODEC.optionalFieldOf("frequencies", FrequencyPair.EMPTY).forGetter(ButtonBinding::frequencies),
            KeyRefs.CODEC.optionalFieldOf("key", KeyRef.NONE).forGetter(ButtonBinding::key),
            Codec.BOOL.optionalFieldOf("toggle", false).forGetter(ButtonBinding::toggle)
    ).apply(instance, ButtonBinding::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ButtonBinding> STREAM_CODEC = StreamCodec.composite(
            FrequencyPair.STREAM_CODEC, ButtonBinding::frequencies,
            KeyRefs.STREAM_CODEC, ButtonBinding::key,
            ByteBufCodecs.BOOL, ButtonBinding::toggle,
            ButtonBinding::new);

    public ButtonBinding {
        key = key.sane();
    }

    public ButtonBinding withFrequencies(FrequencyPair frequencies) {
        return new ButtonBinding(frequencies, key, toggle);
    }

    public ButtonBinding withKey(KeyRef key) {
        return new ButtonBinding(frequencies, key, toggle);
    }

    public ButtonBinding withToggle(boolean toggle) {
        return new ButtonBinding(frequencies, key, toggle);
    }
}
