package com.radaeli.create_rc.mixin.client;

import com.radaeli.create_rc.client.fpv.GogglesArms;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Poses the free arm of a player handling the FPV Goggles, after the model's own animation. {@code PlayerModel}
 * copies the arms to the sleeves after this, and armour layers copy the whole pose, so both follow.
 */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void createRc$poseGogglesArm(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                         float netHeadYaw, float headPitch, CallbackInfo ci) {
        GogglesArms.poseThirdPerson((HumanoidModel<?>) (Object) this, entity, ageInTicks);
    }
}
