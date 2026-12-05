package com.radaeli.create_rc.client.fpv;

import foundry.veil.api.network.handler.ClientPacketContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The packet context Sable's handlers see for remote payloads. Its level is the remote level, so a sublevel
 * started, moved or stopped by a remote payload lives in the remote context and never in the player's own
 * level. Sable's handlers otherwise resolve the level from the local player (DISCOVERY phase 5).
 *
 * <p>Remote payloads are one-way: anything a handler tries to send back is dropped.
 */
final class RemotePacketContext implements ClientPacketContext {
    private final ClientLevel level;

    RemotePacketContext(ClientLevel level) {
        this.level = level;
    }

    @Override
    public ClientLevel level() {
        return level;
    }

    @Override
    public Minecraft client() {
        return Minecraft.getInstance();
    }

    @Override
    public LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    @Override
    public Packet<?> createPacket(CustomPacketPayload payload) {
        return new ServerboundCustomPayloadPacket(payload);
    }

    @Override
    public void sendPacket(Packet<?> packet, PacketSendListener listener) {
        // One-way context: nothing is sent back for remote payloads.
    }

    @Override
    public void disconnect(Component reason) {
        // A remote payload must never end the player's connection.
    }
}
