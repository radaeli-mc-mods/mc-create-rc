package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.UUID;

/** Network payloads backing the RCU permissions screen (phase 14 / D07). */
public final class RcuAccessPayloads {
    private RcuAccessPayloads() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, path);
    }

    public record AllowedPlayer(UUID id, String name, boolean active) {
        public static final StreamCodec<ByteBuf, AllowedPlayer> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, AllowedPlayer::id,
                ByteBufCodecs.STRING_UTF8, AllowedPlayer::name,
                ByteBufCodecs.BOOL, AllowedPlayer::active,
                AllowedPlayer::new);
    }

    public record Snapshot(
            UUID rcuId,
            String shortId,
            String ownerName,
            boolean isSublevel,
            int activePilots,
            int activeObservers,
            int modeOrdinal,
            boolean canEdit,
            List<AllowedPlayer> allowed,
            String feedbackKey,
            String feedbackArg,
            boolean feedbackError
    ) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(id("rcu_access_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeUUID(s.rcuId());
                    buf.writeUtf(s.shortId());
                    buf.writeUtf(s.ownerName());
                    buf.writeBoolean(s.isSublevel());
                    buf.writeVarInt(s.activePilots());
                    buf.writeVarInt(s.activeObservers());
                    buf.writeVarInt(s.modeOrdinal());
                    buf.writeBoolean(s.canEdit());
                    AllowedPlayer.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, s.allowed());
                    buf.writeUtf(s.feedbackKey());
                    buf.writeUtf(s.feedbackArg());
                    buf.writeBoolean(s.feedbackError());
                },
                buf -> new Snapshot(
                        buf.readUUID(),
                        buf.readUtf(),
                        buf.readUtf(),
                        buf.readBoolean(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readBoolean(),
                        AllowedPlayer.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
                        buf.readUtf(),
                        buf.readUtf(),
                        buf.readBoolean()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetMode(UUID rcuId, int modeOrdinal) implements CustomPacketPayload {
        public static final Type<SetMode> TYPE = new Type<>(id("rcu_access_set_mode"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetMode> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, SetMode::rcuId,
                ByteBufCodecs.VAR_INT, SetMode::modeOrdinal,
                SetMode::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: open the upgrades menu of an RCU, from the access screen. The server checks everything. */
    public record OpenUpgrades(UUID rcuId) implements CustomPacketPayload {
        public static final Type<OpenUpgrades> TYPE = new Type<>(id("rcu_open_upgrades"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenUpgrades> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, OpenUpgrades::rcuId,
                OpenUpgrades::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record AddAllowed(UUID rcuId, String playerName) implements CustomPacketPayload {
        public static final Type<AddAllowed> TYPE = new Type<>(id("rcu_access_add_allowed"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AddAllowed> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, AddAllowed::rcuId,
                ByteBufCodecs.STRING_UTF8, AddAllowed::playerName,
                AddAllowed::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record RevokeAllowed(UUID rcuId, UUID targetPlayer) implements CustomPacketPayload {
        public static final Type<RevokeAllowed> TYPE = new Type<>(id("rcu_access_revoke_allowed"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RevokeAllowed> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, RevokeAllowed::rcuId,
                UUIDUtil.STREAM_CODEC, RevokeAllowed::targetPlayer,
                RevokeAllowed::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
