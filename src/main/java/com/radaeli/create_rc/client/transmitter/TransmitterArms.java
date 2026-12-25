package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.client.fpv.GogglesPoses;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterShape;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.client.Minecraft;
import com.radaeli.create_rc.client.fpv.FpvHud;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.neoforge.client.event.RenderHandEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The arms that handle the transmitter.
 *
 * <ul>
 *     <li>Third person, seen by everyone: after the model's own animation, each busy arm is turned towards its
 *     point on the transmitter (the grip over a stick, the antenna tip, the side it is carried by) or on the strap's
 *     way over the head, blended by the motion's reach for that arm. The goggles' arm is posed after this one, so
 *     the right hand leaves its stick to lower the goggles and comes back.</li>
 *     <li>First person: while the transmitter is in view, it is drawn in front of the camera with the arms that
 *     hold it, coming in from the sides of the screen like the goggles' arm; the hands' items are not drawn.</li>
 * </ul>
 */
public final class TransmitterArms {
    private static final float MIN_REACH = 0.001F;

    private TransmitterArms() {
    }

    /** Whether {@code arm} of the entity is busy with the transmitter, so whatever it holds is hidden. */
    public static boolean busy(LivingEntity entity, HumanoidArm arm) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return false;
        }
        TransmitterMotion.Frame frame = TransmitterPoses.frame(player.getUUID());
        boolean right = arm == HumanoidArm.RIGHT;
        boolean holding = right == TransmitterPoses.equipsWithRight(player.getUUID());
        float reach = Math.max(right ? frame.right() : frame.left(), holding ? frame.hold() : frame.strapHand());
        return reach > 0.05F;
    }

    /* Third person. */

    /** Where each player's transmitter was placed by the last {@link #poseThirdPerson}, for the layer. */
    private static final Map<UUID, TransmitterRig.Placement> PLACED = new HashMap<>();

    /** The placement {@link #poseThirdPerson} worked out for this frame, or {@code null}. */
    static TransmitterRig.Placement placed(UUID player) {
        return PLACED.get(player);
    }

    static void forget(UUID player) {
        PLACED.remove(player);
    }

    static void clear() {
        PLACED.clear();
    }

    /**
     * Called after {@link HumanoidModel#setupAnim}, before the goggles' arm: places the transmitter for this frame
     * (with a little swing while walking, when it hangs) and turns the busy arms towards it.
     */
    public static void poseThirdPerson(HumanoidModel<?> model, LivingEntity entity, float limbSwing,
                                       float limbSwingAmount, float ageInTicks) {
        if (ageInTicks == 0F || !(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        TransmitterTier tier = Transmitters.wornTier(player);
        if (tier == null) {
            PLACED.remove(id);
            return;
        }
        TransmitterShape shape = tier.shape();
        TransmitterMotion.Frame frame = TransmitterPoses.frame(id);
        float[] bodyRotation = {model.body.zRot, model.body.yRot, model.body.xRot};
        float[] bodyPivot = {model.body.x, model.body.y, model.body.z};
        boolean equipRight = TransmitterPoses.equipsWithRight(id);
        float walk = (float) Math.sin(limbSwing * 0.6662F) * Math.min(limbSwingAmount, 1F) * 7F
                * (1F - frame.lift()) * (1F - frame.carry());
        TransmitterRig.Placement placement = placement(tier, frame, model, equipRight, bodyRotation, bodyPivot, walk);
        PLACED.put(id, placement);
        if (frame.bow() > 0F) {
            // Bowed to let the strap over the head, tilted away from the hand that takes it (zRot > 0 turns the top
            // of the head to the player's left). The model's own animation copied the head to the hat already.
            float strapSide = equipRight ? -1F : 1F;
            model.head.xRot += (float) Math.toRadians(TransmitterRig.BOW_PITCH_DEGREES) * frame.bow();
            model.head.zRot += (float) Math.toRadians(TransmitterRig.BOW_TILT_DEGREES) * frame.bow() * strapSide;
            model.hat.copyFrom(model.head);
        }
        if (!frame.handsBusy()) {
            return;
        }
        float[] sticks = TransmitterPoses.sticks(id);

        if (frame.left() > MIN_REACH) {
            poseArm(model.leftArm, frame.left(), root(placement, TransmitterRig.handTarget(shape, false, frame, sticks),
                    bodyRotation, bodyPivot));
        }
        if (frame.right() > MIN_REACH) {
            poseArm(model.rightArm, frame.right(), root(placement, TransmitterRig.handTarget(shape, true, frame, sticks),
                    bodyRotation, bodyPivot));
        }
        ModelPart holdingArm = equipRight ? model.rightArm : model.leftArm;
        ModelPart strapArm = equipRight ? model.leftArm : model.rightArm;
        poseArm(holdingArm, frame.hold(), root(placement, shape.carryGrip(equipRight, frame.carryHand()),
                bodyRotation, bodyPivot));
        if (frame.strapHand() > MIN_REACH) {
            poseArm(strapArm, frame.strapHand(), TransmitterRig.rigToRoot(
                    TransmitterRig.strapPath(!equipRight, frame.strapPath()), bodyRotation, bodyPivot));
        }
    }

    /**
     * The transmitter's placement in rig space for a frame. {@code model}'s arms are read as they are now, for where
     * the item was in the hand when equipping began, so call this before posing them or with the arms as drawn.
     */
    static TransmitterRig.Placement placement(TransmitterTier tier, TransmitterMotion.Frame frame, HumanoidModel<?> model,
                                              boolean equipRight,
                                              float[] bodyRotation, float[] bodyPivot, float walkSwing) {
        TransmitterShape shape = tier.shape();
        TransmitterRig.Placement inHand = shape.hanging();
        if (frame.carry() > 0F) {
            ModelPart arm = equipRight ? model.rightArm : model.leftArm;
            float[] hand = TransmitterRig.heldHand(new float[]{arm.x, arm.y, arm.z}, equipRight);
            inHand = TransmitterRig.inHand(shape, TransmitterRig.rootToRig(hand, bodyRotation, bodyPivot), equipRight);
        }
        TransmitterRig.Placement hang = shape.hanging().pitched(walkSwing);
        return TransmitterRig.place(frame, hang, shape.raised(frame.casing().near()), TransmitterRig.carry(equipRight), inHand)
                .jolted(frame.casing().jolt(), TransmitterRig.SCALE);
    }

    private static float[] root(TransmitterRig.Placement placement, float[] model, float[] bodyRotation, float[] bodyPivot) {
        return TransmitterRig.rigToRoot(TransmitterRig.modelToSpace(placement, model, TransmitterRig.SCALE), bodyRotation,
                bodyPivot);
    }

    private static void poseArm(ModelPart arm, float reach, float[] target) {
        if (reach <= MIN_REACH) {
            return;
        }
        float[] angles = TransmitterRig.aim(new float[]{arm.x, arm.y, arm.z}, target);
        blend(arm, angles, reach);
    }

    private static void blend(ModelPart arm, float[] angles, float reach) {
        arm.xRot = arm.xRot + (angles[0] - arm.xRot) * reach;
        arm.yRot = arm.yRot + (angles[1] - arm.yRot) * reach;
        arm.zRot = arm.zRot * (1F - reach);
    }

    /* First person. */

    /**
     * Nods the camera while the own player bows to let the strap over the head, and lets it feel the blows on the T3
     * case, by a fraction of a degree.
     */
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        TransmitterMotion.Frame frame = TransmitterPoses.ownFrame();
        Minecraft minecraft = Minecraft.getInstance();
        if (frame == null || frame.bow() <= 0F && frame.casing().jolt() == 0F || minecraft.player == null || !minecraft.options.getCameraType().isFirstPerson()
                || FpvHud.replacesView()) {
            return;
        }
        float strapSide = TransmitterPoses.equipsWithRight(minecraft.player.getUUID()) ? -1F : 1F;
        event.setPitch(event.getPitch() + TransmitterRig.VIEW_BOW_PITCH_DEGREES * frame.bow()
                + TransmitterRig.VIEW_JOLT_DEGREES * frame.casing().jolt());
        // The head tilts away from the strap hand; tilting it to the left turns the view clockwise (negative roll).
        event.setRoll(event.getRoll() - TransmitterRig.VIEW_BOW_ROLL_DEGREES * frame.bow() * strapSide);
    }

    /**
     * Draws the transmitter and the arms that hold it in front of the camera while it is in view, and returns
     * whether it did; then no hand of the event is drawn by vanilla or by the goggles.
     */
    public static boolean renderFirstPerson(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        TransmitterMotion.Frame frame = TransmitterPoses.ownFrame();
        TransmitterTier tier = player == null ? null : Transmitters.wornTier(player);
        if (player == null || frame == null || !frame.inView() || tier == null) {
            return false;
        }
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || player.isInvisible()) {
            return true;
        }
        boolean equipRight = TransmitterPoses.equipsWithRight(player.getUUID());
        TransmitterShape shape = tier.shape();
        TransmitterRig.Placement placement = TransmitterRig.place(frame, TransmitterRig.VIEW_HANG,
                shape.viewRaised(frame.casing().near()), TransmitterRig.viewCarry(equipRight),
                TransmitterRig.viewInHand(shape, equipRight)).jolted(frame.casing().jolt(), TransmitterRig.VIEW_SCALE);
        float[] sticks = TransmitterPoses.sticks(player.getUUID());
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();

        ItemStack worn = Transmitters.worn(player);
        boolean lit = TransmitterInputs.lit(worn, player.getUUID(), true);
        TransmitterRenderer.draw(poseStack, buffers, light, tier, lit, TransmitterInputs.beacon(lit, player.getUUID()),
                placement, 1F,
                TransmitterRig.VIEW_SCALE * 16F, frame, sticks, TransmitterInputs.controls(player.getUUID()));
        if (frame.strapOn() > 0.5F && frame.carry() < 1F) {
            // From both hooks down and out of view, beside the transmitter rather than across its face.
            TransmitterRenderer.Strap strap = new TransmitterRenderer.Strap();
            for (boolean right : new boolean[]{false, true}) {
                float[] hook = TransmitterRig.modelToSpace(placement, shape.hook(right), TransmitterRig.VIEW_SCALE);
                TransmitterRenderer.strapEnd(strap, hook, TransmitterRig.side(TransmitterRig.VIEW_STRAP, right),
                        new float[]{0F, 0F, 1F}, GogglesRig.PIXEL);
            }
            TransmitterRenderer.strap(poseStack, buffers, light, 1F / GogglesRig.PIXEL, strap);
        }

        float aspect = (float) minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getHeight());
        GogglesMotion.Frame goggles = GogglesPoses.ownMovingFrame();
        float gogglesReach = goggles == null || GogglesPoses.reachingArm(player) != HumanoidArm.RIGHT ? 0F : goggles.reach();
        for (boolean right : new boolean[]{false, true}) {
            boolean holding = right == equipRight;
            float reach;
            float[] target;
            if (frame.hold() > MIN_REACH && holding) {
                reach = frame.hold();
                target = TransmitterRig.modelToSpace(placement, shape.carryGrip(right, frame.carryHand()),
                        TransmitterRig.VIEW_SCALE);
            } else if (frame.strapHand() > MIN_REACH && !holding) {
                reach = frame.strapHand();
                float side = right ? 1F : -1F;
                float s = frame.strapPath();
                // In front of the face, then up and out of the top of the screen with the strap.
                target = new float[]{side * 0.3F, -0.3F + 1.8F * s, -0.55F + 0.35F * s};
            } else {
                reach = right ? frame.right() : frame.left();
                target = TransmitterRig.modelToSpace(placement, TransmitterRig.handTarget(shape, right, frame, sticks),
                        TransmitterRig.VIEW_SCALE);
            }
            float[] shoulder = GogglesRig.firstPersonShoulder(right);
            float[] inRoot = GogglesRig.viewToRoot(target, 0F);
            float[] angles = TransmitterRig.aim(shoulder, inRoot);
            if (shape.hasKeypad()) {
                shoulder = TransmitterRig.lean(shoulder, inRoot, reach * (1F - gogglesReach * (right ? 1F : 0F)),
                        right ? Math.max(frame.casing().hand(), frame.lidHand()) : 0F);
            } else if (right && shape.rightAntenna() instanceof TransmitterShape.Folding) {
                // The hand stays on the mast it swings around the corner.
                shoulder = TransmitterRig.lean(shoulder, inRoot, reach * frame.rightAntenna() * (1F - gogglesReach), 1F);
            }
            float[] pose = {angles[0] * reach, angles[1] * reach};
            float drawn = reach;
            if (right && gogglesReach > MIN_REACH) {
                float[] toGoggles = GogglesRig.reachInFirstPerson(true, GogglesRig.palmScreenX(true),
                        GogglesRig.palmScreenY(goggles.curtain()), aspect);
                pose = new float[]{pose[0] + (toGoggles[0] - pose[0]) * gogglesReach,
                        pose[1] + (toGoggles[1] - pose[1]) * gogglesReach};
                drawn = Math.max(reach, gogglesReach);
            }
            if (drawn > MIN_REACH) {
                drawArm(poseStack, buffers, light, player, right, shoulder, pose);
            }
        }
        return true;
    }

    private static void drawArm(PoseStack poseStack, MultiBufferSource buffers, int light, LocalPlayer player,
                                boolean right, float[] shoulder, float[] angles) {
        EntityRenderer<? super LocalPlayer> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        PartPose armPose = arm.storePose();
        PartPose sleevePose = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;
        try {
            arm.setPos(shoulder[0], shoulder[1], shoulder[2]);
            arm.setRotation(angles[0], angles[1], 0F);
            arm.visible = true;
            sleeve.copyFrom(arm);
            sleeve.visible = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
            poseStack.pushPose();
            // Root space to camera space, fixed to the camera like vanilla hands (GogglesRig.rootToView).
            poseStack.scale(0.9375F, 0.9375F, 0.9375F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180F));
            poseStack.translate(0F, -GogglesRig.EYE_Y / 16F, 0F);
            ResourceLocation skin = player.getSkin().texture();
            arm.render(poseStack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        } finally {
            arm.loadPose(armPose);
            sleeve.loadPose(sleevePose);
            arm.visible = armVisible;
            sleeve.visible = sleeveVisible;
        }
    }
}
