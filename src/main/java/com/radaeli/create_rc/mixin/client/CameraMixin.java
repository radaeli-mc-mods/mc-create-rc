package com.radaeli.create_rc.mixin.client;

import com.radaeli.create_rc.client.fpv.RemoteView;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The virtual camera (PRD 9.3, 11.2): while a remote frame is rendered, the main camera ends its setup at the
 * remote camera's pose. Rendering uses only the position and the rotation quaternion, which are set from the
 * full 3D orientation without any Euler conversion; the angle fields are filled afterwards only for code that
 * reads them. The player entity is not touched. The sound listener follows the main camera, so it follows the
 * remote camera as well while the view is shown.
 */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow
    @Final
    private static Vector3f FORWARDS;
    @Shadow
    @Final
    private static Vector3f UP;
    @Shadow
    @Final
    private static Vector3f LEFT;
    @Shadow
    @Final
    private Quaternionf rotation;
    @Shadow
    @Final
    private Vector3f forwards;
    @Shadow
    @Final
    private Vector3f up;
    @Shadow
    @Final
    private Vector3f left;
    @Shadow
    private float xRot;
    @Shadow
    private float yRot;
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "setup", at = @At("TAIL"))
    private void createRc$remotePose(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                     float partialTick, CallbackInfo ci) {
        if (!RemoteView.isRendering()) {
            return;
        }
        RemoteView.Pose pose = RemoteView.pose(partialTick);
        if (pose == null) {
            return;
        }
        rotation.set(pose.rotation());
        FORWARDS.rotate(rotation, forwards);
        UP.rotate(rotation, up);
        LEFT.rotate(rotation, left);
        xRot = (float) Math.toDegrees(Math.asin(-Math.max(-1.0F, Math.min(1.0F, forwards.y))));
        yRot = (float) Math.toDegrees(Math.atan2(-forwards.x, forwards.z));
        setPosition(pose.position());
        if (RemoteView.isLocalRendering()) {
            // The player's own level draws the view, and vanilla skips the camera entity unless the camera is
            // detached: with it the body shows (the first-person hand is cancelled separately). The field, not the
            // handler's parameter of the same name.
            this.detached = true;
        }
    }
}
