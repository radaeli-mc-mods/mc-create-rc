package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.create_rc.client.fpv.FpvKeys;
import com.radaeli.create_rc.transmitter.StickInput;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.Input;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

import java.util.Set;

/**
 * The input while the local player's transmitter is in use: everything goes to the transmitter, nothing to the
 * player. The player does not walk, jump, sneak, attack, use, pick a hotbar slot, drop or open the inventory; the
 * mouse still turns the head, and chat, the pause menu, the perspective key, the FPV key and this key still work.
 *
 * <p>No real controls yet: the movement keys (WASD by default) drive the left stick and the arrow keys the right
 * one, so the animation can be tried. The camera keys, which default to the arrows, give way to the right stick.
 */
public final class TransmitterInput {
    /** The interaction key: brings the worn transmitter up and opens the antenna, or puts it back. */
    public static final KeyMapping TOGGLE = new KeyMapping("key.create_rc.transmitter_toggle",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, FpvKeys.CATEGORY);

    private static final Set<Integer> RIGHT_STICK_KEYS = Set.of(GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN,
            GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT);

    private TransmitterInput() {
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
    }

    /** Before the game handles its keys: the transmitter's key, and the keys it takes while in use. */
    static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            TransmitterPoses.toggle();
        }
        if (!TransmitterPoses.ownCaptures()) {
            return;
        }
        Options options = minecraft.options;
        drain(options.keyInventory, options.keyDrop, options.keySwapOffhand, options.keyPickItem, options.keyAttack,
                options.keyUse, options.keyJump, options.keyShift, options.keySprint, options.keyAdvancements);
        drain(options.keyHotbarSlots);
        for (KeyMapping camera : new KeyMapping[]{FpvKeys.CAMERA_PREVIOUS, FpvKeys.CAMERA_NEXT}) {
            if (camera.getKey().getType() == InputConstants.Type.KEYSYM && RIGHT_STICK_KEYS.contains(camera.getKey().getValue())) {
                drain(camera);
            }
        }
    }

    /** After the tick: the sticks, while the transmitter is up. */
    static void onClientTickPost(ClientTickEvent.Post event) {
        if (!TransmitterPoses.ownCaptures()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.player == null) {
            TransmitterPoses.ownSticks(StickInput.CENTRED);
            return;
        }
        Options options = minecraft.options;
        long window = minecraft.getWindow().getWindow();
        TransmitterPoses.ownSticks(StickInput.pack(
                StickInput.axis(options.keyLeft.isDown(), options.keyRight.isDown()),
                StickInput.axis(options.keyDown.isDown(), options.keyUp.isDown()),
                StickInput.axis(InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT),
                        InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT)),
                StickInput.axis(InputConstants.isKeyDown(window, GLFW.GLFW_KEY_DOWN),
                        InputConstants.isKeyDown(window, GLFW.GLFW_KEY_UP))));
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

    /** Attacking and using never reach the world while the transmitter is up. */
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (TransmitterPoses.ownCaptures()) {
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
