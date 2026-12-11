package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.client.fpv.FpvHud;
import com.radaeli.create_rc.client.fpv.GogglesPoses;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.pilot.ControllerKind;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterShape;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerClientHandler;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

import java.util.Collection;

/**
 * The controller in the FPV HUD (decision C12): at the bottom centre of the view, the transmitter the player pilots
 * with, drawn with its own 3D model and renderer, so every key sinks and lights, every stick tilts and every
 * trigger slides exactly as on the one at the player's chest. The T3's keypad unfolds into the HUD while its keys
 * are in use and folds away a few seconds after.
 *
 * <p>A Linked Controller in use shows as a generic card of its six keys lit as Create reports them; a Tweaked
 * Controller as a card with its name, since its state lives in its own mod.
 */
public final class TransmitterHud {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_controller");
    /** Pixels per block of the model on screen. */
    private static final float SCALE = 46F;
    /** How the model is tilted to show its lid, as the player looks down at it. */
    private static final float TILT = 56F;
    /** How long the keypad stays out after its last key, in milliseconds. */
    private static final long KEYPAD_LINGER = 2_500L;
    private static final int CARD = 0x9A161210;
    private static final int CARD_EDGE = 0xFF362C27;
    private static final int KEY = 0xFF3B3B3C;
    private static final int KEY_LIT = 0xFFFD0000;
    private static final int TEXT = 0xFFF4EDE2;
    private static final int MUTED = 0xFFB5A796;

    /** Opening of the drawn keypad, eased. */
    private static float keypad;
    private static long keypadUsedAt = Long.MIN_VALUE / 2;
    private static long lastFrame = Util.getMillis();

    private TransmitterHud() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(LAYER, TransmitterHud::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        long now = Util.getMillis();
        float seconds = Math.min(0.1F, (now - lastFrame) / 1000F);
        lastFrame = now;
        if (player == null || minecraft.options.hideGui) {
            return;
        }
        if (TransmitterLearnMode.active()) {
            drawLearnHint(graphics, minecraft.font, now);
        }
        if (!FpvHud.hasSession() || GogglesPoses.holdsOwnView()) {
            return;
        }
        TransmitterTier tier = Transmitters.wornTier(player);
        if (tier != null && TransmitterPoses.inUse(player.getUUID())) {
            drawTransmitter(graphics, player, tier, now, seconds);
        } else if (ControllerKind.LINKED.matches(player.getMainHandItem()) || ControllerKind.LINKED.matches(player.getOffhandItem())) {
            if (LinkedControllerClientHandler.MODE != LinkedControllerClientHandler.Mode.IDLE) {
                drawLinked(graphics, minecraft.font, LinkedControllerClientHandler.currentlyPressed);
            }
        } else if (ControllerKind.TWEAKED.matches(player.getMainHandItem()) || ControllerKind.TWEAKED.matches(player.getOffhandItem())) {
            drawCard(graphics, minecraft.font, player.getMainHandItem().isEmpty() ? player.getOffhandItem().getHoverName()
                    : player.getMainHandItem().getHoverName());
        }
    }

    private static void drawTransmitter(GuiGraphics graphics, LocalPlayer player, TransmitterTier tier, long now,
                                        float seconds) {
        TransmitterControls.Pose controls = TransmitterInputs.controls(player.getUUID(), true);
        TransmitterShape shape = tier.shape();
        if (shape.hasKeypad()) {
            for (int key = 1; key <= 40; key++) {
                if (controls.keypad(key)) {
                    keypadUsedAt = now;
                    break;
                }
            }
        }
        float target = shape.hasKeypad() && now - keypadUsedAt < KEYPAD_LINGER ? 1F : 0F;
        keypad += (target - keypad) * (1F - (float) Math.exp(-seconds / 0.08F));
        // The keypad's halves turn under the body over the first half of the travel and come out over the second.
        TransmitterMotion.Frame frame = new TransmitterMotion.Frame(1F, 0F, 0F, 0F, 0F, 0F, keypad, 1F, 1F, 1F, 1F,
                0F, 0F, 0F, 0F, 0F, 1F, 0F);

        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        // Wider when the keypad is out, so it shrinks a little to keep clear of the corners.
        float scale = SCALE * (1F - 0.25F * keypad);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(width / 2F, height - 30F, 200F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(TILT));
        Lighting.setupFor3DItems();
        TransmitterRenderer.draw(pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, tier, true,
                new TransmitterRig.Placement(0F, 0F, 0F, 0F, 0F, 0F), 1F, 1F, frame,
                TransmitterPoses.sticks(player.getUUID()), controls);
        graphics.flush();
        pose.popPose();
        Lighting.setupForFlatItems();
    }

