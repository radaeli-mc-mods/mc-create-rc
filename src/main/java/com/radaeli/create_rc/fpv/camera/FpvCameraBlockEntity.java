package com.radaeli.create_rc.fpv.camera;

import com.radaeli.create_rc.registry.ModContent;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The persistent data of an FPV camera: its identity, default field of view and, for a static camera, the RCU it
 * is linked to. The data travels with the block through Sable moves, copies and schematics; {@link CameraRegistry}
 * keeps the server index in agreement with it. The data is synchronised to clients.
 *
 * <p>The field of view is set on the block itself (PRD 9.4) with Create's own value box: with a wrench in hand,
 * the box on the front, back, top or bottom of the camera ({@link CameraFovBox}) sets it, in steps of
 * {@link FovSteps#STEP}. The box on either arm of its fork sets the angle of its head ({@link CameraAngleBehaviour}).
 */
public final class FpvCameraBlockEntity extends SmartBlockEntity {
    public static final float DEFAULT_FOV = FovSteps.DEFAULT;
    public static final float MIN_FOV = FovSteps.MIN;
    public static final float MAX_FOV = FovSteps.MAX;

    private static final String TAG_ID = "CameraId";
    private static final String TAG_FOV = "Fov";
    private static final String TAG_ANGLE = "Angle";
    private static final String TAG_LINKED_RCU = "LinkedRcu";

    /** {@code null} until the server assigns an identity. */
    @Nullable
    private UUID cameraId;
    private int fov = FovSteps.DEFAULT;
    @Nullable
    private UUID linkedRcu;
    @Nullable
    private ScrollValueBehaviour fovSetting;
    @Nullable
    private CameraAngleBehaviour angleSetting;

    public FpvCameraBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.FPV_CAMERA_ENTITY.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        fovSetting = new ScrollValueBehaviour(Component.translatable("create_rc.fpv_camera.fov"), this,
                new CameraFovBox())
                .between(FovSteps.MIN, FovSteps.MAX)
                .requiresWrench()
                .withFormatter(value -> value + "°")
                .withCallback(value -> {
                    // The board offers every whole degree; the camera keeps to the same steps as the keys.
                    int stepped = FovSteps.clamp(Math.round(value / (float) FovSteps.STEP) * FovSteps.STEP);
                    fov = stepped;
                    if (fovSetting != null && fovSetting.value != stepped) {
                        fovSetting.value = stepped;
                    }
                });
        // Called from the super constructor, before this class's field initialisers: the default is set here.
        fovSetting.value = FovSteps.DEFAULT;
        behaviours.add(fovSetting);
        angleSetting = new CameraAngleBehaviour(this);
        behaviours.add(angleSetting);
    }

    @Nullable
    public UUID cameraId() {
        return cameraId;
    }

    public void setCameraId(UUID id) {
        this.cameraId = id;
        changed();
    }

    public float fov() {
        return fov;
    }

    public void setFov(float fov) {
        this.fov = Math.round(clampFov(fov));
        if (fovSetting != null) {
            fovSetting.value = this.fov;
        }
        changed();
    }

    /** The angle of the head as the player sets it ({@link CameraAngle}), in degrees. */
    public int angle() {
        return angleSetting == null ? 0 : angleSetting.value;
    }

    public void setAngle(int angle) {
        if (angleSetting != null) {
            angleSetting.setValue(angle);
        }
    }

    /** The pitch of the head in the camera's own axes, in degrees. */
    public int pitch() {
        return CameraAngle.pitch(getBlockState().getValue(FpvCameraBlock.FACING).getStepY(), angle());
    }

    @Nullable
    public UUID linkedRcu() {
        return linkedRcu;
    }

    public void setLinkedRcu(@Nullable UUID rcuId) {
        this.linkedRcu = rcuId;
        changed();
    }

    public static float clampFov(float fov) {
        return Float.isNaN(fov) ? DEFAULT_FOV : Math.max(MIN_FOV, Math.min(MAX_FOV, fov));
    }

    private void changed() {
        setChanged();
        sendData();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            // The NBT of a block moved by Sable is applied after the block is placed, so the identity is
            // judged at the end of the tick instead of here.
            CameraRegistry.scheduleCheck(serverLevel, worldPosition);
        }
    }

    /** Called whenever the block entity goes, removed or unloaded: the in-memory index forgets it either way. */
    @Override
    public void invalidate() {
        super.invalidate();
        if (level instanceof ServerLevel serverLevel) {
            CameraRegistry.onBlockEntityRemoved(serverLevel, worldPosition, cameraId);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        cameraId = tag.hasUUID(TAG_ID) ? tag.getUUID(TAG_ID) : null;
        fov = tag.contains(TAG_FOV) ? Math.round(clampFov(tag.getFloat(TAG_FOV))) : FovSteps.DEFAULT;
        if (fovSetting != null) {
            fovSetting.value = fov;
        }
        if (angleSetting != null) {
            angleSetting.value = CameraAngle.snap(tag.getInt(TAG_ANGLE));
        }
        linkedRcu = tag.hasUUID(TAG_LINKED_RCU) ? tag.getUUID(TAG_LINKED_RCU) : null;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (cameraId != null) {
            tag.putUUID(TAG_ID, cameraId);
        }
        tag.putFloat(TAG_FOV, fov);
        tag.putInt(TAG_ANGLE, angle());
        if (linkedRcu != null) {
            tag.putUUID(TAG_LINKED_RCU, linkedRcu);
        }
    }
}
