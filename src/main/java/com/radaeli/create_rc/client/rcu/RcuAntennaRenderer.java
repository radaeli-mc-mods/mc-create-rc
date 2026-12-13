package com.radaeli.create_rc.client.rcu;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.gps.GpsReadout;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.rcu.DipoleMotion;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3d;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws the antenna installed in an RCU on top of its status dome, one model per tier (blockbench/rcu-antennas.mjs),
 * and animates the change: the old antenna lifts out and shrinks away, the new one drops into its socket with a
 * small overshoot, and the LED blinks three times once it is seated. The tier comes from the block state
 * ({@link RemoteControlUnitBlock#ANTENNA}), so a client that sees the block change animates, and one that loads it
 * already fitted shows it at rest.
 *
 * <p>The LED stays lit while the RCU is powered (someone pilots it). The aether antenna's three rings float around
 * the mast, turning and bobbing.
 *
 * <p>It also draws the RCU's two dipoles, which sink into the crown while an antenna is installed
 * ({@link DipoleMotion}), and the needle of the GPS compass, whose case is part of the block model: the needle points
 * to world north, through the rotation of the sublevel the RCU rides on, and swings there smoothly.
 */
public final class RcuAntennaRenderer implements BlockEntityRenderer<RemoteControlUnitBlockEntity> {
    /** Ticks for the old antenna to lift out, for the new one to drop in, and for the LED's three blinks. */
    static final float REMOVE_TICKS = 6F;
    static final float INSERT_TICKS = 10F;
    static final float BLINK_TICKS = 18F;
    /** How high above its socket a new antenna starts, and how high an old one lifts, in model pixels. */
    private static final float DROP_HEIGHT = 5F;
    /** The pivot of the lift and drop scale: the centre of the dome's top. */
    private static final float[] SOCKET = {8F, 14F, 8F};
    /** The centre of the GPS dial, about which the needle turns, in model pixels. */
    private static final float[] DIAL = {12.5F, 13.5F, 12.5F};
    /** How quickly the needle closes on north, per tick. */
    private static final double NEEDLE_RATE = 0.3;
    /** Heights of the aether rings, in model pixels. */
    private static final float[] RING_HEIGHTS = {19.5F, 22.5F, 25.5F};

    private static final Map<RemoteControlUnitBlockEntity, Fitting> FITTINGS = new WeakHashMap<>();

    /** What this client last saw fitted on one RCU, and when it changed (game ticks). */
    private static final class Fitting {
        int current;
        int previous;
        double changedAt = Double.NEGATIVE_INFINITY;
        boolean retracted;
        double retractedAt = Double.NEGATIVE_INFINITY;
        /** Where the needle points, degrees as {@link Axis#YP} turns it; NaN until first drawn. */
        double needle = Double.NaN;
        double needleAt;

        Fitting(int current, boolean retracted) {
            this.current = current;
            this.retracted = retracted;
        }
    }

    public RcuAntennaRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "block/" + name));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (int tier = 1; tier <= 4; tier++) {
            event.register(model("rcu_antenna_t" + tier));
            event.register(model("rcu_antenna_t" + tier + "_led"));
        }
        event.register(model("rcu_antenna_t4_ring"));
        event.register(model("rcu_dipoles"));
        event.register(model("rcu_gps_needle"));
    }

    @Override
    public void render(RemoteControlUnitBlockEntity unit, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int light, int overlay) {
        if (unit.getLevel() == null) {
            return;
        }
        BlockState state = unit.getBlockState();
        if (!state.hasProperty(RemoteControlUnitBlock.ANTENNA)) {
            return;
        }
        int tier = state.getValue(RemoteControlUnitBlock.ANTENNA);
        boolean gps = state.getValue(RemoteControlUnitBlock.GPS);
        boolean retracted = DipoleMotion.retracted(tier);
        double now = unit.getLevel().getGameTime() + partialTick;
        Fitting fitting = FITTINGS.computeIfAbsent(unit, key -> new Fitting(tier, retracted));
        if (fitting.current != tier) {
            fitting.previous = fitting.current;
            fitting.current = tier;
            fitting.changedAt = now;
        }
        if (fitting.retracted != retracted) {
            fitting.retracted = retracted;
            fitting.retractedAt = now;
        }
        float age = (float) (now - fitting.changedAt);
        boolean powered = state.hasProperty(RemoteControlUnitBlock.POWERED) && state.getValue(RemoteControlUnitBlock.POWERED);
        drawChange(poseStack, buffer, fitting.previous, tier, age, powered, now, light);
        drawDipoles(poseStack, buffer, DipoleMotion.extension(retracted, (float) (now - fitting.retractedAt)), light);
        if (gps) {
            drawNeedle(poseStack, buffer, (float) needle(unit, fitting, now, partialTick), light);
        }
    }

    /**
     * The needle's turn this frame: towards world north as seen from the RCU, which on a sublevel means through the
     * sublevel's rotation, closing on it a little every frame.
     */
    private static double needle(RemoteControlUnitBlockEntity unit, Fitting fitting, double now, float partialTick) {
        Vector3d north = new Vector3d(0, 0, -1);
        SubLevel subLevel = Sable.HELPER.getContaining(unit.getLevel(), unit.getBlockPos());
        if (subLevel instanceof ClientSubLevel client && client.isFinalized()) {
            client.renderPose(partialTick).orientation().transformInverse(north);
        }
        // Turning the needle by -bearing about +Y lays it along the bearing of local north.
        double target = -GpsReadout.bearing(north.x, north.z);
        if (Double.isNaN(fitting.needle)) {
            fitting.needle = target;
        } else {
            double ticks = Mth.clamp(now - fitting.needleAt, 0.0, 5.0);
            double gap = Mth.wrapDegrees(target - fitting.needle);
            fitting.needle += gap * (1.0 - Math.exp(-ticks * NEEDLE_RATE));
        }
        fitting.needleAt = now;
        return fitting.needle;
    }

    /** The two dipoles, {@code extension} of the way out of the crown (see {@link DipoleMotion}). */
    public static void drawDipoles(PoseStack poseStack, MultiBufferSource buffer, float extension, int light) {
        if (extension <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0F, -DipoleMotion.drop(extension) / 16F, 0F);
        render(poseStack, buffer.getBuffer(Sheets.cutoutBlockSheet()), "rcu_dipoles", light, 1F, 1F, 1F);
        poseStack.popPose();
    }

    /** The GPS needle, turned {@code degrees} about the dial's centre (0 points north on the block). */
    public static void drawNeedle(PoseStack poseStack, MultiBufferSource buffer, float degrees, int light) {
        poseStack.pushPose();
        poseStack.translate(DIAL[0] / 16F, DIAL[1] / 16F, DIAL[2] / 16F);
        poseStack.mulPose(Axis.YP.rotationDegrees(degrees));
        poseStack.translate(-DIAL[0] / 16F, -DIAL[1] / 16F, -DIAL[2] / 16F);
        render(poseStack, buffer.getBuffer(Sheets.cutoutBlockSheet()), "rcu_gps_needle", light, 1F, 1F, 1F);
        poseStack.popPose();
    }

    /**
     * The antenna {@code tier} as it is {@code age} ticks after replacing {@code previous} (0 = none): the old one
     * lifting out, the new one dropping in, the LED blinking, then at rest with the LED showing {@code powered}.
     * Also used by the upgrades screen's preview, in GUI space.
     */
    public static void drawChange(PoseStack poseStack, MultiBufferSource buffer, int previous, int tier, float age,
                                  boolean powered, double now, int light) {
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
        float delay = 0F;
        if (previous > 0 && age < REMOVE_TICKS) {
            float out = ease(age / REMOVE_TICKS);
            draw(poseStack, consumer, previous, out * DROP_HEIGHT, 1F - out, false, now, light);
        }
        if (previous > 0 && age < REMOVE_TICKS + INSERT_TICKS + BLINK_TICKS) {
            delay = REMOVE_TICKS;
        }
        if (tier == 0) {
            return;
        }
        float insert = (age - delay) / INSERT_TICKS;
        if (insert < 0F) {
            return;
        }
        float seated = insert >= 1F ? 1F : backOut(insert);
        float scale = insert >= 1F ? 1F : 0.6F + 0.4F * ease(insert);
        float blink = age - delay - INSERT_TICKS;
        boolean led = blink >= 0F && blink < BLINK_TICKS ? (int) (blink / 3F) % 2 == 0 : powered;
        draw(poseStack, consumer, tier, (1F - seated) * DROP_HEIGHT, scale, led, now, light);
    }

    /** One antenna, {@code lift} pixels above its socket and scaled about it. */
    private static void draw(PoseStack poseStack, VertexConsumer consumer, int tier, float lift, float scale,
                             boolean led, double now, int light) {
        if (scale <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(SOCKET[0] / 16F, (SOCKET[1] + lift) / 16F, SOCKET[2] / 16F);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-SOCKET[0] / 16F, -SOCKET[1] / 16F, -SOCKET[2] / 16F);
        render(poseStack, consumer, "rcu_antenna_t" + tier, light, 1F, 1F, 1F);
        render(poseStack, consumer, "rcu_antenna_t" + tier + "_led", led ? LightTexture.FULL_BRIGHT : light,
                led ? 1F : 0.35F, led ? 1F : 0.35F, led ? 1F : 0.35F);
        if (tier == 4) {
            for (int i = 0; i < RING_HEIGHTS.length; i++) {
                double phase = now * (0.9 + i * 0.35) + i * 40.0;
                float bob = (float) Math.sin((now + i * 13.0) * 0.12) * 0.6F;
                poseStack.pushPose();
                poseStack.translate(0.5F, (RING_HEIGHTS[i] + bob) / 16F, 0.5F);
                poseStack.mulPose(Axis.YP.rotationDegrees((float) (phase % 360.0) * (i % 2 == 0 ? 1F : -1F)));
                poseStack.translate(-0.5F, 0F, -0.5F);
                render(poseStack, consumer, "rcu_antenna_t4_ring", LightTexture.FULL_BRIGHT, 1F, 1F, 1F);
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }

    private static void render(PoseStack poseStack, VertexConsumer consumer, String name, int light, float r, float g,
                               float b) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(model(name));
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), consumer, null,
                model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
    }

    /** Smoothstep. */
    private static float ease(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    /** Ease-out with a small overshoot past 1 before settling: the antenna clicks into its socket. */
    private static float backOut(float t) {
        float c = 1.9F;
        float u = Mth.clamp(t, 0F, 1F) - 1F;
        return 1F + (c + 1F) * u * u * u + c * u * u;
    }

    @Override
    public AABB getRenderBoundingBox(RemoteControlUnitBlockEntity unit) {
        // The antennas reach almost a block above the RCU, and drop in from higher still.
        return new AABB(unit.getBlockPos()).expandTowards(0, 1.4, 0);
    }
}