    /**
     * Learn mode's instructions above the hotbar: first point at a Redstone Link, then, once one is chosen (its
     * position shown), press the control to bind. A copper bar pulses on the left while waiting.
     */
    private static void drawLearnHint(GuiGraphics graphics, Font font, long now) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        var link = TransmitterLearnMode.selectedLink();
        Component line = link == null ? Component.translatable("message.create_rc.transmitter.learn_hint")
                : Component.translatable("hud.create_rc.transmitter.learn_link", link.getX(), link.getY(), link.getZ());
        Component exit = Component.translatable("hud.create_rc.transmitter.learn_exit");
        int w = Math.max(font.width(line), font.width(exit)) + 14;
        int left = (width - w) / 2;
        int top = height / 2 + 24;
        card(graphics, left, top, w, 26);
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 180.0);
        int alpha = (int) (120 + 135 * pulse);
        graphics.fill(left, top, left + 2, top + 26, alpha << 24 | 0xE0895A);
        graphics.drawString(font, line, left + 8, top + 4, link == null ? TEXT : 0xFF6BE06B, false);
        graphics.drawString(font, exit, left + 8, top + 15, MUTED, false);
    }

    /** The Linked Controller's six keys, as on its own overlay: W A S D on the left, Space and Shift on the right. */
    private static void drawLinked(GuiGraphics graphics, Font font, Collection<Integer> pressed) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int cardW = 74;
        int cardH = 36;
        int left = (width - cardW) / 2;
        int top = height - 30 - cardH;
        card(graphics, left, top, cardW, cardH);
        // Create's order: up, down, left, right, jump, sneak.
        key(graphics, left + 14, top + 6, pressed.contains(0));
        key(graphics, left + 14, top + 20, pressed.contains(1));
        key(graphics, left + 4, top + 20, pressed.contains(2));
        key(graphics, left + 24, top + 20, pressed.contains(3));
        graphics.fill(left + 40, top + 6, left + 70, top + 15, pressed.contains(4) ? KEY_LIT : KEY);
        graphics.fill(left + 40, top + 20, left + 70, top + 29, pressed.contains(5) ? KEY_LIT : KEY);
    }

    private static void drawCard(GuiGraphics graphics, Font font, Component name) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int cardW = font.width(name) + 12;
        int left = (width - cardW) / 2;
        int top = height - 30 - 16;
        card(graphics, left, top, cardW, 16);
        graphics.drawString(font, name, left + 6, top + 4, MUTED, false);
    }

    private static void card(GuiGraphics graphics, int left, int top, int w, int h) {
        RenderSystem.enableBlend();
        graphics.fill(left - 1, top - 1, left + w + 1, top + h + 1, CARD_EDGE);
        graphics.fill(left, top, left + w, top + h, CARD);
    }

    private static void key(GuiGraphics graphics, int x, int y, boolean lit) {
        graphics.fill(x, y, x + 9, y + 9, lit ? KEY_LIT : KEY);
        graphics.fill(x + 1, y + 1, x + 8, y + 2, lit ? 0xFFFF6A5A : 0xFF4F4F4F);
    }

    static float clamp01(float value) {
        return Mth.clamp(value, 0F, 1F);
    }
}
