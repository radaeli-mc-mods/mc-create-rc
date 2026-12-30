package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.fpv.goggles.GogglesPutOn;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;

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

    /** Draws the arm handling the goggles in the hand of {@code event}, if it is that hand. */
    static void renderFirstPerson(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        GogglesPutOn.Pose putOn = player == null ? null : GogglesPoses.putOn(player.getUUID());
        if (putOn != null) {
            renderPutOn(event, player, putOn);
            return;
        }
        if (player == null || event.getHand() != InteractionHand.OFF_HAND) {
            return;
        }
        GogglesMotion.Frame frame = GogglesPoses.ownMovingFrame();
        if (frame == null || frame.reach() <= MIN_REACH) {
            return;
        }
        event.setCanceled(true);
        if (player.isInvisible()) {
            return;
        }
        boolean right = GogglesPoses.reachingArm(player) == HumanoidArm.RIGHT;
        float[] angles = GogglesRig.reachInFirstPerson(right, GogglesRig.palmScreenX(right),
                GogglesRig.palmScreenY(frame.curtain()), aspect(minecraft));
        drawArm(event, player, right, angles, frame.reach());
    }

    /** Both hands putting the goggles on, and the goggles as they pass in front of the eyes. */
    private static void renderPutOn(RenderHandEvent event, LocalPlayer player, GogglesPutOn.Pose pose) {
        boolean holdRight = GogglesPoses.putsOnWithRight(player.getUUID());
        boolean rightHand = (event.getHand() == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        if ((rightHand == holdRight ? pose.hold() : pose.strapHand()) > MIN_REACH) {
            event.setCanceled(true);
        }
        if (event.getHand() != InteractionHand.MAIN_HAND || player.isInvisible()) {
            return;
        }
        float aspect = aspect(Minecraft.getInstance());
        float[] offset = GogglesPutOn.viewOffset(pose.carry());
        ItemStack worn = FpvGoggles.worn(player);
        if (pose.carry() > 0F && !worn.isEmpty()) {
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            rootToCamera(poseStack);
            FpvGogglesLayer.drawOnHead(poseStack, event.getMultiBufferSource(), event.getPackedLight(), worn, 0F, pose, 1F,
                    offset);
            poseStack.popPose();
        }
        float[] grip = GogglesPutOn.holdInHead(pose, holdRight);
        float[] onScreen = GogglesRig.screenOf(new float[]{grip[0], grip[1] - offset[0], grip[2] + offset[1]}, aspect);
        float[] hold = GogglesPutOn.holdOnScreen(pose.carry(), onScreen, holdRight);
        drawArm(event, player, holdRight, GogglesRig.reachInFirstPerson(holdRight, hold[0], hold[1], aspect), pose.hold());
        float[] strap = GogglesPutOn.strapOnScreen(pose.open(), !holdRight);
        drawArm(event, player, !holdRight, GogglesRig.reachInFirstPerson(!holdRight, strap[0], strap[1], aspect),
                pose.strapHand());
    }

    private static float aspect(Minecraft minecraft) {
        return (float) minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getHeight());
    }

    /** Root space to camera space, fixed to the camera like vanilla hands (GogglesRig.rootToView). */
    private static void rootToCamera(PoseStack poseStack) {
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180F));
        poseStack.translate(0F, -GogglesRig.EYE_Y / 16F, 0F);
    }

    /** One of the player's arms from the first-person shoulder, turned to {@code angles} as far as {@code reach}. */
    private static void drawArm(RenderHandEvent event, LocalPlayer player, boolean right, float[] angles, float reach) {
        if (reach <= MIN_REACH || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player)
                instanceof PlayerRenderer playerRenderer)) {
            return;
        }
        float[] shoulder = GogglesRig.firstPersonShoulder(right);

        PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        PartPose armPose = arm.storePose();
        PartPose sleevePose = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;
        try {
            // Hanging at the shoulder, then raised by the reach: the arm comes in from below the side edge.
            arm.setPos(shoulder[0], shoulder[1], shoulder[2]);
            arm.setRotation(0F, 0F, 0F);
            blend(arm, angles, reach);
            arm.visible = true;
            sleeve.copyFrom(arm);
            sleeve.visible = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);

            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            rootToCamera(poseStack);
            ResourceLocation skin = player.getSkin().texture();
            MultiBufferSource buffers = event.getMultiBufferSource();
            int light = event.getPackedLight();
            arm.render(poseStack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light,
                    OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        } finally {
            arm.loadPose(armPose);
            sleeve.loadPose(sleevePose);
            arm.visible = armVisible;
            sleeve.visible = sleeveVisible;
        }
    }
}
