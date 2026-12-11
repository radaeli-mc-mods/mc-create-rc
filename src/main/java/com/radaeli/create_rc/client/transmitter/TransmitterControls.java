package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * The controls of each transmitter's body as the renderer moves them (DESIGN-CONTROLE D5, D7): flat keys sink half
 * a texel and light up in redstone red, switches flip from 22.5° towards the player to 22.5° away, triggers slide
 * into the body by up to 0.75 with their value and paddles by 0.5. Each control is its own model, exported by
 * blockbench/export-transmitter.mjs, named after its cube.
 *
 * <p>Also draws what the textures cannot: the keys of the T3 keypad that are held (lit in place, the row does not
 * sink) and the signal bars of the small screen on the lid, from the link the player's view has.
 */
public final class TransmitterControls {
    public enum Kind { KEY, SWITCH, TRIGGER, PADDLE }

    /**
     * One control.
     *
     * @param part  the cube and model name ({@code btn_*}, {@code trig_*})
     * @param input the input id of the control layout it shows
     * @param pivot for a switch, its hinge (the cube's rotation origin), in model pixels
     */
    public record Control(String part, String input, Kind kind, float[] pivot) {
    }

    /** What the controls show this frame. */
    public interface Pose {
        /** How far the control of {@code input} is pressed or pulled, 0..1. */
        float press(String input);

        /** Whether keypad key {@code key} (1..40) is held. */
        boolean keypad(int key);

        /** Signal bars on the lid's screen, 0..4, or -1 to leave the screen as the texture has it. */
        int bars();

        Pose REST = new Pose() {
            @Override
            public float press(String input) {
                return 0F;
            }

            @Override
            public boolean keypad(int key) {
                return false;
            }

            @Override
            public int bars() {
                return -1;
            }
        };
    }

    /** Degrees a switch turns when thrown: from +22.5 to -22.5 about x. */
    static final float SWITCH_THROW = -45F;
    static final float KEY_TRAVEL = 0.5F;
    static final float TRIGGER_TRAVEL = 0.75F;
    static final float PADDLE_TRAVEL = 0.5F;

    private static final List<Control> BASIC = List.of(
            sw("btn_q", "q", 3.5F, 4.5F), sw("btn_shift", "shift", 5.5F, 4.5F),
            sw("btn_space", "space", 10.5F, 4.5F), sw("btn_e", "e", 12.5F, 4.5F),
            key("w"), key("a"), key("s"), key("d"));

    private static final List<Control> INTERMEDIATE = List.of(
            sw("btn_m1", "m1", 3.5F, 3.5F), sw("btn_lb", "lb", 5.5F, 3.5F),
            sw("btn_rb", "rb", 10.5F, 3.5F), sw("btn_m2", "m2", 12.5F, 3.5F),
            new Control("trig_left", "trigger_left", Kind.TRIGGER, null),
            new Control("trig_right", "trigger_right", Kind.TRIGGER, null),
            key("dpad_up"), key("dpad_left"), key("dpad_down"), key("dpad_right"),
            key("face_up"), key("face_left"), key("face_down"), key("face_right"),
            key("select"), key("start"));

    private static final List<Control> ADVANCED = concat(INTERMEDIATE, List.of(
            sw("btn_c1", "c1", 7.5F, 3.5F), sw("btn_c2", "c2", 8.5F, 3.5F),
            new Control("btn_paddle_1", "paddle_1", Kind.PADDLE, null),
            new Control("btn_paddle_2", "paddle_2", Kind.PADDLE, null),
            key("fn1"), key("fn2")));

    /** The lid's screen per tier: its corner (x, z) in model pixels, and texels of the bound texture to paint with. */
    private record Screen(float x, float z, int[] background, int[] bar, int[] lit) {
    }

    private static final Screen BASIC_SCREEN = new Screen(6F, 9F, new int[]{4, 5}, new int[]{7, 5}, new int[]{6, 1});
    private static final Screen BODY_SCREEN = new Screen(7F, 7F, new int[]{6, 4}, new int[]{8, 4}, new int[]{7, 2});
    /** Bar heights left to right, as painted in the textures. */
    private static final int[] BAR_HEIGHTS = {1, 1, 2, 2};
    private static final float TEXTURE_SIZE = 64F;
    /** Height of the lid, and of the top of a keypad row, in model pixels. */
    private static final float LID_Y = 4F;
    private static final float KEYPAD_TOP = 2F;

