package com.radaeli.create_rc.fpv.goggles;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Where each player's goggles are, as everyone sees them: over the eyes while the player has an FPV session in
 * any state, pushed up on the forehead otherwise. Changes are told at the end of the server tick, so a session
 * replaced by another in the same tick moves nothing, to the player and to every client that sees them.
 *
 * <ul>
 *     <li>Coming down is always {@link GogglesMotion#LOWER}, with the arm.</li>
 *     <li>Going up is {@link GogglesMotion#RAISE}, with the arm, when the player ended the session; any other end
 *     (lost signal, RCU destroyed, death) is {@link GogglesMotion#RAISE_FORCED}, without it.</li>
 *     <li>A start the server refused is {@link GogglesMotion#TAP}, sent at once.</li>
 *     <li>Put on from the hand is {@link GogglesMotion#PUT_ON_RIGHT} or {@link GogglesMotion#PUT_ON_LEFT}, at once.</li>
 *     <li>A player coming into sight is sent as {@link GogglesMotion#SET_DOWN} or {@link GogglesMotion#SET_UP},
 *     so a client that stopped seeing them while they moved never keeps a stale position.</li>
 * </ul>
 *
 * <p>The client animates only when the player wears goggles; a diagnostic view without them moves nothing.
 * Server thread only.
 */
public final class GogglesPoseService {
    /** Players whose goggles everyone was last told are down. */
    private static final Set<UUID> DOWN = new HashSet<>();
    /** Why the last FPV session of each player closed this tick; cleared every tick. */
    private static final Map<UUID, CloseReason> CLOSED_THIS_TICK = new HashMap<>();

    private GogglesPoseService() {
    }

    /** Connects to the FPV session manager. Called once, from the mod constructor. */
    public static void register() {
        SessionRegistry.fpv().addListener((session, previous) -> {
            if (session.state() == SessionState.CLOSED) {
                session.closeReason().ifPresent(reason -> CLOSED_THIS_TICK.put(session.intent().playerId(), reason));
            }
        });
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            boolean down = FpvService.hasSession(id);
            if (down == DOWN.contains(id)) {
                continue;
            }
            GogglesMotion motion;
            if (down) {
                DOWN.add(id);
                motion = GogglesMotion.LOWER;
            } else {
                DOWN.remove(id);
                motion = CLOSED_THIS_TICK.get(id) == CloseReason.VOLUNTARY
                        ? GogglesMotion.RAISE : GogglesMotion.RAISE_FORCED;
            }
            send(player, motion);
        }
        CLOSED_THIS_TICK.clear();
    }

    /** The player put the goggles on from {@code hand}; a head equipped any other way shows them at rest. */
    public static void equippedFromHand(ServerPlayer player, InteractionHand hand) {
        if (DOWN.contains(player.getUUID())) {
            return;
        }
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        send(player, arm == HumanoidArm.RIGHT ? GogglesMotion.PUT_ON_RIGHT : GogglesMotion.PUT_ON_LEFT);
    }

    /** The server refused to open a view from the FPV key: the hand touches the goggles and goes back. */
    public static void refused(ServerPlayer player) {
        if (!FpvGoggles.worn(player).isEmpty() && !DOWN.contains(player.getUUID())) {
            send(player, GogglesMotion.TAP);
        }
    }

    /** A client starts seeing a player: it learns where the goggles are, without animation. */
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            GogglesMotion motion = DOWN.contains(target.getUUID()) ? GogglesMotion.SET_DOWN : GogglesMotion.SET_UP;
            PacketDistributor.sendToPlayer(watcher, new FpvPayloads.GogglesPose(target.getUUID(), motion));
        }
    }

    /** A player who leaves with the goggles down is forgotten by every client, so they come back with them up. */
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (DOWN.remove(id)) {
            PacketDistributor.sendToAllPlayers(new FpvPayloads.GogglesPose(id, GogglesMotion.SET_UP));
        }
    }

    public static void onServerStopping() {
        DOWN.clear();
        CLOSED_THIS_TICK.clear();
    }

    private static void send(ServerPlayer player, GogglesMotion motion) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new FpvPayloads.GogglesPose(player.getUUID(), motion));
    }
}
