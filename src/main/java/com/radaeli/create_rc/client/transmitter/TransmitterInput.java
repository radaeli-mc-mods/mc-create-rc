package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.create_rc.client.fpv.FpvKeys;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.Input;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.Set;

/**
 * The input while the local player's transmitter is in use: everything goes to the transmitter, nothing to the
 * player. The player does not walk, jump, sneak, attack, use, pick a hotbar slot, drop or open the inventory, and
 * a key that is on a button or axis of the transmitter is kept from every other binding (so T on a T2 does not open
 * the chat); the mouse still turns the head unless a bound axis reads it, and the pause menu, the perspective key,
 * the FPV key and the transmitter's own keys still work. What the keys mean is {@link TransmitterController}'s.
 *
 * <p>The configure key opens the configuration menu while the transmitter is down; while it is up it only leaves
 * learn mode, because its default (K) is also a default key of the T2 and T3.
 */
public final class TransmitterInput {
    /** The interaction key: brings the worn transmitter up and opens the antenna, or puts it back. */
    public static final KeyMapping TOGGLE = new KeyMapping("key.create_rc.transmitter_toggle",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, FpvKeys.CATEGORY);
    /** Opens the configuration of the worn transmitter. */
    public static final KeyMapping CONFIGURE = new KeyMapping("key.create_rc.transmitter_config",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, FpvKeys.CATEGORY);

    private TransmitterInput() {
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(CONFIGURE);
    }

    /** Before the game handles its keys: the transmitter's keys, and the keys it takes while in use. */
    static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            TransmitterPoses.toggle();
        }
        boolean captures = TransmitterPoses.ownCaptures();
        while (CONFIGURE.consumeClick()) {
            if (TransmitterLearnMode.wanted()) {
                TransmitterLearnMode.end();
            } else if (!captures && minecraft.screen == null && minecraft.player != null
                    && !Transmitters.worn(minecraft.player).isEmpty()) {
                PacketDistributor.sendToServer(ConfigPayloads.OpenConfig.INSTANCE);
            }
        }
        if (!captures) {
            return;
        }
        Options options = minecraft.options;
        boolean learning = TransmitterLearnMode.active();
        if (!learning) {
            drain(options.keyAttack, options.keyUse);
        }
        drain(options.keyInventory, options.keyDrop, options.keySwapOffhand, options.keyPickItem, options.keyJump,
                options.keyShift, options.keySprint, options.keyAdvancements);
        drain(options.keyHotbarSlots);
        Set<Integer> used = TransmitterController.usedKeysyms();
        if (used.isEmpty()) {
            return;
        }
        for (KeyMapping mapping : options.keyMappings) {
            boolean ours = mapping == TOGGLE || mapping == CONFIGURE || mapping == FpvKeys.TOGGLE
                    || mapping == options.keyTogglePerspective;
            if (!ours && mapping.getKey().getType() == InputConstants.Type.KEYSYM
                    && used.contains(mapping.getKey().getValue())) {
                drain(mapping);
            }
        }
    }

    /** After the tick: the controls are read and reported while the transmitter is up. */
    static void onClientTickPost(ClientTickEvent.Post event) {
        TransmitterController.tick();
        TransmitterLearnMode.tick();
    }

    /** The player stands still while the transmitter is up. */
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (!TransmitterPoses.ownCaptures()) {
            return;
        }
        Input input = event.getInput();
        input.forwardImpulse = 0F;
        input.leftImpulse = 0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    /** Attacking and using never reach the world while the transmitter is up (using does in learn mode). */
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (TransmitterPoses.ownCaptures() && !(TransmitterLearnMode.active() && event.isUseItem())) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /** Nor does the scroll wheel pick hotbar slots. */
    static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (TransmitterPoses.ownCaptures() && Minecraft.getInstance().screen == null) {
            event.setCanceled(true);
        }
    }

    private static void drain(KeyMapping... keys) {
        for (KeyMapping key : keys) {
            while (key.consumeClick()) {
                // taken by the transmitter
            }
            key.setDown(false);
        }
    }
}
