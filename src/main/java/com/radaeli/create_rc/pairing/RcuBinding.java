package com.radaeli.create_rc.pairing;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Objects;
import java.util.UUID;

/**
 * The persistent link between an item and one RCU, stored as an item data component. It holds only the
 * RCU identity: frequencies, labels and the rest of the item's data are untouched when it is written.
 *
 * <p>The item is not checked against the index here. Availability is decided when a session opens, so
 * the tooltip shows the link without promising that the installation is loaded.
 */
public record RcuBinding(UUID rcuId) {
    public static final Codec<RcuBinding> CODEC = UUIDUtil.CODEC.xmap(RcuBinding::new, RcuBinding::rcuId);
    public static final StreamCodec<ByteBuf, RcuBinding> STREAM_CODEC = ByteBufCodecs.STRING_UTF8.map(
            text -> new RcuBinding(UUID.fromString(text)),
            binding -> binding.rcuId().toString());

    public RcuBinding {
        Objects.requireNonNull(rcuId, "rcuId");
    }
}
