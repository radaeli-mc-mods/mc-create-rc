package com.radaeli.create_rc.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cancels vanilla 2D custom-head item rendering when wearing FPV Goggles,
 * since {@link com.radaeli.create_rc.client.fpv.FpvGogglesLayer} renders the 3D worn model.
 */
@Mixin(CustomHeadLayer.class)
public abstract class CustomHeadLayerMixin<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void createRc$skipFpvGogglesCustomHead(
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            T livingEntity,
            float limbSwing,
            float limbSwingAmount,
            float partialTicks,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci) {
        if (livingEntity.getItemBySlot(EquipmentSlot.HEAD).is(ModContent.FPV_GOGGLES.get())) {
            ci.cancel();
        }
    }
}
