package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The menu of an RCU's upgrade slots (PROPOSTA A11): a vanilla container menu, separate from the permissions
 * screen. The upgrade slots come first, then the player's inventory and hotbar, laid out for a 176 x 166 screen.
 *
 * <p>The server builds it around the block entity's own container; the client builds it from the block position the
 * server sent, with an empty stand-in container that the server's slot updates fill.
 */
public final class RcuUpgradesMenu extends AbstractContainerMenu {
    /** Menu slot of the antenna. */
    public static final int ANTENNA_SLOT = UpgradeType.ANTENNA.slot();
    /** Menu slot of the GPS module. */
    public static final int GPS_SLOT = UpgradeType.GPS.slot();
    /** Where the upgrade slots are drawn, one above the other, relative to the screen's top left corner. */
    public static final int UPGRADE_X = 94;
    public static final int ANTENNA_Y = 26;
    public static final int GPS_Y = 62;
    public static final int INVENTORY_Y = 96;
    public static final int HOTBAR_Y = 154;

    private static final int UPGRADE_SLOTS = UpgradeType.values().length;
    private static final int INVENTORY_START = UPGRADE_SLOTS;
    private static final int HOTBAR_START = INVENTORY_START + 27;
    private static final int END = HOTBAR_START + 9;

    private final BlockPos pos;
    private final UUID rcuId;
    @Nullable
    private final RemoteControlUnitBlockEntity unit;
    private final Container upgrades;

    /** Client side, from the extra data of {@code openMenu}: the position of the RCU block and its installation id. */
    public RcuUpgradesMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, data.readBlockPos(), data.readUUID(), new RcuUpgradeContainer(() -> {
        }), null);
    }

    /** Server side, around the real container of {@code unit}, the installation {@code rcuId}. */
    public RcuUpgradesMenu(int id, Inventory inventory, RemoteControlUnitBlockEntity unit, UUID rcuId) {
        this(id, inventory, unit.getBlockPos(), rcuId, unit.upgrades(), unit);
    }

    private RcuUpgradesMenu(int id, Inventory inventory, BlockPos pos, UUID rcuId, Container upgrades,
                            @Nullable RemoteControlUnitBlockEntity unit) {
        super(ModContent.RCU_UPGRADES_MENU.get(), id);
        this.pos = pos;
        this.rcuId = rcuId;
        this.unit = unit;
        this.upgrades = upgrades;
        for (UpgradeType type : UpgradeType.values()) {
            addSlot(new Slot(upgrades, type.slot(), UPGRADE_X, slotY(type)) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return upgrades.canPlaceItem(getContainerSlot(), stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, HOTBAR_Y));
        }
    }

    /** The height on the screen of {@code type}'s slot. */
    public static int slotY(UpgradeType type) {
        return switch (type) {
            case ANTENNA -> ANTENNA_Y;
            case GPS -> GPS_Y;
        };
    }

    /** The RCU block this menu is about, in its own level's coordinates (a plot position on a sublevel). */
    public BlockPos pos() {
        return pos;
    }

    /** The installation this menu belongs to, so the screen can go back to its home. */
    public UUID rcuId() {
        return rcuId;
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

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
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
