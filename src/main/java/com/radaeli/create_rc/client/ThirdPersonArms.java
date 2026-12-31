package com.radaeli.create_rc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesHold;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * What the arms of our animations need in third person when another mod animates the players (Punchy! Moves, with a pack
 * like Fluid &amp; Foolish). Our poses come after the mod's own and win, so a busy arm reaches its point; but its clips also
 * move the shoulders, which vanilla never does by much, and the arm would be aimed from a shoulder off the body.
 */
public final class ThirdPersonArms {
    private static final boolean MOVES = Integrations.punchyMoves();

    private ThirdPersonArms() {
    }

    /** Whether another mod poses the players, arms holding items included. */
    public static boolean animatedElsewhere() {
        return MOVES;
    }

    /**
     * Turns a transmitter or the goggles about the hand that holds it so that it hangs as {@code TransmitterRig.heldLean} says.
     * {@code poseStack} is where vanilla draws the held item, which has the arm's x axis the other way round and
     * its y axis towards the front of the hand.
     */
    public static void hang(EntityModel<?> model, ItemStack stack, HumanoidArm side, PoseStack poseStack) {
        float hangs = stack.getItem() instanceof TransmitterItem item ? item.tier().shape().palm()
                : FpvGoggles.isGoggles(stack) ? GogglesHold.PALM : -1F;
        if (MOVES && hangs >= 0F && model instanceof HumanoidModel<?> humanoid) {
            ModelPart arm = side == HumanoidArm.RIGHT ? humanoid.rightArm : humanoid.leftArm;
            float palm = hangs / 16F;
            poseStack.translate(0F, -palm, 0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(TransmitterRig.heldTurn(arm.xRot)));
            poseStack.translate(0F, palm, 0F);
        }
    }

    /** Brings the {@code right} or left arm's shoulder back onto the body as the arm is taken ({@code reach} 0 to 1). */
    public static void settle(HumanoidModel<?> model, boolean right, float reach) {
        if (!MOVES || reach <= 0F) {
            return;
        }
        ModelPart arm = right ? model.rightArm : model.leftArm;
        float[] shoulder = TransmitterRig.shoulderOnBody(right,
                new float[]{model.body.zRot, model.body.yRot, model.body.xRot},
                new float[]{model.body.x, model.body.y, model.body.z});
        float amount = Math.min(1F, reach);
        arm.x += (shoulder[0] - arm.x) * amount;
        arm.y += (shoulder[1] - arm.y) * amount;
        arm.z += (shoulder[2] - arm.z) * amount;
    }
}
