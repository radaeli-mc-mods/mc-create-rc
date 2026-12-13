package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * Network payloads of the RCU screens: the home, the access and redstone output screens and the upgrades menu's report. One snapshot
 * feeds all three; {@link Snapshot#open()} says whether it may open the home or only refresh a screen already open.
 */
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

    /** One line of an upgrade card: see {@link com.radaeli.create_rc.rcu.UpgradeImpact.Line}. */
    public record ImpactLine(String labelKey, String valueKey, List<String> args, int emphasis) {
        public static final StreamCodec<ByteBuf, ImpactLine> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ImpactLine::labelKey,
                ByteBufCodecs.STRING_UTF8, ImpactLine::valueKey,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ImpactLine::args,
                ByteBufCodecs.VAR_INT, ImpactLine::emphasis,
                ImpactLine::new);
    }

    /**
     * One upgrade slot of the RCU, as the home draws it.
     *
     * @param typeKey   translation key of the upgrade type's name
     * @param installed the item in the slot, or empty
     * @param lines     what the item, or the empty slot, does
     */
    public record UpgradeCard(String typeKey, ItemStack installed, List<ImpactLine> lines) {
        public static final StreamCodec<RegistryFriendlyByteBuf, UpgradeCard> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, UpgradeCard::typeKey,
                ItemStack.OPTIONAL_STREAM_CODEC, UpgradeCard::installed,
                ImpactLine.STREAM_CODEC.apply(ByteBufCodecs.list()), UpgradeCard::lines,
                UpgradeCard::new);
    }

    /**
     * @param open           true when the player asked for the RCU's screen (it opens the home if no screen of this
     *                       RCU is open); false for a refresh, which only updates a screen of this RCU already open
     * @param redstoneOutput whether the RCU emits redstone while piloted
     */
    public record Snapshot(
            boolean open,
            UUID rcuId,
            String shortId,
            String ownerName,
            boolean isSublevel,
            int activePilots,
            int activeObservers,
            int modeOrdinal,
            boolean canEdit,
            List<AllowedPlayer> allowed,
            List<UpgradeCard> upgrades,
            boolean redstoneOutput,
            String feedbackKey,
            String feedbackArg,
            boolean feedbackError
    ) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(id("rcu_access_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeBoolean(s.open());
                    buf.writeUUID(s.rcuId());
                    buf.writeUtf(s.shortId());
                    buf.writeUtf(s.ownerName());
                    buf.writeBoolean(s.isSublevel());
                    buf.writeVarInt(s.activePilots());
                    buf.writeVarInt(s.activeObservers());
                    buf.writeVarInt(s.modeOrdinal());
                    buf.writeBoolean(s.canEdit());
                    AllowedPlayer.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, s.allowed());
                    UpgradeCard.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, s.upgrades());
                    buf.writeBoolean(s.redstoneOutput());
                    buf.writeUtf(s.feedbackKey());
                    buf.writeUtf(s.feedbackArg());
                    buf.writeBoolean(s.feedbackError());
                },
                buf -> new Snapshot(
                        buf.readBoolean(),
                        buf.readUUID(),
                        buf.readUtf(),
                        buf.readUtf(),
                        buf.readBoolean(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readBoolean(),
                        AllowedPlayer.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
                        UpgradeCard.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
                        buf.readBoolean(),
                        buf.readUtf(),
                        buf.readUtf(),
                        buf.readBoolean()
                )
        );

        /** The same data as a refresh, so it never opens a screen by itself. */
        public Snapshot asRefresh() {
            return new Snapshot(false, rcuId, shortId, ownerName, isSublevel, activePilots, activeObservers,
                    modeOrdinal, canEdit, allowed, upgrades, redstoneOutput, feedbackKey, feedbackArg, feedbackError);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: back from the upgrades menu to the RCU home. The server checks reach again. */
    public record OpenHome(UUID rcuId) implements CustomPacketPayload {
        public static final Type<OpenHome> TYPE = new Type<>(id("rcu_open_home"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenHome> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, OpenHome::rcuId,
                OpenHome::new);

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

    /** Client to server: turn the RCU's redstone output on or off. The server checks reach and ownership. */
    public record SetRedstoneOutput(UUID rcuId, boolean enabled) implements CustomPacketPayload {
        public static final Type<SetRedstoneOutput> TYPE = new Type<>(id("rcu_set_redstone_output"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetRedstoneOutput> STREAM_CODEC =
                StreamCodec.composite(
                        UUIDUtil.STREAM_CODEC, SetRedstoneOutput::rcuId,
                        ByteBufCodecs.BOOL, SetRedstoneOutput::enabled,
                        SetRedstoneOutput::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: open the upgrades menu of an RCU, from the home. The server checks everything. */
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
