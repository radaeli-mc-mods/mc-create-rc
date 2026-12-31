package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Stores the RCU identity, owner and access settings on the block itself, so they travel with the
 * block through assembly, disassembly and copies. The server index is kept in agreement with this
 * data by {@link RcuRegistry}.
 *
 * <p>The upgrades (antenna, GPS) are kept in the same NBT, so they travel with the block through assembly,
 * disassembly and merges. Their effect is derived from them: the block state and the index entry's copy follow the
 * slots, on every change and again whenever the block is checked.
 */
public final class RemoteControlUnitBlockEntity extends BlockEntity {
    private static final String TAG_ID = "RcuId";
    private static final String TAG_OWNER = "Owner";
    private static final String TAG_ACCESS_MODE = "AccessMode";
    private static final String TAG_ALLOWED = "AllowedPlayers";
    private static final String TAG_UPGRADES = "Upgrades";
    private static final String TAG_REDSTONE_OUTPUT = "RedstoneOutput";
    private static final String TAG_NAME = "UnitName";
    /** Only in what clients are sent, never saved. */
    private static final String TAG_PILOT = "Pilot";

    /** {@code null} until the server assigns an identity. */
    private UUID rcuId;
    private UUID owner;
    private AccessMode accessMode = AccessMode.PUBLIC;
    private Set<UUID> allowedPlayers = new LinkedHashSet<>();
    /** Whether the block emits redstone while piloted; off until the owner turns it on. */
    private boolean redstoneOutput;
    /** The name the owner gave it, or empty. It goes with the block: breaking the RCU loses it. */
    private String unitName = "";
    /** Who is piloting through this RCU now, for clients to see: the dish antenna follows them. */
    @Nullable
    private UUID pilot;
    private final RcuUpgradeContainer upgrades = new RcuUpgradeContainer(this::upgradesChanged);

    public RemoteControlUnitBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.REMOTE_CONTROL_UNIT_ENTITY.get(), pos, state);
    }

    public UUID rcuId() {
        return rcuId;
    }

    public void setRcuId(UUID id) {
        this.rcuId = id;
        setChanged();
    }

    public UUID owner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    public AccessMode accessMode() {
        return accessMode;
    }

    /** Players added to the shared list. Read-only: change it through {@link #setAccess}. */
    public Set<UUID> allowedPlayers() {
        return Collections.unmodifiableSet(allowedPlayers);
    }

    /** Replaces the access settings. The caller is responsible for the index and for authorisation. */
    public void setAccess(AccessMode mode, Set<UUID> allowed) {
        this.accessMode = mode;
        this.allowedPlayers = new LinkedHashSet<>(allowed);
        setChanged();
    }

    /**
     * Whether the block emits redstone while a pilot is active ({@link com.radaeli.create_rc.pilot.PilotOutput}). Off
     * by default, so an RCU placed against a contraption's controls does not drive them.
     */
    public boolean redstoneOutput() {
        return redstoneOutput;
    }

    /** The caller is responsible for authorisation and for updating the neighbours. */
    public void setRedstoneOutput(boolean enabled) {
        this.redstoneOutput = enabled;
        setChanged();
    }

    public String unitName() {
        return unitName;
    }

    /** The caller is responsible for authorisation and for the index ({@link RcuRegistry#rename}). */
    void setUnitName(String name) {
        this.unitName = name;
        setChanged();
    }

    /** The connected pilot, or null; with more than one, whoever connected first. Known to clients. */
    @Nullable
    public UUID pilot() {
        return pilot;
    }

    /** Set from the live sessions by {@link com.radaeli.create_rc.pilot.PilotOutput}, which also tells the clients. */
    public void setPilot(@Nullable UUID pilot) {
        this.pilot = pilot;
    }

    /** Clients are told who pilots and nothing else: the rest of what the block keeps is the owner's business. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        // Always present, since a client does not read an empty tag.
        tag.putString(TAG_PILOT, pilot == null ? "" : pilot.toString());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The upgrade slots. Changing them through the container updates the block state and the index. */
    public RcuUpgradeContainer upgrades() {
        return upgrades;
    }

    /** The level (1 to 4) of the installed antenna, or 0 without one. */
    public int antennaTier() {
        return upgrades.antennaTier();
    }

    /** What the index copies of the upgrade slots. */
    public UpgradeMirror upgradeMirror() {
        return new UpgradeMirror(antennaTier(), upgrades.hasGps());
    }

    private void upgradesChanged() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            RcuRegistry.upgradesChanged(serverLevel, this);
        }
    }

    /** Makes the block state's upgrades agree with the slots. Server side; a no-op when it already does. */
    void syncUpgradeState() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        BlockState state = getBlockState();
        if (!state.hasProperty(RemoteControlUnitBlock.ANTENNA)) {
            return;
        }
        BlockState shown = state.setValue(RemoteControlUnitBlock.ANTENNA, antennaTier())
                .setValue(RemoteControlUnitBlock.GPS, upgrades.hasGps());
        if (shown != state) {
            level.setBlock(worldPosition, shown, Block.UPDATE_ALL);
        }
    }

    /** Drops what the upgrade slots hold, for a block that is being broken. */
    void dropUpgrades(Level where, BlockPos pos) {
        Containers.dropContents(where, pos, upgrades);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            // The NBT of a block moved by Sable is applied after the block is placed, so the check
            // is deferred to the end of the tick instead of reading the identity here.
            RcuRegistry.scheduleCheck(serverLevel, worldPosition);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pilot = tag.getString(TAG_PILOT).isEmpty() ? null : UUID.fromString(tag.getString(TAG_PILOT));
        rcuId = tag.hasUUID(TAG_ID) ? tag.getUUID(TAG_ID) : null;
        owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        if (tag.contains(TAG_ACCESS_MODE)) {
            accessMode = AccessMode.fromSerializedName(tag.getString(TAG_ACCESS_MODE));
        }
        allowedPlayers = UuidLists.read(tag.getList(TAG_ALLOWED, Tag.TAG_STRING));
        upgrades.load(tag.getCompound(TAG_UPGRADES), registries);
        redstoneOutput = tag.getBoolean(TAG_REDSTONE_OUTPUT);
        unitName = RcuName.clean(tag.getString(TAG_NAME));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (rcuId != null) {
            tag.putUUID(TAG_ID, rcuId);
        }
        if (owner != null) {
            tag.putUUID(TAG_OWNER, owner);
        }
        tag.putString(TAG_ACCESS_MODE, accessMode.name());
        tag.put(TAG_ALLOWED, UuidLists.write(allowedPlayers));
        tag.put(TAG_UPGRADES, upgrades.save(registries));
        tag.putBoolean(TAG_REDSTONE_OUTPUT, redstoneOutput);
        if (!unitName.isEmpty()) {
            tag.putString(TAG_NAME, unitName);
        }
    }
}
