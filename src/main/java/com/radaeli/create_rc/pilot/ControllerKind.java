package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.integration.Integrations;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The controllers that can pilot. Each kind keeps its own mod's behaviour: its client decides which hand is in
 * use and when the controller is active, and its server reads the frequencies from that same item.
 *
 * <p>The Tweaked Controller is recognised by its registry name, so this class never loads a class of that mod.
 * Without the mod installed no item carries that name and the kind matches nothing.
 */
public enum ControllerKind {
    /** Create's Linked Controller. */
    LINKED,
    /** Create: Tweaked Controllers' Tweaked Linked Controller (optional). */
    TWEAKED;

    private static final ControllerKind[] KINDS = values();
    private static final ResourceLocation TWEAKED_ITEM =
            ResourceLocation.fromNamespaceAndPath(Integrations.TWEAKED, "tweaked_linked_controller");

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return switch (this) {
            case LINKED -> stack.getItem() instanceof LinkedControllerItem;
            case TWEAKED -> TWEAKED_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        };
    }

    /** Whether {@code stack} is a controller of any kind. */
    public static boolean isController(ItemStack stack) {
        for (ControllerKind kind : KINDS) {
            if (kind.matches(stack)) {
                return true;
            }
        }
        return false;
    }

    /** The kind with this ordinal, or {@link #LINKED} for a value no client should send. */
    public static ControllerKind byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < KINDS.length ? KINDS[ordinal] : LINKED;
    }

    public static ControllerKind[] all() {
        return KINDS.clone();
    }
}
