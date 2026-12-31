package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.radaeli.create_rc.client.FirstPersonArms;
import com.radaeli.create_rc.client.ThirdPersonArms;
import com.radaeli.create_rc.client.fpv.GogglesArms;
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
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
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
        // What the hand gets back for the transmitter it puts on waits for it to leave.
        return reach > 0.05F || holding && frame.carry() > 0F;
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
        ThirdPersonArms.settle(model, true, Math.max(frame.right(), equipRight ? frame.hold() : frame.strapHand()));
        ThirdPersonArms.settle(model, false, Math.max(frame.left(), equipRight ? frame.strapHand() : frame.hold()));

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
            float[] shoulder = {arm.x, arm.y, arm.z};
            if (ThirdPersonArms.animatedElsewhere()) {
                // Punchy! Moves holds items with the arm at a turn of its own.
                float[] hand = TransmitterRig.heldHand(shape, shoulder, equipRight, arm.zRot, arm.yRot, arm.xRot);
                inHand = TransmitterRig.inHand(shape, TransmitterRig.rootToRig(hand, bodyRotation, bodyPivot), equipRight,
                        TransmitterRig.heldLean(arm.xRot));
            } else {
                float[] hand = TransmitterRig.heldHand(shape, shoulder, equipRight);
                inHand = TransmitterRig.inHand(shape, TransmitterRig.rootToRig(hand, bodyRotation, bodyPivot), equipRight);
            }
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

    /** Whether the local player's transmitter is in front of the camera, so its arms and items are ours to show. */
    public static boolean inView() {
        LocalPlayer player = Minecraft.getInstance().player;
        TransmitterMotion.Frame frame = TransmitterPoses.ownFrame();
        return player != null && frame != null && frame.inView() && Transmitters.wornTier(player) != null;
    }

    /** Whether the local player's {@code right} or left hand is where the transmitter being put on came from. */
    public static boolean equipsFrom(boolean right) {
        LocalPlayer player = Minecraft.getInstance().player;
        TransmitterMotion.Frame frame = TransmitterPoses.ownFrame();
        return player != null && frame != null && frame.carry() > 0F
                && right == TransmitterPoses.equipsWithRight(player.getUUID());
    }

    /**
     * Draws the transmitter and the arms that hold it in front of the camera while it is in view, and returns
     * whether it did; then no hand of the event is drawn by vanilla or by the goggles.
     */
    public static boolean renderFirstPerson(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!inView()) {
            return false;
        }
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || player.isInvisible()) {
            return true;
        }
        TransmitterMotion.Frame frame = TransmitterPoses.ownFrame();
        TransmitterTier tier = Transmitters.wornTier(player);
        TransmitterShape shape = tier.shape();
        TransmitterRig.Placement placement = viewPlacement(player, shape, frame);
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
        for (boolean right : new boolean[]{false, true}) {
            FirstPersonArms.Pose pose = FirstPersonArms.pose(right);
            if (pose != null) {
                FirstPersonArms.draw(event, player, right, pose);
            }
        }
        return true;
    }

    private static TransmitterRig.Placement viewPlacement(LocalPlayer player, TransmitterShape shape,
                                                          TransmitterMotion.Frame frame) {
        boolean equipRight = TransmitterPoses.equipsWithRight(player.getUUID());
        TransmitterRig.Placement inHand = FirstPersonArms.drawer().holdsItems()
                ? TransmitterRig.viewInPunchyHand(shape, equipRight) : TransmitterRig.viewInHand(shape, equipRight);
        return TransmitterRig.place(frame, TransmitterRig.VIEW_HANG, shape.viewRaised(frame.casing().near()),
                TransmitterRig.viewCarry(equipRight), inHand).jolted(frame.casing().jolt(), TransmitterRig.VIEW_SCALE);
    }

    /**
     * Where the {@code right} or left arm goes in first person while the transmitter is in view: to its point on the
     * transmitter or on the strap's way, and from there to the goggles while that hand moves them.
     */
    public static FirstPersonArms.Pose viewPose(LocalPlayer player, boolean right) {
        TransmitterMotion.Frame frame = TransmitterPoses.ownFrame();
        TransmitterShape shape = Transmitters.wornTier(player).shape();
        TransmitterRig.Placement placement = viewPlacement(player, shape, frame);
        boolean holding = right == TransmitterPoses.equipsWithRight(player.getUUID());
        float reach;
        float[] target;
        float[] carried = null;
        boolean inOtherHand = holding && frame.carry() >= 1F && FirstPersonArms.drawer().holdsItems();
        if (holding && (frame.hold() > MIN_REACH || inOtherHand)) {
            reach = frame.hold();
            target = TransmitterRig.modelToSpace(placement, shape.carryGrip(right, frame.carryHand()), TransmitterRig.VIEW_SCALE);
            if (inOtherHand) {
                float[] from = TransmitterRig.punchyHand(right);
                carried = new float[]{target[0] - from[0], target[1] - from[1], target[2] - from[2]};
            }
        } else if (frame.strapHand() > MIN_REACH && !holding) {
            reach = frame.strapHand();
            float side = right ? 1F : -1F;
            float s = frame.strapPath();
            // In front of the face, then up and out of the top of the screen with the strap.
            target = new float[]{side * 0.3F, -0.3F + 1.8F * s, -0.55F + 0.35F * s};
        } else {
            reach = right ? frame.right() : frame.left();
            target = TransmitterRig.modelToSpace(placement,
                    TransmitterRig.handTarget(shape, right, frame, TransmitterPoses.sticks(player.getUUID())),
                    TransmitterRig.VIEW_SCALE);
        }
        FirstPersonArms.Pose toGoggles = GogglesArms.viewPoseLowering(player, right);
        float away = toGoggles == null ? 0F : toGoggles.reach();
        float[] shoulder = GogglesRig.firstPersonShoulder(right);
        float[] inRoot = GogglesRig.viewToRoot(target, 0F);
        float[] angles = TransmitterRig.aim(shoulder, inRoot);
        if (shape.hasKeypad()) {
            shoulder = TransmitterRig.lean(shoulder, inRoot, reach * (1F - away),
                    right ? Math.max(frame.casing().hand(), frame.lidHand()) : 0F);
        } else if (right && shape.rightAntenna() instanceof TransmitterShape.Folding) {
            // The hand stays on the mast it swings around the corner.
            shoulder = TransmitterRig.lean(shoulder, inRoot, reach * frame.rightAntenna() * (1F - away), 1F);
        }
        if (away <= MIN_REACH) {
            return new FirstPersonArms.Pose(shoulder, angles[0], angles[1], reach, carried);
        }
        // The hand leaves the transmitter for the goggles and comes back.
        float drawn = Math.max(reach, away);
        float x = angles[0] * reach + (toGoggles.xRot() - angles[0] * reach) * away;
        float y = angles[1] * reach + (toGoggles.yRot() - angles[1] * reach) * away;
        return new FirstPersonArms.Pose(shoulder, x / drawn, y / drawn, drawn);
    }
}
