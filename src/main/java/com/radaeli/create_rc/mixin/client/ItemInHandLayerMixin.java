package com.radaeli.create_rc.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.radaeli.create_rc.client.fpv.GogglesArms;
import com.radaeli.create_rc.client.transmitter.TransmitterArms;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides what a hand holds while it handles the FPV Goggles or the transmitter, in third person. */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void createRc$hideWhileHandlingGoggles(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                                   HumanoidArm arm, PoseStack poseStack, MultiBufferSource buffer,
                                                   int packedLight, CallbackInfo ci) {
        if (GogglesArms.busy(entity, arm) || TransmitterArms.busy(entity, arm)) {
            ci.cancel();
        }
    }
}
