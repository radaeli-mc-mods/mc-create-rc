package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.transmitter.net.TransmitterPayloads;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Whether each player's transmitter is in use, held up with the antenna open, as everyone sees it. The player's
 * interaction key toggles it; nothing else does for now, since the transmitter does not pilot yet. While it is in
 * use, the sticks the player moves are passed on to the clients that see them.
 *
 * <ul>
 *     <li>A key press while the transmitter is still moving is ignored, on both sides.</li>
 *     <li>A transmitter taken off (or a player who dies) while in use stops at once, without animation.</li>
 *     <li>A player coming into sight is sent as {@link TransmitterMotion#SET_ACTIVE} or
 *     {@link TransmitterMotion#SET_HANG}, with the sticks.</li>
 * </ul>
 * Server thread only.
 */
public final class TransmitterPoseService {
    /** The players whose transmitter is in use, by the player object that raised it (a respawn ends it). */
    private static final Map<UUID, ServerPlayer> ACTIVE = new HashMap<>();
    /** The game time until which each player's transmitter is still moving. */
    private static final Map<UUID, Long> MOVING_UNTIL = new HashMap<>();
    private static final Map<UUID, Byte> STICKS = new HashMap<>();

    private TransmitterPoseService() {
    }

    public static boolean isActive(UUID player) {
        return ACTIVE.containsKey(player);
    }

    /** The item was put on from {@code hand}: that hand brings it to the chest, the other takes the strap. */
    public static void equippedFromHand(ServerPlayer player, InteractionHand hand) {
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        startMotion(player, TransmitterMotion.EQUIP, arm == HumanoidArm.RIGHT);
    }

    /** The interaction key: up and in use, or back to hanging. */
    public static void toggle(ServerPlayer player) {
        UUID id = player.getUUID();
        if (Transmitters.worn(player).isEmpty()) {
            return;
        }
        if (moving(player)) {
            // The client already started a motion it predicted: it is told where the transmitter really is.
            PacketDistributor.sendToPlayer(player, new TransmitterPayloads.Pose(id,
                    ACTIVE.containsKey(id) ? TransmitterMotion.SET_ACTIVE : TransmitterMotion.SET_HANG, true));
            return;
        }
        if (ACTIVE.remove(id) != null) {
            clearSticks(player);
            startMotion(player, TransmitterMotion.DEACTIVATE, true);
        } else {
            ACTIVE.put(id, player);
            startMotion(player, TransmitterMotion.ACTIVATE, true);
        }
    }

    /** The player's sticks changed; passed on while the transmitter is in use. */
    public static void sticks(ServerPlayer player, byte state) {
        UUID id = player.getUUID();
        if (!ACTIVE.containsKey(id)) {
            return;
        }
        Byte previous = STICKS.put(id, state);
        if (previous == null || previous != state) {
            PacketDistributor.sendToPlayersTrackingEntity(player, new TransmitterPayloads.Sticks(id, state));
        }
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        ACTIVE.entrySet().removeIf(entry -> {
            ServerPlayer player = entry.getValue();
            if (!player.isRemoved() && player.isAlive() && !Transmitters.worn(player).isEmpty()) {
                return false;
            }
            clearSticks(player);
            MOVING_UNTIL.remove(entry.getKey());
            send(player, TransmitterMotion.SET_HANG, true);
            return true;
        });
    }

    /** A client starts seeing a player: it learns where the transmitter is, without animation. */
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer target) || !(event.getEntity() instanceof ServerPlayer watcher)) {
            return;
        }
        UUID id = target.getUUID();
        boolean active = ACTIVE.containsKey(id);
        PacketDistributor.sendToPlayer(watcher, new TransmitterPayloads.Pose(id,
                active ? TransmitterMotion.SET_ACTIVE : TransmitterMotion.SET_HANG, true));
        Byte sticks = STICKS.get(id);
        if (active && sticks != null) {
            PacketDistributor.sendToPlayer(watcher, new TransmitterPayloads.Sticks(id, sticks));
        }
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        MOVING_UNTIL.remove(id);
        STICKS.remove(id);
        if (ACTIVE.remove(id) != null) {
            PacketDistributor.sendToAllPlayers(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_HANG, true));
        }
    }

    public static void onServerStopping() {
        ACTIVE.clear();
        MOVING_UNTIL.clear();
        STICKS.clear();
    }

    private static boolean moving(ServerPlayer player) {
        Long until = MOVING_UNTIL.get(player.getUUID());
        return until != null && player.serverLevel().getGameTime() < until;
    }

    private static void startMotion(ServerPlayer player, TransmitterMotion motion, boolean rightHand) {
        // A tick less than the motion, so a key pressed as the client sees it end is not refused here.
        MOVING_UNTIL.put(player.getUUID(), player.serverLevel().getGameTime()
                + (long) motion.length(Transmitters.wornTier(player)) - 1L);
        send(player, motion, rightHand);
    }

    private static void clearSticks(ServerPlayer player) {
        Byte previous = STICKS.remove(player.getUUID());
        if (previous != null && previous != StickInput.CENTRED) {
            PacketDistributor.sendToPlayersTrackingEntity(player,
                    new TransmitterPayloads.Sticks(player.getUUID(), StickInput.CENTRED));
        }
    }

    private static void send(ServerPlayer player, TransmitterMotion motion, boolean rightHand) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TransmitterPayloads.Pose(player.getUUID(), motion, rightHand));
    }
}
