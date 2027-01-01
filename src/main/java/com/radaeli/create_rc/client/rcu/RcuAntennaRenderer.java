package com.radaeli.create_rc.client.rcu;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.rcu.AntennaMotion;
import com.radaeli.create_rc.rcu.CompassMotion;
import com.radaeli.create_rc.rcu.DipoleMotion;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.ruilib.client.animation.AnimationClock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Draws the antenna installed in an RCU on top of its status dome, one model per tier (blockbench/remote-control-unit),
 * and animates the change: the old antenna lifts out and shrinks away, the new one drops into its socket with a
 * small overshoot, and the LED blinks three times once it is seated. The tier comes from the block state
 * ({@link RemoteControlUnitBlock#ANTENNA}), so a client that sees the block change animates, and one that loads it
 * already fitted shows it at rest.
 *
 * <p>The LED stays lit while the RCU is powered (someone pilots it). The moving parts follow {@link AntennaMotion}: the
 * dish points at whoever pilots through the RCU, looked up once a second, and goes back to rest when nobody does; the
 * ender antenna's crystal floats inside a turning hoop.
 *
 * <p>It also draws the RCU's two dipoles, which sink into the crown while an antenna is installed
 * ({@link DipoleMotion}), and the two marks of the GPS, whose ring around the socket is part of the block model: they
 * swing to world north and south ({@link CompassMotion}), through the rotation of the sublevel the RCU rides on.
 *
 * <p>Everything is modelled on an RCU standing on a floor and turned with the block when it hangs on a wall or from a
 * ceiling ({@link RemoteControlUnitBlock#turn}).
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
    /** Where the dish leans, at its middle, and the crystal's middle, in model pixels. */
    private static final float DISH_PIVOT = 27F;
    private static final float CRYSTAL_MIDDLE = 25.5F;

    private static final Map<RemoteControlUnitBlockEntity, Fitting> FITTINGS = new WeakHashMap<>();

    /** What this client last saw fitted on one RCU, and when it changed ({@link AnimationClock} ticks). */
    private static final class Fitting {
        int current;
        int previous;
        double changedAt = Double.NEGATIVE_INFINITY;
        boolean retracted;
        double retractedAt = Double.NEGATIVE_INFINITY;
        final AntennaMotion.Aim aim = new AntennaMotion.Aim();
        final AntennaMotion.Rotor hoop = new AntennaMotion.Rotor();
        boolean moved;
        UUID pilot;
        final CompassMotion compass = new CompassMotion();
        boolean gps;

        Fitting(int current, boolean retracted, boolean gps) {
            this.current = current;
            this.gps = gps;
            this.retracted = retracted;
        }
    }

    /** Where the antennas' moving parts are this frame: the dish's turn and lean, and the hoop's turn. */
    public record Parts(float yaw, float pitch, float hoop) {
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
        for (String part : new String[]{"t3_yoke", "t3_dish", "t4_hoop", "t4_crystal"}) {
            event.register(model("rcu_antenna_" + part));
        }
        event.register(model("remote_control_unit_dipoles"));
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
        double now = AnimationClock.ticks();
        Fitting fitting = FITTINGS.computeIfAbsent(unit, key -> new Fitting(tier, retracted, gps));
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
        Parts parts = parts(unit, fitting, tier, age, powered, now, partialTick);
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(new Quaternionf(RemoteControlUnitBlock.turn(state.getValue(RemoteControlUnitBlock.FACING))));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        drawChange(poseStack, buffer, fitting.previous, tier, age, powered, now, light, parts);
        drawDipoles(poseStack, buffer, DipoleMotion.extension(retracted, (float) (now - fitting.retractedAt)), light);
        if (gps) {
            drawNeedle(poseStack, buffer, (float) needle(unit, fitting, now, partialTick), light);
        }
        poseStack.popPose();
        fitting.gps = gps;
    }

    /** Moves the antenna's parts to {@code now}; a client that first sees it fitted finds them already there. */
    private static Parts parts(RemoteControlUnitBlockEntity unit, Fitting fitting, int tier, float age, boolean powered,
                               double now, float partialTick) {
        float seated = seated(fitting.previous, age);
        boolean first = !fitting.moved;
        fitting.moved = true;
        UUID pilot = unit.pilot();
        if (!Objects.equals(pilot, fitting.pilot)) {
            fitting.pilot = pilot;
            fitting.aim.hurry();
        }
        if (tier == 3 && seated >= 0F && fitting.aim.due(now, unit.getBlockPos().hashCode())) {
            Vector3d player = pilot == null ? null : wayTo(pilot, unit, partialTick);
            if (pilot == null) {
                fitting.aim.turnTo(0, 0, now);
            } else if (player != null) {
                double away = Math.hypot(player.x, player.z);
                // Right above or below there is no direction to turn to, only a way to lean.
                double yaw = away < 0.3 ? fitting.aim.yaw(now) : AntennaMotion.yaw(player.x, player.z);
                double pitch = AntennaMotion.pitch(player.y, away);
                if (first) {
                    fitting.aim.place(yaw, pitch);
                } else {
                    fitting.aim.turnTo(yaw, pitch, now);
                }
            }
        }
        double speed = tier == 4 ? AntennaMotion.hoopSpeed(seated, powered) : 0.0;
        if (first) {
            fitting.hoop.run(speed);
        }
        return new Parts((float) fitting.aim.yaw(now), (float) fitting.aim.pitch(now), (float) fitting.hoop.advance(now, speed));
    }

    /**
     * From the dish to the eyes of {@code pilot}, in the axes of an RCU standing on a floor: on a sublevel, as seen
     * through its position and rotation, and then through the way the block is mounted. Null while this client does not
     * see the player, too far from here: the dish then stays where it points.
     */
    @Nullable
    private static Vector3d wayTo(UUID pilot, RemoteControlUnitBlockEntity unit, float partialTick) {
        Player player = unit.getLevel().getPlayerByUUID(pilot);
        if (player == null) {
            return null;
        }
        Vec3 eyes = player.getEyePosition(partialTick);
        if (Sable.HELPER.getContaining(unit.getLevel(), unit.getBlockPos()) instanceof ClientSubLevel riding && riding.isFinalized()) {
            eyes = riding.renderPose(partialTick).transformPositionInverse(eyes);
        }
        Vec3 middle = Vec3.atCenterOf(unit.getBlockPos());
        Vector3d way = new Vector3d(eyes.x - middle.x, eyes.y - middle.y, eyes.z - middle.z);
        return mount(unit).transformInverse(way).sub(0, DISH_PIVOT / 16.0 - 0.5, 0);
    }

    private static Quaterniond mount(RemoteControlUnitBlockEntity unit) {
        return RemoteControlUnitBlock.turn(unit.getBlockState().getValue(RemoteControlUnitBlock.FACING));
    }

    /** Ticks since the antenna clicked into its socket, {@code age} ticks after the change; negative before that. */
    public static float seated(int previous, float age) {
        return age - (previous > 0 ? REMOVE_TICKS : 0F) - INSERT_TICKS;
    }

    /**
     * The marks' turn this frame: towards world north as seen from the RCU, which means through the way it is mounted
     * and, on a sublevel, the sublevel's rotation.
     */
    private static double needle(RemoteControlUnitBlockEntity unit, Fitting fitting, double now, float partialTick) {
        Vector3d north = new Vector3d(0, 0, -1);
        Vector3d up = new Vector3d(0, 1, 0);
        if (Sable.HELPER.getContaining(unit.getLevel(), unit.getBlockPos()) instanceof ClientSubLevel riding && riding.isFinalized()) {
            riding.renderPose(partialTick).orientation().transformInverse(north);
            riding.renderPose(partialTick).orientation().transformInverse(up);
        }
        Quaterniond mount = mount(unit);
        mount.transformInverse(north);
        mount.transformInverse(up);
        double target = CompassMotion.towardsNorth(north.x, north.z, up.x, up.z);
        if (!fitting.gps) {
            fitting.compass.fit(target, now);
        }
        return fitting.compass.follow(target, now);
    }

    /** The RCU's two dipoles, {@code extension} of the way out of the crown (see {@link DipoleMotion}). */
    public static void drawDipoles(PoseStack poseStack, MultiBufferSource buffer, float extension, int light) {
        if (extension <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0F, -DipoleMotion.drop(extension) / 16F, 0F);
        render(poseStack, buffer.getBuffer(Sheets.cutoutBlockSheet()),
                "remote_control_unit_dipoles", light, 1F, 1F, 1F);
        poseStack.popPose();
    }

    /** The two marks of the GPS ring, turned {@code degrees} about the block's middle (0 points north on the block). */
    public static void drawNeedle(PoseStack poseStack, MultiBufferSource buffer, float degrees, int light) {
        poseStack.pushPose();
        turn(poseStack, degrees, 0F);
        render(poseStack, buffer.getBuffer(Sheets.cutoutBlockSheet()), "rcu_gps_needle", light, 1F, 1F, 1F);
        poseStack.popPose();
    }

    /**
     * The antenna {@code tier} as it is {@code age} ticks after replacing {@code previous} (0 = none): the old one
     * lifting out, the new one dropping in, the LED blinking, then at rest with the LED showing {@code powered}.
     * Also used by the upgrades screen, in GUI space.
     */
    public static void drawChange(PoseStack poseStack, MultiBufferSource buffer, int previous, int tier, float age,
                                  boolean powered, double now, int light, Parts parts) {
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
        float delay = 0F;
        if (previous > 0 && age < REMOVE_TICKS) {
            float out = ease(age / REMOVE_TICKS);
            draw(poseStack, consumer, previous, out * DROP_HEIGHT, 1F - out, false, now, light, parts, AntennaMotion.CRYSTAL_GROW_TICKS);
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
        draw(poseStack, consumer, tier, (1F - seated) * DROP_HEIGHT, scale, led, now, light, parts, seated(previous, age));
    }

    /** One antenna, {@code lift} pixels above its socket and scaled about it. */
    private static void draw(PoseStack poseStack, VertexConsumer consumer, int tier, float lift, float scale,
                             boolean led, double now, int light, Parts parts, float seated) {
        if (scale <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(SOCKET[0] / 16F, (SOCKET[1] + lift) / 16F, SOCKET[2] / 16F);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-SOCKET[0] / 16F, -SOCKET[1] / 16F, -SOCKET[2] / 16F);
        String name = "rcu_antenna_t" + tier;
        render(poseStack, consumer, name, light, 1F, 1F, 1F);
        render(poseStack, consumer, name + "_led", led ? LightTexture.FULL_BRIGHT : light,
                led ? 1F : 0.35F, led ? 1F : 0.35F, led ? 1F : 0.35F);
        drawParts(poseStack, consumer, tier, parts, now, light, seated);
        poseStack.popPose();
    }

    /** The antennas' moving parts, all about the mast. */
    private static void drawParts(PoseStack poseStack, VertexConsumer consumer, int tier, Parts parts, double now, int light,
                                  float seated) {
        if (tier == 3) {
            turn(poseStack, parts.yaw(), 0F);
            render(poseStack, consumer, "rcu_antenna_t3_yoke", light, 1F, 1F, 1F);
            poseStack.translate(0.5F, DISH_PIVOT / 16F, 0.5F);
            poseStack.mulPose(Axis.XP.rotationDegrees(parts.pitch()));
            poseStack.translate(-0.5F, -DISH_PIVOT / 16F, -0.5F);
            render(poseStack, consumer, "rcu_antenna_t3_dish", light, 1F, 1F, 1F);
        } else if (tier == 4) {
            poseStack.pushPose();
            turn(poseStack, parts.hoop(), 0F);
            render(poseStack, consumer, "rcu_antenna_t4_hoop", light, 1F, 1F, 1F);
            poseStack.popPose();
            float size = AntennaMotion.crystalScale(seated);
            if (size > 0.01F) {
                turn(poseStack, AntennaMotion.crystalTurn(now), CRYSTAL_MIDDLE + AntennaMotion.crystalLift(now));
                poseStack.translate(0.5F, 0F, 0.5F);
                poseStack.scale(size, size, size);
                poseStack.translate(-0.5F, -CRYSTAL_MIDDLE / 16F, -0.5F);
                float glow = AntennaMotion.crystalGlow(now);
                render(poseStack, consumer, "rcu_antenna_t4_crystal", LightTexture.FULL_BRIGHT, glow, glow, glow);
            }
        }
    }

    /** Moves up by {@code lift} model pixels and turns about the block's middle. */
    private static void turn(PoseStack poseStack, float degrees, float lift) {
        poseStack.translate(0.5F, lift / 16F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(degrees));
        poseStack.translate(-0.5F, 0F, -0.5F);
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
        // The antennas reach almost a block beyond the RCU's top, and drop in from farther still.
        return new AABB(unit.getBlockPos()).expandTowards(Vec3.atLowerCornerOf(
                unit.getBlockState().getValue(RemoteControlUnitBlock.FACING).getNormal()).scale(1.4));
    }
}
