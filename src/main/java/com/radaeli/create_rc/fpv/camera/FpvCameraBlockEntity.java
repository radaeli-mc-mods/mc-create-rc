package com.radaeli.create_rc.fpv.camera;

import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The persistent data of an FPV camera: its identity, field of view and, for a static camera, the RCU it is
 * linked to. The data travels with the block through Sable moves, copies and schematics; {@link CameraRegistry}
 * keeps the server index in agreement with it. The data is synchronised to clients.
 */
public final class FpvCameraBlockEntity extends BlockEntity {
    public static final float DEFAULT_FOV = 70.0F;
    public static final float MIN_FOV = 30.0F;
    public static final float MAX_FOV = 110.0F;

    private static final String TAG_ID = "CameraId";
    private static final String TAG_FOV = "Fov";
    private static final String TAG_LINKED_RCU = "LinkedRcu";

    /** {@code null} until the server assigns an identity. */
    @Nullable
    private UUID cameraId;
    private float fov = DEFAULT_FOV;
    @Nullable
    private UUID linkedRcu;

    public FpvCameraBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.FPV_CAMERA_ENTITY.get(), pos, state);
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
        this.fov = clampFov(fov);
        changed();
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
        return Float.isNaN(fov) ? DEFAULT_FOV : Mth.clamp(fov, MIN_FOV, MAX_FOV);
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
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

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            CameraRegistry.onBlockEntityRemoved(serverLevel, worldPosition, cameraId);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cameraId = tag.hasUUID(TAG_ID) ? tag.getUUID(TAG_ID) : null;
        fov = tag.contains(TAG_FOV) ? clampFov(tag.getFloat(TAG_FOV)) : DEFAULT_FOV;
        linkedRcu = tag.hasUUID(TAG_LINKED_RCU) ? tag.getUUID(TAG_LINKED_RCU) : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (cameraId != null) {
            tag.putUUID(TAG_ID, cameraId);
        }
        tag.putFloat(TAG_FOV, fov);
        if (linkedRcu != null) {
            tag.putUUID(TAG_LINKED_RCU, linkedRcu);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
