package com.radaeli.create_rc.mixin.client;

import com.radaeli.create_rc.client.fpv.GogglesArms;
import com.radaeli.create_rc.client.transmitter.TransmitterArms;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Poses the arms of a player handling the transmitter, then the arm handling the FPV Goggles, after the model's own
 * animation. The goggles come second, so a hand on the transmitter leaves it to move the goggles and comes back.
 * {@code PlayerModel} copies the arms to the sleeves after this, and armour layers copy the whole pose, so both
 * follow.
 */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void createRc$poseRcArms(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                     float netHeadYaw, float headPitch, CallbackInfo ci) {
        HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
        TransmitterArms.poseThirdPerson(model, entity, limbSwing, limbSwingAmount, ageInTicks);
        GogglesArms.poseThirdPerson(model, entity, ageInTicks);
    }
}
