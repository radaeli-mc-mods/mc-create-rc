package com.radaeli.create_rc.transmitter.bindings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.Travel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What one axis of the transmitter does (C4): a frequency pair for each direction (the strength on each is the
 * value in that direction), where the value comes from, the two keys when it comes from the keyboard, and how it
 * behaves: its travel, sensitivity, dead zone and spring-back. A trigger has only a positive pair and key.
 *
 * @param sensitivity   1 to 10; the stepping speed of keys, the gain of a gamepad, the pixels per step of the mouse
 * @param deadZone      0 to 10; for the mouse and the gamepad
 * @param springDelayMs how long a released axis waits before it returns to 0
 */
public record AxisBinding(FrequencyPair positive, FrequencyPair negative, AxisSource source, KeyRef negativeKey,
                          KeyRef positiveKey, Travel travel, int sensitivity, int deadZone, boolean springBack,
                          int springDelayMs) {
    private static final Codec<AxisSource> SOURCE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("kind").forGetter(source -> source.kind().ordinal()),
            Codec.INT.optionalFieldOf("axis", 0).forGetter(AxisSource::gamepadAxis)
    ).apply(instance, AxisSource::of));

    private static final StreamCodec<RegistryFriendlyByteBuf, AxisSource> SOURCE_STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, source -> source.kind().ordinal(),
            ByteBufCodecs.VAR_INT, AxisSource::gamepadAxis,
            AxisSource::of);

    private static final Codec<Travel> TRAVEL_CODEC = Codec.INT.xmap(Travel::byOrdinal, Travel::ordinal);

    public static final Codec<AxisBinding> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FrequencyPair.CODEC.optionalFieldOf("positive", FrequencyPair.EMPTY).forGetter(AxisBinding::positive),
            FrequencyPair.CODEC.optionalFieldOf("negative", FrequencyPair.EMPTY).forGetter(AxisBinding::negative),
            SOURCE_CODEC.optionalFieldOf("source", AxisSource.KEYS).forGetter(AxisBinding::source),
            KeyRefs.CODEC.optionalFieldOf("negative_key", KeyRef.NONE).forGetter(AxisBinding::negativeKey),
            KeyRefs.CODEC.optionalFieldOf("positive_key", KeyRef.NONE).forGetter(AxisBinding::positiveKey),
            TRAVEL_CODEC.optionalFieldOf("travel", Travel.FULL).forGetter(AxisBinding::travel),
            Codec.INT.optionalFieldOf("sensitivity", AxisDriver.DEFAULT_SENSITIVITY).forGetter(AxisBinding::sensitivity),
            Codec.INT.optionalFieldOf("dead_zone", AxisDriver.DEFAULT_DEAD_ZONE).forGetter(AxisBinding::deadZone),
            Codec.BOOL.optionalFieldOf("spring_back", true).forGetter(AxisBinding::springBack),
            Codec.INT.optionalFieldOf("spring_delay", AxisDriver.DEFAULT_SPRING_DELAY_MS).forGetter(AxisBinding::springDelayMs)
    ).apply(instance, AxisBinding::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AxisBinding> STREAM_CODEC = StreamCodec.of(
            (buffer, binding) -> {
                FrequencyPair.STREAM_CODEC.encode(buffer, binding.positive);
                FrequencyPair.STREAM_CODEC.encode(buffer, binding.negative);
                SOURCE_STREAM.encode(buffer, binding.source);
                KeyRefs.STREAM_CODEC.encode(buffer, binding.negativeKey);
                KeyRefs.STREAM_CODEC.encode(buffer, binding.positiveKey);
                buffer.writeVarInt(binding.travel.ordinal());
                buffer.writeVarInt(binding.sensitivity);
                buffer.writeVarInt(binding.deadZone);
                buffer.writeBoolean(binding.springBack);
                buffer.writeVarInt(binding.springDelayMs);
            },
            buffer -> new AxisBinding(FrequencyPair.STREAM_CODEC.decode(buffer), FrequencyPair.STREAM_CODEC.decode(buffer),
                    SOURCE_STREAM.decode(buffer), KeyRefs.STREAM_CODEC.decode(buffer), KeyRefs.STREAM_CODEC.decode(buffer),
                    Travel.byOrdinal(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(),
                    buffer.readVarInt()));

    public AxisBinding {
        negativeKey = negativeKey.sane();
        positiveKey = positiveKey.sane();
        sensitivity = AxisDriver.clampSensitivity(sensitivity);
        deadZone = Math.max(0, Math.min(AxisDriver.MAX_DEAD_ZONE, deadZone));
        springDelayMs = Math.max(0, Math.min(AxisDriver.MAX_SPRING_DELAY_MS, springDelayMs));
    }

    public AxisBinding withPositive(FrequencyPair pair) {
        return new AxisBinding(pair, negative, source, negativeKey, positiveKey, travel, sensitivity, deadZone,
                springBack, springDelayMs);
    }

    public AxisBinding withNegative(FrequencyPair pair) {
        return new AxisBinding(positive, pair, source, negativeKey, positiveKey, travel, sensitivity, deadZone,
                springBack, springDelayMs);
    }

    public AxisBinding withNegativeKey(KeyRef key) {
        return new AxisBinding(positive, negative, source, key, positiveKey, travel, sensitivity, deadZone,
                springBack, springDelayMs);
    }

    public AxisBinding withPositiveKey(KeyRef key) {
        return new AxisBinding(positive, negative, source, negativeKey, key, travel, sensitivity, deadZone,
                springBack, springDelayMs);
    }

    /** The behaviour settings replaced, the pairs and keys kept. */
    public AxisBinding withSettings(AxisSource source, Travel travel, int sensitivity, int deadZone, boolean springBack,
                                    int springDelayMs) {
        return new AxisBinding(positive, negative, source, negativeKey, positiveKey, travel, sensitivity, deadZone,
                springBack, springDelayMs);
    }
}
