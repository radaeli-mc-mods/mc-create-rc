package com.radaeli.create_rc.fpv.camera;

import com.google.common.collect.ImmutableList;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The value box on the arms of the camera's fork: the angle of its head ({@link CameraAngle}), with one row for each
 * way it turns. It lives beside the field of view's box, so it has a type, a network id and a clipboard key of its own,
 * and leaves saving to {@link FpvCameraBlockEntity}.
 */
public final class CameraAngleBehaviour extends ScrollValueBehaviour {
    public static final BehaviourType<CameraAngleBehaviour> TYPE = new BehaviourType<>();
    private static final int MILESTONE = 15;

    CameraAngleBehaviour(FpvCameraBlockEntity camera) {
        super(Component.translatable("create_rc.fpv_camera.angle"), camera, new CameraAngleBox());
        between(-CameraAngle.MAX, CameraAngle.MAX);
        requiresWrench();
        withFormatter(value -> value + "°");
    }

    @Override
    public BehaviourType<?> getType() {
        return TYPE;
    }

    @Override
    public int netId() {
        return 1;
    }

    @Override
    public String getClipboardKey() {
        return "CameraAngle";
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
    }

    @Override
    public void setValue(int angle) {
        super.setValue(CameraAngle.snap(angle));
    }

    @Override
    public ValueSettingsBoard createBoard(Player player, BlockHitResult hit) {
        return new ValueSettingsBoard(label, CameraAngle.MAX, MILESTONE, ImmutableList.of(way(0), way(1)),
                new ValueSettingsFormatter(this::describe));
    }

    @Override
    public void setValueSettings(Player player, ValueSettings settings, boolean ctrlDown) {
        int angle = CameraAngle.snap(settings.row() == 0 ? settings.value() : -settings.value());
        if (angle != value) {
            setValue(angle);
            playFeedbackSound(this);
        }
    }

    @Override
    public ValueSettings getValueSettings() {
        return new ValueSettings(value < 0 ? 1 : 0, Math.abs(value));
    }

    private MutableComponent describe(ValueSettings settings) {
        return Component.literal(CameraAngle.snap(settings.value()) + "°");
    }

    /** Up and down on a wall; on a floor or a ceiling, towards the camera's heading and away from it. */
    private Component way(int row) {
        Direction facing = blockEntity.getBlockState().getValue(FpvCameraBlock.FACING);
        String[] ways = facing.getAxis().isVertical() ? new String[]{"forward", "back"} : new String[]{"up", "down"};
        return Component.translatable("create_rc.fpv_camera.angle." + ways[row]);
    }
}