    private TransmitterControls() {
    }

    private static Control sw(String part, String input, float x, float z) {
        return new Control(part, input, Kind.SWITCH, new float[]{x, 4F, z});
    }

    private static Control key(String input) {
        return new Control("btn_" + input, input, Kind.KEY, null);
    }

    private static List<Control> concat(List<Control> a, List<Control> b) {
        java.util.ArrayList<Control> all = new java.util.ArrayList<>(a);
        all.addAll(b);
        return List.copyOf(all);
    }

    public static List<Control> of(TransmitterTier tier) {
        return switch (tier) {
            case BASIC -> BASIC;
            case INTERMEDIATE -> INTERMEDIATE;
            case ADVANCED -> ADVANCED;
        };
    }

    /** The input id a stick's click is, for the sticks that have one (T2 and T3). */
    static String clickOf(TransmitterTier tier, String stickPart) {
        if (tier == TransmitterTier.BASIC) {
            return null;
        }
        return stickPart.endsWith("_l") ? "l3" : stickPart.endsWith("_r") ? "r3" : null;
    }

    private static ResourceLocation boundTexture(TransmitterTier tier) {
        return ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "textures/item/" + tier.modelId() + "_bound.png");
    }

    /** The signal bars over the lid's screen, in the model's own space. */
    static void screen(PoseStack poseStack, MultiBufferSource buffer, TransmitterTier tier, int bars) {
        if (bars < 0) {
            return;
        }
        Screen screen = tier == TransmitterTier.BASIC ? BASIC_SCREEN : BODY_SCREEN;
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(boundTexture(tier)));
        PoseStack.Pose pose = poseStack.last();
        float y = (LID_Y + 0.01F) / 16F;
        texel(consumer, pose, screen.background(), screen.x(), screen.z(), screen.x() + 4F, screen.z() + 2F, y);
        float y2 = (LID_Y + 0.02F) / 16F;
        for (int i = 0; i < Math.min(bars, BAR_HEIGHTS.length); i++) {
            float bottom = screen.z() + 2F;
            texel(consumer, pose, screen.bar(), screen.x() + i, bottom - BAR_HEIGHTS[i], screen.x() + i + 1F, bottom, y2);
        }
    }

    /**
     * Lights the held keys of one keypad half, drawn in that half's pose (it is modelled open). Keys are 1 texel
     * wide with a dark texel between them: columns at 0, 2, 4, 6 from the half's outer edge, rows 2 apart from z 4.
     */
    static void keypad(PoseStack poseStack, MultiBufferSource buffer, TransmitterTier tier, boolean left, Pose controls) {
        Screen screen = tier == TransmitterTier.BASIC ? BASIC_SCREEN : BODY_SCREEN;
        VertexConsumer consumer = null;
        float y = (KEYPAD_TOP + 0.01F) / 16F;
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 4; column++) {
                int key = row * 8 + (left ? column : column + 4) + 1;
                if (!controls.keypad(key)) {
                    continue;
                }
                if (consumer == null) {
                    consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(boundTexture(tier)));
                }
                float x = left ? -7.5F + column * 2F : 16.5F + column * 2F;
                float z = 4F + row * 2F;
                texel(consumer, poseStack.last(), screen.lit(), x, z, x + 1F, z + 1F, y);
            }
        }
    }

    /** A flat, upward facing quad from (x1, z1) to (x2, z2) at height {@code y}, painted with one texel. */
    private static void texel(VertexConsumer consumer, PoseStack.Pose pose, int[] texel, float x1, float z1, float x2,
                              float z2, float y) {
        float u = (texel[0] + 0.5F) / TEXTURE_SIZE;
        float v = (texel[1] + 0.5F) / TEXTURE_SIZE;
        float[][] corners = {{x1, z1}, {x1, z2}, {x2, z2}, {x2, z1}};
        for (float[] c : corners) {
            consumer.addVertex(pose, c[0] / 16F, y, c[1] / 16F).setColor(255, 255, 255, 255).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0F, 1F, 0F);
        }
    }
}
