package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.range.AntennaItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The upgrades inside an RCU: one slot per {@link UpgradeType}, one item at most in each. A plain vanilla
 * container, so the menu, the drop on breaking and any inventory tooling work on it without extra code.
 * A change made through the container (the menu, {@link #setItem}) calls {@code onChanged}; loading from NBT
 * does not.
 */
public final class RcuUpgradeContainer implements Container {
    private final NonNullList<ItemStack> items = NonNullList.withSize(UpgradeType.values().length, ItemStack.EMPTY);
    private final Runnable onChanged;

    public RcuUpgradeContainer(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    /** The level (1 to 4) of the installed antenna, or 0 without one. */
    public int antennaTier() {
        ItemStack stack = items.get(UpgradeType.ANTENNA.slot());
        return stack.getItem() instanceof AntennaItem antenna ? antenna.tier().level() : 0;
    }

    /** Whether a GPS module is installed. */
    public boolean hasGps() {
        return !items.get(UpgradeType.GPS.slot()).isEmpty();
    }

    /** Writes the slots under their own tag, so the block entity can keep them beside its other data. */
    public CompoundTag save(HolderLookup.Provider registries) {
        return ContainerHelper.saveAllItems(new CompoundTag(), items, registries);
    }

    /** Replaces the slots from {@link #save}, without notifying: the caller is loading, not changing. */
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        items.clear();
        ContainerHelper.loadAllItems(tag, items, registries);
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= 0 && slot < items.size() && UpgradeType.values()[slot].accepts(stack);
    }

    @Override
    public void setChanged() {
        onChanged.run();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }
}
