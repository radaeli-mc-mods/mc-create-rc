package com.radaeli.create_rc.fpv.net;

import com.radaeli.create_rc.fpv.stream.RemoteGear;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotDualPacket;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotInfoDualPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundChangeBoundsSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFinalizeSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStartTrackingSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStopMovingSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStopTrackingSubLevelPacket;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Remote world data for one FPV session, in the order the server produced it (PRD 11.3, ARQUITETURA D06).
 *
 * <p>The client keeps the remote context in a second {@code ClientLevel}. Packets that the server would send
 * to a player standing there are wrapped here instead of being sent as they are, so that the client applies
 * them to the remote level and never to the level around the player's body. Two kinds of message travel
 * inside:
 * <ul>
 *     <li>vanilla clientbound game packets (chunks, block and light updates, entities, sounds, time), encoded
 *     with the game protocol's own codec;</li>
 *     <li>Sable's sublevel packets (start/stop tracking, finalize, bounds, snapshots), encoded with their own
 *     codecs. Sable resolves the level of these from the packet context, which the client points at the
 *     remote level;</li>
 *     <li>copy orders: a world chunk that the player's own client level already holds, which the client copies
 *     from there instead of receiving it again;</li>
 *     <li>the gear of a player copy, which vanilla packets do not fully describe.</li>
 * </ul>
 */
public record RemoteBatchPayload(UUID session, List<Message> messages) implements CustomPacketPayload {
    public static final Type<RemoteBatchPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_remote_batch"));

    /** One wrapped packet. */
    public sealed interface Message permits Vanilla, Sable, CopyChunk, Gear {
    }

    public record Vanilla(Packet<? super ClientGamePacketListener> packet) implements Message {
    }

    public record Sable(CustomPacketPayload payload) implements Message {
    }

    /** Copy chunk {@code chunk} (a packed {@code ChunkPos}) from the player's own level into the remote one. */
    public record CopyChunk(long chunk) implements Message {
    }

    /** What the player copy {@code entityId} of the remote level wears ({@link RemoteGear}). */
    public record Gear(int entityId, RemoteGear.Worn worn) implements Message {
    }

    private static final int VANILLA = 0;
    private static final int SABLE = 1;
    private static final int COPY_CHUNK = 2;
    private static final int GEAR = 3;

    /** The Sable payloads a remote view needs, with their own codecs. */
    private static final Map<ResourceLocation, StreamCodec<RegistryFriendlyByteBuf, ? extends CustomPacketPayload>> SABLE_CODECS =
            new LinkedHashMap<>();

    static {
        sable(ClientboundStartTrackingSubLevelPacket.TYPE, ClientboundStartTrackingSubLevelPacket.CODEC);
        sable(ClientboundFinalizeSubLevelPacket.TYPE, ClientboundFinalizeSubLevelPacket.CODEC);
        sable(ClientboundStopTrackingSubLevelPacket.TYPE, ClientboundStopTrackingSubLevelPacket.CODEC);
        sable(ClientboundChangeBoundsSubLevelPacket.TYPE, ClientboundChangeBoundsSubLevelPacket.CODEC);
        sable(ClientboundStopMovingSubLevelPacket.TYPE, ClientboundStopMovingSubLevelPacket.CODEC);
        sable(ClientboundSableSnapshotDualPacket.TYPE, ClientboundSableSnapshotDualPacket.CODEC);
        sable(ClientboundSableSnapshotInfoDualPacket.TYPE, ClientboundSableSnapshotInfoDualPacket.CODEC);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteBatchPayload> STREAM_CODEC =
            StreamCodec.of(RemoteBatchPayload::write, RemoteBatchPayload::read);

    public RemoteBatchPayload {
        Objects.requireNonNull(session, "session");
        messages = List.copyOf(messages);
    }

    /** Whether the client knows how to carry this Sable payload. */
    public static boolean supports(CustomPacketPayload payload) {
        return SABLE_CODECS.containsKey(payload.type().id());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static <T extends CustomPacketPayload> void sable(Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        @SuppressWarnings("unchecked")
        StreamCodec<RegistryFriendlyByteBuf, T> cast = (StreamCodec<RegistryFriendlyByteBuf, T>) codec;
        SABLE_CODECS.put(type.id(), cast);
    }

    private static void write(RegistryFriendlyByteBuf buf, RemoteBatchPayload payload) {
        buf.writeUUID(payload.session());
        buf.writeVarInt(payload.messages().size());
        StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> game = gameCodec(buf);
        for (Message message : payload.messages()) {
            switch (message) {
                case Vanilla vanilla -> {
                    buf.writeByte(VANILLA);
                    game.encode(buf, vanilla.packet());
                }
                case Sable sable -> {
                    buf.writeByte(SABLE);
                    ResourceLocation id = sable.payload().type().id();
                    buf.writeResourceLocation(id);
                    encodeSable(buf, id, sable.payload());
                }
                case CopyChunk copy -> {
                    buf.writeByte(COPY_CHUNK);
                    buf.writeLong(copy.chunk());
                }
                case Gear gear -> {
                    buf.writeByte(GEAR);
                    buf.writeVarInt(gear.entityId());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, gear.worn().goggles());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, gear.worn().transmitter());
                }
            }
        }
    }

    private static RemoteBatchPayload read(RegistryFriendlyByteBuf buf) {
        UUID session = buf.readUUID();
        int count = buf.readVarInt();
        StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> game = gameCodec(buf);
        List<Message> messages = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int kind = buf.readByte();
            if (kind == VANILLA) {
                messages.add(new Vanilla(game.decode(buf)));
            } else if (kind == SABLE) {
                ResourceLocation id = buf.readResourceLocation();
                StreamCodec<RegistryFriendlyByteBuf, ? extends CustomPacketPayload> codec = SABLE_CODECS.get(id);
                if (codec == null) {
                    throw new IllegalStateException("Unknown remote Sable payload " + id);
                }
                messages.add(new Sable(codec.decode(buf)));
            } else if (kind == COPY_CHUNK) {
                messages.add(new CopyChunk(buf.readLong()));
            } else if (kind == GEAR) {
                int entityId = buf.readVarInt();
                messages.add(new Gear(entityId, new RemoteGear.Worn(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf))));
            } else {
                throw new IllegalStateException("Unknown remote message kind " + kind);
            }
        }
        return new RemoteBatchPayload(session, messages);
    }

    @SuppressWarnings("unchecked")
    private static void encodeSable(RegistryFriendlyByteBuf buf, ResourceLocation id, CustomPacketPayload payload) {
        StreamCodec<RegistryFriendlyByteBuf, CustomPacketPayload> codec =
                (StreamCodec<RegistryFriendlyByteBuf, CustomPacketPayload>) SABLE_CODECS.get(id);
        if (codec == null) {
            throw new IllegalStateException("Unknown remote Sable payload " + id);
        }
        codec.encode(buf, payload);
    }

    private record Bound(RegistryAccess access, ConnectionType connection,
                         StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> codec) {
    }

    /** The bound game protocol is cached per registry access; binding it is not free. */
    private static volatile Bound bound;

    private static StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> gameCodec(RegistryFriendlyByteBuf buf) {
        Bound current = bound;
        RegistryAccess access = buf.registryAccess();
        ConnectionType connection = buf.getConnectionType();
        if (current == null || current.access() != access || current.connection() != connection) {
            ProtocolInfo<ClientGamePacketListener> info = GameProtocols.CLIENTBOUND_TEMPLATE
                    .bind(RegistryFriendlyByteBuf.decorator(access, connection));
            current = new Bound(access, connection, info.codec());
            bound = current;
        }
        return current.codec();
    }
}
