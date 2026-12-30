package com.radaeli.create_rc.client;

import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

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
