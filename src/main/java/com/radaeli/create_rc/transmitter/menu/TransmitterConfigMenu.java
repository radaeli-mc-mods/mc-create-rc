package com.radaeli.create_rc.transmitter.menu;

import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.config.ImportSources;
import com.radaeli.create_rc.transmitter.config.TransmitterImport;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The menu that configures one transmitter. It has real slots only for the import slot and the player's inventory
 * and hotbar; the grid of bindings is not made of slots. The screen draws the bindings from the transmitter's data
 * component ({@link #stack()}) and changes them with the edit payloads of {@code TransmitterPayloads}, each of which
 * carries this menu's {@code containerId} and is checked against it on the server (frequencies are set from the stack
 * the player carries on the cursor, like a ghost slot).
 *
 * <p>The import slot takes a Linked Controller, a Tweaked Controller or a Linked Typewriter. As soon as one is put
 * there its bindings are copied into the transmitter, the original stays where it is, and what did not fit is reported
 * to the screen; closing the menu gives the original back.
 *
 * <p>Slot layout, for a screen 256 wide: the import slot at ({@link #IMPORT_X}, {@link #IMPORT_Y}), the 27 inventory
 * slots from ({@link #INVENTORY_X}, {@link #INVENTORY_Y}) and the hotbar at {@link #HOTBAR_Y}.
 */
public final class TransmitterConfigMenu extends AbstractContainerMenu {
    public static final int IMPORT_X = 8;
    public static final int IMPORT_Y = 8;
    public static final int INVENTORY_X = 48;
    public static final int INVENTORY_Y = 174;
    public static final int HOTBAR_Y = 232;

    /** Menu slot numbers. */
    public static final int IMPORT_SLOT = 0;
    public static final int INVENTORY_START = 1;
    public static final int HOTBAR_START = INVENTORY_START + 27;
    public static final int END = HOTBAR_START + 9;

    private final Inventory inventory;
    private final StackLocator where;
    private final TransmitterTier tier;
    private final SimpleContainer importContainer = new SimpleContainer(1);

    /** Client side, from the extra data of the server's {@code openMenu}: the place and the tier. */
    public TransmitterConfigMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, StackLocator.byOrdinal(data.readVarInt()),
                TransmitterTier.values()[Math.max(0, Math.min(TransmitterTier.values().length - 1, data.readVarInt()))]);
    }

    /** Server side. */
    public TransmitterConfigMenu(int id, Inventory inventory, StackLocator where, TransmitterTier tier) {
        super(ModContent.TRANSMITTER_CONFIG_MENU.get(), id);
        this.inventory = inventory;
        this.where = where;
        this.tier = tier;
        addSlot(new Slot(importContainer, 0, IMPORT_X, IMPORT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return ImportSources.isImportable(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, INVENTORY_X + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, INVENTORY_X + column * 18, HOTBAR_Y));
        }
        importContainer.addListener(this::importChanged);
    }

    /** Where the transmitter is carried; the open payload and tests build from it. */
    public StackLocator where() {
        return where;
    }

    public TransmitterTier tier() {
        return tier;
    }

    public ControlLayout layout() {
        return ControlLayout.of(tier);
    }

    /** The transmitter this menu configures, looked up now in the player's inventory (on either side). */
    public ItemStack stack() {
        return where.resolve(inventory.player);
    }

    /** The import slot's container, for tests. */
    public Container importContainer() {
        return importContainer;
    }

    private void importChanged(Container container) {
        if (inventory.player instanceof ServerPlayer player && !importContainer.getItem(0).isEmpty()) {
            ItemStack transmitter = stack();
            if (!transmitter.isEmpty()) {
                TransmitterImport.run(player, containerId, transmitter, importContainer.getItem(0));
            }
        }
    }

    /** The transmitter must still be where it was, and of the same tier. */
    @Override
    public boolean stillValid(Player player) {
        ItemStack stack = where.resolve(player);
        return stack.getItem() instanceof TransmitterItem item && item.tier() == tier;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        // The original of an import goes back to the player.
        clearContainer(player, importContainer);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == IMPORT_SLOT) {
            if (!moveItemStackTo(stack, INVENTORY_START, END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (ImportSources.isImportable(stack) && !slots.get(IMPORT_SLOT).hasItem()) {
            slots.get(IMPORT_SLOT).setByPlayer(stack.split(1));
        } else {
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
        return stack.getCount() == original.getCount() ? ItemStack.EMPTY : original;
    }
}
