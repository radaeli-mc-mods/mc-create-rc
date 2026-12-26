package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The menu behind the RCU's screen: its upgrade slots, then the player's inventory and hotbar, placed by
 * {@link RcuScreenLayout}. Anyone who reaches the block opens it; only who may configure the RCU moves its upgrades,
 * asked again on every click, so losing the right with the screen open locks the slots at once.
 *
 * <p>The server builds it around the block entity's own container; the client builds it from the position and the
 * snapshot the server sent, with an empty stand-in container that the server's slot updates fill.
 */
public final class RcuMenu extends AbstractContainerMenu {
    /** Menu slot of the antenna. */
    public static final int ANTENNA_SLOT = UpgradeType.ANTENNA.slot();
    /** Menu slot of the GPS module. */
    public static final int GPS_SLOT = UpgradeType.GPS.slot();

    private static final int UPGRADE_SLOTS = UpgradeType.values().length;
    private static final int INVENTORY_START = UPGRADE_SLOTS;
    private static final int HOTBAR_START = INVENTORY_START + 27;
    private static final int END = HOTBAR_START + 9;

    private final BlockPos pos;
    @Nullable
    private final RemoteControlUnitBlockEntity unit;
    /** What the server last said about the RCU; on the server itself, {@code null}. */
    @Nullable
    private RcuAccessPayloads.Snapshot snapshot;

    /** Client side, from the extra data of {@code openMenu}. */
    public RcuMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, data.readBlockPos(), new RcuUpgradeContainer(() -> {
        }), null, RcuAccessPayloads.Snapshot.STREAM_CODEC.decode(data));
    }

    /** Server side, around the real container of {@code unit}. */
    public RcuMenu(int id, Inventory inventory, RemoteControlUnitBlockEntity unit) {
        this(id, inventory, unit.getBlockPos(), unit.upgrades(), unit, null);
    }

    private RcuMenu(int id, Inventory inventory, BlockPos pos, Container upgrades,
                    @Nullable RemoteControlUnitBlockEntity unit, @Nullable RcuAccessPayloads.Snapshot snapshot) {
        super(ModContent.RCU_MENU.get(), id);
        this.pos = pos;
        this.unit = unit;
        this.snapshot = snapshot;
        for (UpgradeType type : UpgradeType.values()) {
            addSlot(new Slot(upgrades, type.slot(), RcuScreenLayout.UPGRADE_X, RcuScreenLayout.upgradeY(type.slot())) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return mayChange(inventory.player) && upgrades.canPlaceItem(getContainerSlot(), stack);
                }

                @Override
                public boolean mayPickup(Player player) {
                    return mayChange(player);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, RcuScreenLayout.INVENTORY_X + column * 18,
                        RcuScreenLayout.INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, RcuScreenLayout.INVENTORY_X + column * 18, RcuScreenLayout.HOTBAR_Y));
        }
    }

    /** Whether {@code player} may move the upgrades now. The client only repeats what the server last told it. */
    private boolean mayChange(Player player) {
        if (unit == null) {
            return snapshot != null && snapshot.canEdit();
        }
        return player instanceof ServerPlayer serverPlayer && RcuUpgradeService.mayChange(serverPlayer, unit.owner());
    }

    /** Client side: what the screen shows. */
    public RcuAccessPayloads.Snapshot snapshot() {
        return snapshot;
    }

    /** Client side: the server's newer word on this RCU. */
    public void setSnapshot(RcuAccessPayloads.Snapshot snapshot) {
        this.snapshot = snapshot;
    }

    /** The RCU block this menu is about, in its own level's coordinates (a plot position on a sublevel). */
    public BlockPos pos() {
        return pos;
    }

    /**
     * The player must still be near the block, and the block must still be the one that was opened. Checked on the
     * server, where the sublevel's pose is known.
     */
    @Override
    public boolean stillValid(Player player) {
        if (unit == null) {
            return true;
        }
        return player instanceof ServerPlayer serverPlayer
                && unit.getLevel() instanceof ServerLevel level
                && !unit.isRemoved()
                && level.getBlockEntity(pos) == unit
                && RcuAccessService.withinReach(serverPlayer, level, pos);
    }

    /** A double click gathers from the inventory only: an installed upgrade never jumps to the pointer. */
    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= UPGRADE_SLOTS;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < UPGRADE_SLOTS) {
            if (!moveItemStackTo(stack, INVENTORY_START, END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, UPGRADE_SLOTS, false)) {
            // Not an upgrade, or its slot is taken: move it between the inventory and the hotbar instead.
            boolean moved = index < HOTBAR_START
                    ? moveItemStackTo(stack, HOTBAR_START, END, false)
                    : moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false);
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }
}
