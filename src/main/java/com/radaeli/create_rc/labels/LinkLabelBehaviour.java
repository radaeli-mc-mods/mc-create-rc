package com.radaeli.create_rc.labels;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.api.event.BlockEntityBehaviourEvent;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The label of a Redstone Link, kept on the link itself through Create's behaviours: it is saved, synchronised and moved
 * with the block, on a vehicle or in the world, and goes with it into schematics.
 */
public final class LinkLabelBehaviour extends BlockEntityBehaviour {
    public static final BehaviourType<LinkLabelBehaviour> TYPE = new BehaviourType<>("create_rc_label");
    private static final String TAG_LABEL = "create_rc:Label";

    private String label = "";

    private LinkLabelBehaviour(SmartBlockEntity link) {
        super(link);
    }

    /** Gives every Redstone Link a place for its label, on both sides. */
    public static void onBehaviours(BlockEntityBehaviourEvent event) {
        event.forType(AllBlockEntityTypes.REDSTONE_LINK.get(), link -> event.attach(new LinkLabelBehaviour(link)));
    }

    /** The label of the link at {@code entity}; empty when it has none or is no Redstone Link. */
    public static String labelOf(BlockEntity entity) {
        LinkLabelBehaviour behaviour = get(entity, TYPE);
        return behaviour == null ? "" : behaviour.label;
    }

    public String label() {
        return label;
    }

    public void setLabel(String typed) {
        String kept = SignalLabel.clean(typed);
        if (!kept.equals(label)) {
            label = kept;
            blockEntity.notifyUpdate();
        }
    }

    @Override
    public BehaviourType<?> getType() {
        return TYPE;
    }

    @Override
    public boolean isSafeNBT() {
        return true;
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (!label.isEmpty()) {
            tag.putString(TAG_LABEL, label);
        }
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        label = SignalLabel.clean(tag.getString(TAG_LABEL));
    }
}
