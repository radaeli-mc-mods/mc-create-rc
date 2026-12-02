package com.radaeli.create_rc.client;

import com.radaeli.create_rc.pilot.ActiveController;
import com.radaeli.create_rc.pilot.ActiveControllerRule;
import com.radaeli.create_rc.pilot.PilotActivityPayload;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerClientHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;
import java.util.UUID;

/**
 * Follows Create's Linked Controller mode and tells the server when a pilot session should start, be kept
 * alive, or end. Nothing is pressed for this: the mode is the one Create's own right-click sets, and it is
 * only read here, never changed.
 *
 * <p>The report carries no identity. The server reads the controller and the RCU itself, so a client that
 * lies about its mode can only open a session its player could already use.
 */
public final class PilotActivityTracker {
    /** The installation the last START was sent for, or {@code null} when the last report was a STOP. */
    private static UUID reported;
    private static int countdown;

    private PilotActivityTracker() {
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            reported = null;
            return;
        }
        UUID wanted = wantedRcu(player);
        if (!Objects.equals(wanted, reported)) {
            send(wanted == null ? PilotActivityPayload.Action.STOP : PilotActivityPayload.Action.START);
            reported = wanted;
            countdown = PilotActivityPayload.HEARTBEAT_INTERVAL_TICKS;
        } else if (wanted != null && --countdown <= 0) {
            send(PilotActivityPayload.Action.HEARTBEAT);
            countdown = PilotActivityPayload.HEARTBEAT_INTERVAL_TICKS;
        }
    }

    /** A new connection starts from nothing; the previous server must not see a stale report. */
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reported = null;
        countdown = 0;
    }

    /**
     * The installation a pilot session should be open for: the controller in use is in Create's active
     * mode and is bound to an installation. Empty for every other state, including Create's lectern mode.
     */
    private static UUID wantedRcu(LocalPlayer player) {
        if (LinkedControllerClientHandler.MODE != LinkedControllerClientHandler.Mode.ACTIVE
                || LinkedControllerClientHandler.inLectern()) {
            return null;
        }
        if (ActiveController.handOf(player) == ActiveControllerRule.Hand.NONE) {
            return null;
        }
        return ActiveController.boundRcu(player);
    }

    private static void send(PilotActivityPayload.Action action) {
        PacketDistributor.sendToServer(new PilotActivityPayload(action));
    }
}
