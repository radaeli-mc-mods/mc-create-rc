package com.radaeli.create_rc.client;

import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.tweaked.client.TweakedClientMode;
import com.radaeli.create_rc.pilot.ActiveController;
import com.radaeli.create_rc.pilot.ActiveControllerRule;
import com.radaeli.create_rc.pilot.ControllerKind;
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
 * Follows the controller modes (Create's Linked Controller, and the Tweaked Controller when that mod is installed)
 * and tells the server when a pilot session should start, be kept alive, or end. Nothing is pressed for this: the
 * mode is the one the controller mod's own right-click sets, and it is only read here, never changed.
 *
 * <p>The report carries no identity. The server reads the controller and the RCU itself, so a client that
 * lies about its mode can only open a session its player could already use.
 */
public final class PilotActivityTracker {
    /** A controller in its active mode and the installation it is bound to. */
    private record InUse(ControllerKind kind, UUID rcu) {
    }

    /** What the last START was sent for, or {@code null} when the last report was a STOP. */
    private static InUse reported;
    private static int countdown;

    private PilotActivityTracker() {
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            reported = null;
            return;
        }
        InUse wanted = wanted(player);
        if (!Objects.equals(wanted, reported)) {
            send(wanted == null ? PilotActivityPayload.Action.STOP : PilotActivityPayload.Action.START,
                    wanted == null ? ControllerKind.LINKED : wanted.kind());
            reported = wanted;
            countdown = PilotActivityPayload.HEARTBEAT_INTERVAL_TICKS;
        } else if (wanted != null && --countdown <= 0) {
            send(PilotActivityPayload.Action.HEARTBEAT, wanted.kind());
            countdown = PilotActivityPayload.HEARTBEAT_INTERVAL_TICKS;
        }
    }

    /** A new connection starts from nothing; the previous server must not see a stale report. */
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reported = null;
        countdown = 0;
    }

    /**
     * The controller a pilot session should be open for: one in its mod's active mode, held, and bound to an
     * installation. A player has one pilot session at a time, so the Linked Controller wins when both are active.
     * Empty for every other state, including the lectern modes.
     */
    private static InUse wanted(LocalPlayer player) {
        if (LinkedControllerClientHandler.MODE == LinkedControllerClientHandler.Mode.ACTIVE
                && !LinkedControllerClientHandler.inLectern()) {
            InUse linked = bound(player, ControllerKind.LINKED);
            if (linked != null) {
                return linked;
            }
        }
        if (Integrations.tweaked() && TweakedClientMode.activeInHand()) {
            return bound(player, ControllerKind.TWEAKED);
        }
        return null;
    }

    private static InUse bound(LocalPlayer player, ControllerKind kind) {
        if (ActiveController.handOf(player, kind) == ActiveControllerRule.Hand.NONE) {
            return null;
        }
        UUID rcu = ActiveController.boundRcu(player, kind);
        return rcu == null ? null : new InUse(kind, rcu);
    }

    private static void send(PilotActivityPayload.Action action, ControllerKind kind) {
        PacketDistributor.sendToServer(new PilotActivityPayload(action, kind));
    }
}
