package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModSounds;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Piloting with the worn transmitter. Unlike a hand-held controller, which the client reports, the transmitter is in
 * use exactly when the server has it raised ({@link TransmitterPoseService}), so the pilot session follows that:
 * raising a bound transmitter starts it, lowering or taking the transmitter off ends it, and while it is up the
 * session is kept alive from the server's own tick. The checks every tick in {@link PilotLink} use
 * {@link #inUseBoundTo}, so a transmitter that is lowered, taken off, rebound or lost ends the session through the
 * same paths as the other controllers.
 *
 * <p>With the FPV view on, the player hears the link come up and go down (A4.4): only when a pilot session really
 * opened or ended, so a refused raise stays silent, and only that player hears it. Without FPV the animation is the
 * feedback.
 *
 * <p>Server thread only.
 */
public final class TransmitterPilot {
    /** Ticks between two keep-alives of the session while the transmitter is up. */
    public static final int KEEP_ALIVE_TICKS = PilotActivityPayload.HEARTBEAT_INTERVAL_TICKS;

    private TransmitterPilot() {
    }

    /** The installation the worn transmitter is bound to (after merges), or {@code null}. */
    @Nullable
    public static UUID boundRcu(MinecraftServer server, ServerPlayer player) {
        return RcuRegistry.resolve(server, PairableItems.boundRcu(Transmitters.worn(player)));
    }

    /** Whether the player has a transmitter raised that is bound to {@code rcuId}. */
    public static boolean inUseBoundTo(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        return TransmitterPoseService.isActive(player.getUUID()) && rcuId.equals(boundRcu(server, player));
    }

    /** The transmitter was raised: starts the pilot session of its installation, if it is bound to one. */
    public static void raised(MinecraftServer server, ServerPlayer player) {
        if (boundRcu(server, player) == null) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.create_rc.transmitter.unbound_rcu"), true);
            return;
        }
        boolean had = hasPilot(player);
        PilotActivity.handle(server, player, new PilotActivityPayload(PilotActivityPayload.Action.START,
                ControllerKind.TRANSMITTER));
        if (!had && hasPilot(player)) {
            linkSound(player, ModSounds.TRANSMITTER_CONNECT.get());
        }
    }

    /** The transmitter was lowered or taken off: its pilot session ends. */
    public static void lowered(ServerPlayer player) {
        boolean had = hasPilot(player);
        PilotActivity.stop(player);
        if (had) {
            linkSound(player, ModSounds.TRANSMITTER_DISCONNECT.get());
        }
    }

    private static boolean hasPilot(ServerPlayer player) {
        return SessionRegistry.pilot().sessions().stream()
                .anyMatch(session -> session.intent().playerId().equals(player.getUUID()));
    }

    /** Plays {@code sound} to {@code player} alone, and only with an FPV view on. */
    private static void linkSound(ServerPlayer player, SoundEvent sound) {
        if (FpvService.hasSession(player.getUUID())) {
            player.playNotifySound(sound, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    /** Called while the transmitter is up, every {@link #KEEP_ALIVE_TICKS}. */
    public static void keepAlive(MinecraftServer server, ServerPlayer player) {
        if (boundRcu(server, player) != null) {
            PilotActivity.heartbeat(server, player);
        }
    }
}
