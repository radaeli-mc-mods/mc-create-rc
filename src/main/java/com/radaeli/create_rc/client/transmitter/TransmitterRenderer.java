package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterShape;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a transmitter from its part models (exported from the .bbmodel by blockbench/export-transmitter.mjs):
 * the body, the sticks tilted by their input, the antennas (each telescopic section squeezed to the length that
 * shows, a folding mast swung about its hinge) and the keypad halves (TransmitterShape). Also draws the strap's
 * ribbons. Used by the third-person layer and the first-person view.
 */
public final class TransmitterRenderer {
    private static final ResourceLocation STRAP =
            ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "textures/entity/transmitter_strap.png");
    /** Columns of the strap texture: webbing, neck pad, steel, black plastic. */
    public static final float WEBBING = 0F;
    public static final float PAD = 0.25F;
    public static final float STEEL = 0.5F;
    public static final float PLASTIC = 0.75F;
    /** Half the side of the lit cubes on an antenna's tip, whose own is 0.5: one just over it, and the halo. */
    private static final float TIP_RADIUS = 0.56F;
    private static final float HALO_RADIUS = 1.1F;

    private TransmitterRenderer() {
    }

    private static ModelResourceLocation part(TransmitterTier tier, String part, boolean lit) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID,
                "item/" + tier.modelId() + "/" + part + (lit ? "_bound" : "")));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (TransmitterTier tier : TransmitterTier.values()) {
            registerModels(event, tier);
        }
    }

    private static void registerModels(ModelEvent.RegisterAdditional event, TransmitterTier tier) {
        for (String part : tier.shape().parts()) {
            event.register(part(tier, part, false));
            event.register(part(tier, part, true));
        }
        for (TransmitterControls.Control control : TransmitterControls.of(tier)) {
            event.register(part(tier, control.part(), false));
            event.register(part(tier, control.part(), true));
        }
    }

    /**
     * Draws the transmitter at {@code placement}.
     *
     * @param unit       blocks per unit of the placement's position (1/16 in rig space, 1 in camera space)
     * @param blockScale blocks per block of the model
     * @param lit        the lit texture (the lid's light on), see TransmitterInputs.lit
     * @param beacon     how bright the antennas' tips blink, see TransmitterInputs.beacon
     * @param frame      the motion's frame, for the antennas and the keypad
     * @param sticks     left x, left y, right x, right y
     * @param controls   the controls pressed and the keypad keys lit
     */
    public static void draw(PoseStack poseStack, MultiBufferSource buffer, int light, TransmitterTier tier, boolean lit,
                            float beacon, TransmitterRig.Placement placement, float unit, float blockScale,
                            TransmitterMotion.Frame frame, float[] sticks, TransmitterControls.Pose controls) {
        TransmitterShape shape = tier.shape();
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
        poseStack.pushPose();
        poseStack.translate(placement.x() * unit, placement.y() * unit, placement.z() * unit);
        poseStack.mulPose(Axis.ZP.rotationDegrees(placement.roll()));
        poseStack.mulPose(Axis.YP.rotationDegrees(placement.yaw()));
        poseStack.mulPose(Axis.XP.rotationDegrees(placement.pitch()));
        poseStack.scale(blockScale, blockScale, blockScale);
        poseStack.translate(-TransmitterRig.PIVOT[0] / 16F, -TransmitterRig.PIVOT[1] / 16F, -TransmitterRig.PIVOT[2] / 16F);

        model(poseStack, consumer, tier, "body", lit, light);
        // A closed case hides its controls: they are not drawn at all.
        boolean shut = shape.hasKeypad() && frame.keypad() <= 0F;
        for (TransmitterControls.Control control : shut ? List.<TransmitterControls.Control>of() : TransmitterControls.of(tier)) {
            control(poseStack, consumer, tier, control, controls.press(control.input()), lit, light);
        }
        for (TransmitterShape.Stick stick : shut ? List.<TransmitterShape.Stick>of() : shape.sticks()) {
            String click = TransmitterControls.clickOf(tier, stick.part());
            float pressed = click == null ? 0F : controls.press(click);
            poseStack.pushPose();
            poseStack.translate(0F, -TransmitterControls.KEY_TRAVEL * pressed / 16F, 0F);
            stick(poseStack, consumer, tier, stick.part(), stick.pivot(), sticks[stick.input() * 2],
                    sticks[stick.input() * 2 + 1], lit, light);
            poseStack.popPose();
        }
        antenna(poseStack, consumer, tier, shape.rightAntenna(), frame.antenna(), frame.casing().whip(), lit, light);
        antenna(poseStack, consumer, tier, shape.leftAntenna(), frame.antennaLeft(), frame.casing().whip(), lit, light);
        TransmitterShape.Keypad keypad = shape.keypad();
        if (keypad != null) {
            poseStack.pushPose();
            turnAbout(poseStack, Axis.XP, keypad.hinge(), keypad.angle(frame.keypad()));
            model(poseStack, consumer, tier, keypad.part(), lit, light);
            if (shape.button() != null) {
                poseStack.pushPose();
                poseStack.translate(0F, -frame.casing().button() / 16F, 0F);
                model(poseStack, consumer, tier, shape.button().part(), lit, light);
                poseStack.popPose();
            }
            if (!shut) {
                model(poseStack, consumer, tier, keypad.keys(), lit, light);
                TransmitterControls.keypad(poseStack, buffer, tier, keypad, controls);
            }
            poseStack.popPose();
        }

        // The strap's lugs, at both rear corners of the top edge (not in the item model, which has no strap).
        VertexConsumer steel = buffer.getBuffer(RenderType.entityCutoutNoCull(STRAP));
        for (boolean right : new boolean[]{false, true}) {
            for (float[][] box : shape.lug(right)) {
                box(steel, poseStack.last(), corners(box[0], box[1], 1F / 16F), STEEL, light);
            }
        }
        tips(poseStack, buffer, shape, frame, Math.max(frame.casing().tips(), beacon));
        poseStack.popPose();
    }

    /**
     * The light of the antennas' tips. Drawn as the eyes of a spider are: at full brightness, added to what is behind
     * it, and by the shader packs' emissive program (Iris' {@code gbuffers_spidereyes}).
     */
    private static final RenderType LIGHT = RenderType.eyes(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));

    /** Gives the light a buffer of its own, which is drawn after the model's: it does not write depth. */
    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(LIGHT);
    }

    /** The light of the T3's antenna tips, {@code strength} 0 to 1: the tip itself, and a faint halo around it. */
    private static void tips(PoseStack poseStack, MultiBufferSource buffer, TransmitterShape shape,
                             TransmitterMotion.Frame frame, float strength) {
        if (strength <= 0.01F) {
            return;
        }
        VertexConsumer light = buffer.getBuffer(LIGHT);
        for (boolean right : new boolean[]{false, true}) {
            if (shape.antenna(right) instanceof TransmitterShape.Telescopic antenna) {
                float[] tip = antenna.grab(right ? frame.antenna() : frame.antennaLeft());
                poseStack.pushPose();
                turnAbout(poseStack, Axis.XP, new float[]{antenna.x(), antenna.y(), antenna.baseZ()}, frame.casing().whip());
                light(poseStack.last(), light, tip, TIP_RADIUS, strength);
                light(poseStack.last(), light, tip, HALO_RADIUS, 0.18F * strength);
                poseStack.popPose();
            }
        }
    }

    /** A cube of ender light around {@code centre}, in model pixels. The light is added, so its color is its strength. */
    private static void light(PoseStack.Pose pose, VertexConsumer consumer, float[] centre, float radius, float strength) {
        int red = (int) (0x8C * strength);
        int green = (int) (0xF4 * strength);
        int blue = (int) (0xE2 * strength);
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            for (int side = 0; side < 2; side++) {
                for (int k = 0; k < 4; k++) {
                    int corner = side == 0 ? 3 - k : k; // counter-clockwise from outside
                    float[] p = new float[3];
                    p[axis] = centre[axis] + (side == 0 ? -radius : radius);
                    p[u] = centre[u] + (corner == 1 || corner == 2 ? radius : -radius);
                    p[v] = centre[v] + (corner >= 2 ? radius : -radius);
                    consumer.addVertex(pose, p[0] / 16F, p[1] / 16F, p[2] / 16F)
                            .setColor(red, green, blue, 0xFF).setUv(0.5F, 0.5F)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                            .setNormal(pose, 0F, 1F, 0F);
                }
            }
        }
    }

    /** An antenna's parts, which are exported shifted along z: each is moved back first (innermost). */
    private static void antenna(PoseStack poseStack, VertexConsumer consumer, TransmitterTier tier,
                                TransmitterShape.Antenna antenna, float extension, float whip, boolean lit, int light) {
        float shift = TransmitterRig.ANTENNA_MODEL_SHIFT / 16F;
        if (antenna instanceof TransmitterShape.Telescopic telescopic) {
            List<String> parts = telescopic.parts();
            poseStack.pushPose();
            if (whip != 0F) {
                turnAbout(poseStack, Axis.XP, new float[]{telescopic.x(), telescopic.y(), telescopic.baseZ()}, whip);
            }
            for (int k = 0; k < telescopic.sections(); k++) {
                float[] section = telescopic.sectionTransform(k, extension);
                if (section[2] <= 0F) {
                    continue; // inside the one before it
                }
                poseStack.pushPose();
                poseStack.translate(0F, 0F, section[0] / 16F);
                poseStack.scale(1F, 1F, section[2]);
                poseStack.translate(0F, 0F, -section[1] / 16F - shift);
                model(poseStack, consumer, tier, parts.get(k), lit, light);
                poseStack.popPose();
            }
            poseStack.pushPose();
            poseStack.translate(0F, 0F, telescopic.tipShift(extension) / 16F - shift);
            model(poseStack, consumer, tier, parts.get(parts.size() - 1), lit, light);
            poseStack.popPose();
            poseStack.popPose();
        } else if (antenna instanceof TransmitterShape.Folding folding) {
            poseStack.pushPose();
            turnAbout(poseStack, Axis.ZP, folding.hinge(), folding.angle(extension));
            poseStack.translate(0F, 0F, -shift);
            model(poseStack, consumer, tier, folding.part(), lit, light);
            poseStack.popPose();
        }
    }

    /** Turns the pose {@code degrees} about an axis through {@code pivot} (model pixels). */
    private static void turnAbout(PoseStack poseStack, Axis axis, float[] pivot, float degrees) {
        if (degrees == 0F) {
            return;
        }
        poseStack.translate(pivot[0] / 16F, pivot[1] / 16F, pivot[2] / 16F);
        poseStack.mulPose(axis.rotationDegrees(degrees));
        poseStack.translate(-pivot[0] / 16F, -pivot[1] / 16F, -pivot[2] / 16F);
    }

    private static void stick(PoseStack poseStack, VertexConsumer consumer, TransmitterTier tier, String part,
                              float[] pivot, float x, float y, boolean lit, int light) {
        float[] rotation = TransmitterRig.stickRotation(x, y);
        poseStack.pushPose();
        poseStack.translate(pivot[0] / 16F, pivot[1] / 16F, pivot[2] / 16F);
        poseStack.mulPose(Axis.XP.rotationDegrees(rotation[0]));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rotation[1]));
        poseStack.translate(-pivot[0] / 16F, -pivot[1] / 16F, -pivot[2] / 16F);
        model(poseStack, consumer, tier, part, lit, light);
        poseStack.popPose();
    }

    /**
     * One control of the body, moved by how far it is pressed: keys sink, switches flip about their hinge,
     * triggers and paddles slide into the body. A pressed control glows redstone red (D7).
     */
    private static void control(PoseStack poseStack, VertexConsumer consumer, TransmitterTier tier,
                                TransmitterControls.Control control, float press, boolean lit, int light) {
        poseStack.pushPose();
        switch (control.kind()) {
            case KEY -> poseStack.translate(0F, -TransmitterControls.KEY_TRAVEL * press / 16F, 0F);
            case TRIGGER -> poseStack.translate(0F, 0F, TransmitterControls.TRIGGER_TRAVEL * press / 16F);
            case PADDLE -> poseStack.translate(0F, 0F, TransmitterControls.PADDLE_TRAVEL * press / 16F);
            case SWITCH -> {
                float[] pivot = control.pivot();
                poseStack.translate(pivot[0] / 16F, pivot[1] / 16F, pivot[2] / 16F);
                poseStack.mulPose(Axis.XP.rotationDegrees(TransmitterControls.SWITCH_THROW * press));
                poseStack.translate(-pivot[0] / 16F, -pivot[1] / 16F, -pivot[2] / 16F);
            }
        }
        // Keys and switches light once they are down; triggers as soon as they are pulled.
        float glow = control.kind() == TransmitterControls.Kind.TRIGGER ? Math.min(1F, press * 4F)
                : press > 0.5F ? 1F : 0F;
        if (glow > 0F) {
            model(poseStack, consumer, tier, control.part(), lit, LightTexture.FULL_BRIGHT, 1F, 1F - 0.75F * glow,
                    1F - 0.8F * glow);
        } else {
            model(poseStack, consumer, tier, control.part(), lit, light);
        }
        poseStack.popPose();
    }

    private static void model(PoseStack poseStack, VertexConsumer consumer, TransmitterTier tier, String part,
                              boolean lit, int light) {
        model(poseStack, consumer, tier, part, lit, light, 1F, 1F, 1F);
    }

    private static void model(PoseStack poseStack, VertexConsumer consumer, TransmitterTier tier, String part,
                              boolean lit, int light, float r, float g, float b) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(part(tier, part, lit));
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), consumer, null,
                model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
    }

    /* The strap. */

    /**
     * A strap band through {@code points}, lying on a surface facing {@code normal}, {@code thickness} thick (0 for
     * a flat ribbon), in the pose's units.
     */
    public record Ribbon(List<float[]> points, float[] normal, float width, float thickness, float column) {
        public static Ribbon of(float[] normal, float width, float thickness, float column, float[]... points) {
            return new Ribbon(new ArrayList<>(List.of(points)), normal, width, thickness, column);
        }
    }

    /** A small box of the strap (snap hook, sewn loop, buckle), {@code length} along {@code along}. */
    public record Block(float[] center, float[] along, float[] normal, float length, float width, float thickness,
                        float column) {
    }

    /** The parts of a strap, drawn by {@link #strap}. */
    public record Strap(List<Ribbon> ribbons, List<Block> blocks) {
        public Strap() {
            this(new ArrayList<>(), new ArrayList<>());
        }
    }

    /**
     * Adds one end of the strap, from the snap hook on the lug's ring at {@code hook} to {@code to}: the hook, the
     * sewn loop of the webbing, the webbing itself, and its slide buckle. {@code pixel} is the pose's units per
     * player pixel; the webbing lies on a surface facing {@code normal}.
     */
    public static void strapEnd(Strap strap, float[] hook, float[] to, float[] normal, float pixel) {
        float[] d = sub(to, hook);
        float length = length(d);
        if (length < 1.0E-4F) {
            return;
        }
        float[] dir = {d[0] / length, d[1] / length, d[2] / length};
        float hookLength = Math.min(TransmitterRig.SNAP_HOOK_LENGTH * pixel, length * 0.3F);
        float[] loopStart = along(hook, dir, hookLength);
        float loopLength = Math.min(TransmitterRig.LOOP_LENGTH * pixel, length * 0.2F);
        strap.blocks().add(new Block(along(hook, dir, hookLength / 2F), dir, normal, hookLength, 0.55F * pixel,
                0.4F * pixel, STEEL));
        strap.blocks().add(new Block(along(loopStart, dir, loopLength / 2F), dir, normal, loopLength,
                TransmitterRig.WEBBING_WIDTH * pixel, TransmitterRig.WEBBING_THICKNESS * 2.4F * pixel, WEBBING));
        strap.ribbons().add(Ribbon.of(normal, TransmitterRig.WEBBING_WIDTH * pixel,
                TransmitterRig.WEBBING_THICKNESS * pixel, WEBBING, loopStart, to));
        float[] buckle = lerp(loopStart, to, TransmitterRig.BUCKLE_AT);
        strap.blocks().add(new Block(buckle, dir, normal, 1F * pixel, (TransmitterRig.WEBBING_WIDTH + 0.45F) * pixel,
                0.55F * pixel, PLASTIC));
    }

    /** Draws a strap's bands and boxes with the strap texture; see {@link #ribbons}. */
    public static void strap(PoseStack poseStack, MultiBufferSource buffer, int light, float texelsPerUnit, Strap strap) {
        ribbons(poseStack, buffer, light, texelsPerUnit, strap.ribbons());
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(STRAP));
        for (Block block : strap.blocks()) {
            float[] side = TransmitterRig.ribbonSide(new float[3], block.along(), block.normal());
            float[] up = cross(side, block.along());
            float[][] corners = new float[8][];
            for (int i = 0; i < 8; i++) {
                float a = ((i & 1) == 0 ? -0.5F : 0.5F) * block.length();
                float w = ((i & 2) == 0 ? -0.5F : 0.5F) * block.width();
                float t = ((i & 4) == 0 ? -0.5F : 0.5F) * block.thickness();
                corners[i] = new float[]{block.center()[0] + block.along()[0] * a + side[0] * w + up[0] * t,
                        block.center()[1] + block.along()[1] * a + side[1] * w + up[1] * t,
                        block.center()[2] + block.along()[2] * a + side[2] * w + up[2] * t};
            }
            box(consumer, poseStack.last(), corners, block.column(), light);
        }
    }

    /** The 8 corners of an axis-aligned box (bit 0 x, bit 1 y, bit 2 z), scaled. */
    private static float[][] corners(float[] from, float[] to, float scale) {
        float[][] corners = new float[8][];
        for (int i = 0; i < 8; i++) {
            corners[i] = new float[]{((i & 1) == 0 ? from[0] : to[0]) * scale, ((i & 2) == 0 ? from[1] : to[1]) * scale,
                    ((i & 4) == 0 ? from[2] : to[2]) * scale};
        }
        return corners;
    }

    /** The faces of a box by its corners (bit 0, 1 and 2 of the index pick the far side of each axis). */
    private static final int[][] FACES = {{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2},
            {4, 6, 7, 5}};

    private static void box(VertexConsumer consumer, PoseStack.Pose pose, float[][] corners, float column, int light) {
        float[] centre = new float[3];
        for (float[] c : corners) {
            for (int k = 0; k < 3; k++) {
                centre[k] += c[k] / 8F;
            }
        }
        float u1 = column + 0.25F / 16F;
        float u2 = column + 0.25F - 0.25F / 16F;
        float[][] uv = {{u1, 0.1F}, {u2, 0.1F}, {u2, 0.3F}, {u1, 0.3F}};
        for (int[] face : FACES) {
            float[] n = new float[3];
            for (int i : face) {
                for (int k = 0; k < 3; k++) {
                    n[k] += corners[i][k] / 4F;
                }
            }
            n = normalized(sub(n, centre));
            for (int j = 0; j < 4; j++) {
                float[] c = corners[face[j]];
                vertex(consumer, pose, c[0], c[1], c[2], uv[j][0], uv[j][1], light, n);
            }
        }
    }

    /**
     * Draws strap ribbons, double-sided, with the strap texture. {@code texelsPerUnit} turns the ribbon's
     * length into texture rows, so the weave keeps its size.
     */
    public static void ribbons(PoseStack poseStack, MultiBufferSource buffer, int light, float texelsPerUnit,
                               List<Ribbon> ribbons) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(STRAP));
        PoseStack.Pose pose = poseStack.last();
        for (Ribbon ribbon : ribbons) {
            float v = 0F;
            for (int i = 0; i + 1 < ribbon.points().size(); i++) {
                float[] a = ribbon.points().get(i);
                float[] b = ribbon.points().get(i + 1);
                float[] side = TransmitterRig.ribbonSide(a, b, ribbon.normal());
                float h = ribbon.width() / 2F;
                float length = (float) Math.sqrt(sq(b[0] - a[0]) + sq(b[1] - a[1]) + sq(b[2] - a[2]));
                float v2 = v + length * texelsPerUnit / 16F;
                float u1 = ribbon.column();
                float u2 = u1 + 0.25F;
                float[] n = normal(a, b, side);
                float va = v % 1F;
                float vb = va + (v2 - v);
                float t = ribbon.thickness() / 2F;
                for (float layer : t > 0F ? new float[]{-t, t} : new float[]{0F}) {
                    float[] o = {n[0] * layer, n[1] * layer, n[2] * layer};
                    float[] faceNormal = layer < 0F ? new float[]{-n[0], -n[1], -n[2]} : n;
                    quad(consumer, pose, light, faceNormal, u1, u2, va, vb,
                            offset(a, side, -h, o), offset(a, side, h, o), offset(b, side, h, o), offset(b, side, -h, o));
                }
                if (t > 0F) {
                    // The band's edges, from the outer texel of the column.
                    for (float edge : new float[]{-h, h}) {
                        float[] in = {n[0] * -t, n[1] * -t, n[2] * -t};
                        float[] out = {n[0] * t, n[1] * t, n[2] * t};
                        float sign = Math.signum(edge);
                        float[] edgeNormal = {side[0] * sign, side[1] * sign, side[2] * sign};
                        float eu = edge < 0F ? u1 : u2 - 1F / 16F;
                        quad(consumer, pose, light, edgeNormal, eu, eu + 1F / 64F, va, vb,
                                offset(a, side, edge, in), offset(a, side, edge, out), offset(b, side, edge, out),
                                offset(b, side, edge, in));
                    }
                }
                v = v2;
            }
        }
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, int light, float[] n, float u1, float u2,
                             float va, float vb, float[] p1, float[] p2, float[] p3, float[] p4) {
        vertex(consumer, pose, p1[0], p1[1], p1[2], u1, va, light, n);
        vertex(consumer, pose, p2[0], p2[1], p2[2], u2, va, light, n);
        vertex(consumer, pose, p3[0], p3[1], p3[2], u2, vb, light, n);
        vertex(consumer, pose, p4[0], p4[1], p4[2], u1, vb, light, n);
    }

    private static float[] offset(float[] p, float[] side, float amount, float[] extra) {
        return new float[]{p[0] + side[0] * amount + extra[0], p[1] + side[1] * amount + extra[1],
                p[2] + side[2] * amount + extra[2]};
    }

    private static float[] sub(float[] a, float[] b) {
        return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float length(float[] v) {
        return (float) Math.sqrt(sq(v[0]) + sq(v[1]) + sq(v[2]));
    }

    private static float[] normalized(float[] v) {
        float l = length(v);
        return l < 1.0E-6F ? new float[]{0F, 1F, 0F} : new float[]{v[0] / l, v[1] / l, v[2] / l};
    }

    private static float[] along(float[] p, float[] dir, float amount) {
        return new float[]{p[0] + dir[0] * amount, p[1] + dir[1] * amount, p[2] + dir[2] * amount};
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float[] normal(float[] a, float[] b, float[] side) {
        float[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float[] n = {d[1] * side[2] - d[2] * side[1], d[2] * side[0] - d[0] * side[2], d[0] * side[1] - d[1] * side[0]};
        float length = (float) Math.sqrt(sq(n[0]) + sq(n[1]) + sq(n[2]));
        return length < 1.0E-5F ? new float[]{0F, 0F, -1F} : new float[]{n[0] / length, n[1] / length, n[2] / length};
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int light, float[] n) {
        consumer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, n[0], n[1], n[2]);
    }

    private static float sq(float v) {
        return v * v;
    }
}
