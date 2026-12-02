package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The client's report on its Linked Controller mode, sent only while a controller is in use. It carries no
 * identity and no access claim: the server reads the controller and the RCU from the player's inventory.
 *
 * <p>There is no key to press to start: Create's own right-click toggles the mode, and this packet follows it.
 */
public record PilotActivityPayload(Action action) implements CustomPacketPayload {
    /** How often a client that is still in use repeats its report, in ticks. Provisional (D08). */
    public static final int HEARTBEAT_INTERVAL_TICKS = 10;

    public static final Type<PilotActivityPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "pilot_activity"));

    private static final Action[] ACTIONS = Action.values();

    private static final StreamCodec<ByteBuf, Action> ACTION_CODEC = ByteBufCodecs.VAR_INT.map(
            ordinal -> ordinal >= 0 && ordinal < ACTIONS.length ? ACTIONS[ordinal] : Action.STOP,
            Action::ordinal);

    public static final StreamCodec<ByteBuf, PilotActivityPayload> STREAM_CODEC =
            ACTION_CODEC.map(PilotActivityPayload::new, PilotActivityPayload::action);

    public enum Action {
        /** The controller was switched on, or another controller was taken up. Opens a session if it can. */
        START,
        /** Still in use. Keeps an active session alive, or reconnects an interrupted one. */
        HEARTBEAT,
        /** Switched off, or no controller is in use any more. Ends the pilot sessions of the player. */
        STOP
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
