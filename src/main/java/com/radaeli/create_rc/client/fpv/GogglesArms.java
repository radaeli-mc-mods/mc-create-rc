package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.radaeli.create_rc.client.FirstPersonArms;
import com.radaeli.create_rc.client.ThirdPersonArms;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.fpv.goggles.GogglesPutOn;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The free arm while it handles the goggles.
 *
 * <ul>
 *     <li>Third person, seen by everyone: after the model's own animation, the arm is turned towards the point where
 *     the hand holds the optic, which follows the head and the hinge ({@link GogglesRig#reachInThirdPerson}). The
 *     motion's reach blends the arm's own pose into that one, so it leaves and comes back smoothly.</li>
 *     <li>First person: the same arm, at its real place under the camera, reaches past the top of the screen for
 *     the goggles, then rides the lower edge of the screen the goggles bring down
 *     ({@link GogglesRig#reachInFirstPerson}). Whatever that hand held is hidden while it is busy.</li>
 *     <li>Putting the goggles on takes both arms ({@link GogglesPutOn}), in either view.</li>
 * </ul>
 */
public final class GogglesArms {
    /** Below this reach the arm is left alone. */
    private static final float MIN_REACH = 0.001F;

    private GogglesArms() {
    }

    /** Whether {@code player}'s {@code arm} is busy with the goggles, so whatever it holds is hidden. */
    public static boolean busy(LivingEntity entity, HumanoidArm arm) {
        if (entity instanceof AbstractClientPlayer wearer && GogglesPoses.putOn(wearer.getUUID()) instanceof GogglesPutOn.Pose pose) {
            boolean holds = (arm == HumanoidArm.RIGHT) == GogglesPoses.putsOnWithRight(wearer.getUUID());
            return (holds ? pose.hold() : pose.strapHand()) > 0.05F;
        }
        return entity instanceof AbstractClientPlayer player && arm == GogglesPoses.reachingArm(player)
                && GogglesPoses.frame(player.getUUID()).reach() > 0.05F;
    }

    /* Third person. */

    /** Called after {@link HumanoidModel#setupAnim}; poses the reaching arm of a player. */
    public static void poseThirdPerson(HumanoidModel<?> model, LivingEntity entity, float ageInTicks) {
        // Vanilla poses the first-person arm through setupAnim with zeroed arguments; that arm is left alone.
        if (ageInTicks == 0F || !(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        GogglesPutOn.Pose putOn = GogglesPoses.putOn(player.getUUID());
        if (putOn != null) {
            posePutOn(model, putOn, GogglesPoses.putsOnWithRight(player.getUUID()));
            return;
        }
        GogglesMotion.Frame frame = GogglesPoses.frame(player.getUUID());
        if (frame.reach() <= MIN_REACH) {
            return;
        }
        boolean right = GogglesPoses.reachingArm(player) == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart head = model.head;
        ThirdPersonArms.settle(model, right, frame.reach());
        float[] angles = GogglesRig.reachInThirdPerson(frame.hinge(), right,
                new float[]{head.zRot, head.yRot, head.xRot}, new float[]{head.x, head.y, head.z},
                new float[]{arm.x, arm.y, arm.z});
        blend(arm, angles, frame.reach());
    }

    private static void posePutOn(HumanoidModel<?> model, GogglesPutOn.Pose pose, boolean holdRight) {
        ModelPart head = model.head;
        head.xRot += (float) Math.toRadians(GogglesPutOn.BOW_DEGREES) * pose.bow();
        // The model's own animation copied the head to the hat already.
        model.hat.copyFrom(head);
        ThirdPersonArms.settle(model, holdRight, pose.hold());
        ThirdPersonArms.settle(model, !holdRight, pose.strapHand());
        ModelPart holdArm = holdRight ? model.rightArm : model.leftArm;
        float[] to = fromShoulder(holdArm, head, GogglesPutOn.holdInHead(pose, holdRight));
        blend(holdArm, GogglesRig.armAngles(to[0], to[1], to[2]), pose.hold());
        ModelPart strapArm = holdRight ? model.leftArm : model.rightArm;
        to = fromShoulder(strapArm, head, GogglesPutOn.strapInHead(pose, !holdRight));
        float[] raised = GogglesPutOn.raisedArmAngles(to[0], to[1], to[2]);
        strapArm.xRot = lerp(strapArm.xRot, raised[0], pose.strapHand());
        strapArm.yRot = lerp(strapArm.yRot, 0F, pose.strapHand());
        strapArm.zRot = lerp(strapArm.zRot, raised[1], pose.strapHand());
    }

    /** From the arm's pivot to a point of the head's space. */
    private static float[] fromShoulder(ModelPart arm, ModelPart head, float[] inHead) {
        float[] at = GogglesRig.rotateZYX(head.zRot, head.yRot, head.xRot, inHead);
        return new float[]{head.x + at[0] - arm.x, head.y + at[1] - arm.y, head.z + at[2] - arm.z};
    }

    private static void blend(ModelPart arm, float[] angles, float reach) {
        arm.xRot = lerp(arm.xRot, angles[0], reach);
        arm.yRot = lerp(arm.yRot, angles[1], reach);
        arm.zRot = lerp(arm.zRot, 0F, reach);
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    /* First person. */

    /** Where the {@code right} or left arm goes in first person to handle the goggles, or {@code null}. */
    @Nullable
    public static FirstPersonArms.Pose viewPose(LocalPlayer player, boolean right) {
        GogglesPutOn.Pose putOn = GogglesPoses.putOn(player.getUUID());
        if (putOn == null) {
            return viewPoseLowering(player, right);
        }
        float aspect = FirstPersonArms.aspect();
        if (right == GogglesPoses.putsOnWithRight(player.getUUID())) {
            float[] offset = GogglesPutOn.viewOffset(putOn.carry());
            float[] grip = GogglesPutOn.holdInHead(putOn, right);
            float[] onScreen = GogglesRig.screenOf(new float[]{grip[0], grip[1] - offset[0], grip[2] + offset[1]}, aspect);
            return onScreen(right, GogglesPutOn.holdOnScreen(putOn.carry(), onScreen, right), putOn.hold());
        }
        return onScreen(right, GogglesPutOn.strapOnScreen(putOn.open(), right), putOn.strapHand());
    }

    /** The same for the hand that lowers or raises the worn goggles, which may leave the transmitter for them. */
    @Nullable
    public static FirstPersonArms.Pose viewPoseLowering(LocalPlayer player, boolean right) {
        GogglesMotion.Frame frame = GogglesPoses.ownMovingFrame();
        if (frame == null || right != (GogglesPoses.reachingArm(player) == HumanoidArm.RIGHT)) {
            return null;
        }
        return onScreen(right, new float[]{GogglesRig.palmScreenX(right), GogglesRig.palmScreenY(frame.curtain())},
                frame.reach());
    }

    private static FirstPersonArms.Pose onScreen(boolean right, float[] palm, float reach) {
        float[] angles = GogglesRig.reachInFirstPerson(right, palm[0], palm[1], FirstPersonArms.aspect());
        return new FirstPersonArms.Pose(GogglesRig.firstPersonShoulder(right), angles[0], angles[1], reach);
    }

    /** Draws the arms handling the goggles in the hand of {@code event}, if it is theirs. */
    static void renderFirstPerson(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        GogglesPutOn.Pose putOn = GogglesPoses.putOn(player.getUUID());
        if (putOn != null) {
            renderPutOn(event, player, putOn);
            return;
        }
        if (event.getHand() != InteractionHand.OFF_HAND) {
            return;
        }
        boolean right = GogglesPoses.reachingArm(player) == HumanoidArm.RIGHT;
        FirstPersonArms.Pose pose = FirstPersonArms.pose(right);
        if (pose == null) {
            return;
        }
        event.setCanceled(true);
        if (!player.isInvisible()) {
            FirstPersonArms.draw(event, player, right, pose);
        }
    }

    /** Both hands putting the goggles on, and the goggles as they pass in front of the eyes. */
    private static void renderPutOn(RenderHandEvent event, LocalPlayer player, GogglesPutOn.Pose putOn) {
        boolean rightHand = (event.getHand() == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        if (FirstPersonArms.pose(rightHand) != null) {
            event.setCanceled(true);
        }
        if (event.getHand() != InteractionHand.MAIN_HAND || player.isInvisible()) {
            return;
        }
        ItemStack worn = FpvGoggles.worn(player);
        if (putOn.carry() > 0F && !worn.isEmpty()) {
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            FirstPersonArms.rootToCamera(poseStack);
            FpvGogglesLayer.drawOnHead(poseStack, event.getMultiBufferSource(), event.getPackedLight(), worn, 0F, putOn,
                    1F, GogglesPutOn.viewOffset(putOn.carry()));
            poseStack.popPose();
        }
        for (boolean right : new boolean[]{false, true}) {
            FirstPersonArms.Pose pose = FirstPersonArms.pose(right);
            if (pose != null) {
                FirstPersonArms.draw(event, player, right, pose);
            }
        }
    }
}
