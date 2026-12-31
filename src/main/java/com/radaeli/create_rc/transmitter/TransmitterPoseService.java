package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.pilot.TransmitterPilot;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.config.TransmitterConfigService;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.ControlSignals;
import com.radaeli.create_rc.transmitter.net.TransmitterPayloads;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Whether each player's transmitter is in use, held up with the antenna open, as everyone sees it. The player's
 * interaction key toggles it. Raising a bound transmitter starts a pilot session for its installation and lowering it
 * ends it ({@link TransmitterPilot}); while it is up, the input the player reports (the buttons as a bit mask, the axes
 * as numbers from -15 to 15) goes to the router as frequencies ({@link TransmitterSignals}) and to the clients that
 * see the player, so the drawn controller moves for everyone.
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

    /** The input each raised transmitter last reported. */
    private record InputState(long buttons, byte[] axes) {
        @Override
        public boolean equals(Object other) {
            return other instanceof InputState state && buttons == state.buttons && Arrays.equals(axes, state.axes);
        }

        @Override
        public int hashCode() {
            return Long.hashCode(buttons) * 31 + Arrays.hashCode(axes);
        }
    }

    private static final Map<UUID, InputState> INPUTS = new HashMap<>();

    private TransmitterPoseService() {
    }

    public static boolean isActive(UUID player) {
        return ACTIVE.containsKey(player);
    }

    /** Whether the player's transmitter is in use or moving, so that it cannot be swapped for another. */
    public static boolean isBusy(ServerPlayer player) {
        return isActive(player.getUUID()) || moving(player);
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
            lowered(player);
            startMotion(player, TransmitterMotion.DEACTIVATE, true);
        } else {
            ACTIVE.put(id, player);
            startMotion(player, TransmitterMotion.ACTIVATE, true);
            TransmitterPilot.raised(player.server, player);
        }
    }

    /**
     * The input of the player's transmitter: the buttons as a bit mask (see {@link ControlLayout}) and one value from
     * -15 to 15 per axis of the tier. Ignored unless the transmitter is raised; an empty axis array means every axis centred, any
     * other state with the wrong number of axes is dropped. The server sends it to the router every time it arrives (it is also the client's refresh, which
     * keeps a held input alive) and to the watchers only when it changes.
     */
    public static void input(ServerPlayer player, long buttons, byte[] axes) {
        UUID id = player.getUUID();
        if (!ACTIVE.containsKey(id)) {
            return;
        }
        ItemStack worn = Transmitters.worn(player);
        TransmitterTier tier = TransmitterBindings.tierOf(worn);
        if (tier == null) {
            return;
        }
        ControlLayout layout = ControlLayout.of(tier);
        if (axes.length == 0) {
            axes = new byte[layout.axisCount()];
        }
        if (axes.length != layout.axisCount()) {
            return;
        }
        long mask = ControlSignals.limit(buttons, layout.buttonCount());
        byte[] clamped = new byte[axes.length];
        for (int i = 0; i < axes.length; i++) {
            clamped[i] = (byte) ControlSignals.clampAxis(axes[i]);
        }
        InputState state = new InputState(mask, clamped);
        InputState previous = INPUTS.put(id, state);
        TransmitterSignals.apply(player.server, player, worn, mask, clamped);
        if (!state.equals(previous)) {
            PacketDistributor.sendToPlayersTrackingEntity(player, new TransmitterPayloads.Input(id, mask, clamped));
        }
    }

    /** The last input reported by a raised transmitter, or {@code null}; for tests and diagnostics. */
    public static long buttonsOf(UUID player) {
        InputState state = INPUTS.get(player);
        return state == null ? 0L : state.buttons();
    }

    /** The transmitter came down (or off): its pilot and its input end. */
    private static void lowered(ServerPlayer player) {
        clearInput(player);
        TransmitterPilot.lowered(player);
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ACTIVE.entrySet().removeIf(entry -> {
            ServerPlayer player = entry.getValue();
            if (!player.isRemoved() && player.isAlive() && !Transmitters.worn(player).isEmpty()) {
                return false;
            }
            lowered(player);
            MOVING_UNTIL.remove(entry.getKey());
            send(player, TransmitterMotion.SET_HANG, true);
            return true;
        });
        if (server.getTickCount() % TransmitterPilot.KEEP_ALIVE_TICKS == 0) {
            for (ServerPlayer player : ACTIVE.values()) {
                TransmitterPilot.keepAlive(server, player);
            }
        }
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
        InputState input = INPUTS.get(id);
        if (active && input != null) {
            PacketDistributor.sendToPlayer(watcher, new TransmitterPayloads.Input(id, input.buttons(), input.axes()));
        }
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        MOVING_UNTIL.remove(id);
        INPUTS.remove(id);
        TransmitterConfigService.forget(id);
        if (event.getEntity().getServer() != null) {
            TransmitterSignals.release(event.getEntity().getServer(), id);
        }
        if (ACTIVE.remove(id) != null) {
            PacketDistributor.sendToAllPlayers(new TransmitterPayloads.Pose(id, TransmitterMotion.SET_HANG, true));
        }
    }

    public static void onServerStopping() {
        ACTIVE.clear();
        MOVING_UNTIL.clear();
        INPUTS.clear();
        TransmitterSignals.clear();
        TransmitterConfigService.clear();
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

    private static void clearInput(ServerPlayer player) {
        InputState previous = INPUTS.remove(player.getUUID());
        TransmitterSignals.release(player.server, player.getUUID());
        if (previous != null && (previous.buttons() != 0L || !allZero(previous.axes()))) {
            // An empty axis array stands for a centred controller on every tier.
            PacketDistributor.sendToPlayersTrackingEntity(player,
                    new TransmitterPayloads.Input(player.getUUID(), 0L, new byte[0]));
        }
    }

    private static boolean allZero(byte[] values) {
        for (byte value : values) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    private static void send(ServerPlayer player, TransmitterMotion motion, boolean rightHand) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TransmitterPayloads.Pose(player.getUUID(), motion, rightHand));
    }
}
