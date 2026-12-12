package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerItem;
import dev.simulated_team.simulated.content.blocks.redstone.linked_typewriter.LinkedTypewriterBlockEntity;
import dev.simulated_team.simulated.content.blocks.redstone.linked_typewriter.LinkedTypewriterEntries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the bindings of the controllers a transmitter can import from (C7): Create's Linked Controller, Create: Tweaked
 * Controllers' Tweaked Linked Controller and the Linked Typewriter of Simulated (with Aeronautics), as an item or as a
 * placed block, and a transmitter of a lower tier (it has no commands to list here: {@link TransmitterImport} reads its
 * bindings itself). Each is read for what it is stored as, so nothing here loads a class of the optional mod:
 *
 * <ul>
 *     <li>Linked Controller: the {@code create:linked_controller_items} component, twelve ghost slots, a pair every
 *     two, in Create's button order (W S A D Space Shift).</li>
 *     <li>Tweaked: the {@code create_tweaked_controllers:tweaked_controller_items} component (found by its registry
 *     name), fifty slots; pair {@code i} is the button {@code i} of GLFW's gamepad for {@code i < 15}, then ten axis
 *     directions.</li>
 *     <li>Typewriter: {@code minecraft:block_entity_data} with the {@code Keys} list, each entry a GLFW key and its
 *     two items; read with the Typewriter's own codec.</li>
 * </ul>
 */
public final class ImportSources {
    public enum Kind { LINKED, TWEAKED, TYPEWRITER, TRANSMITTER }

    /** One command of the origin: its number there, its pair (maybe empty) and, for the Typewriter, its key (else -1). */
    public record Source(int index, FrequencyPair pair, int glfwKey) {
    }

    public record Origin(Kind kind, List<Source> sources) {
        public FrequencyPair pairAt(int index) {
            return index >= 0 && index < sources.size() ? sources.get(index).pair() : FrequencyPair.EMPTY;
        }
    }

    private static final ResourceLocation TWEAKED_ITEM =
            ResourceLocation.fromNamespaceAndPath(Integrations.TWEAKED, "tweaked_linked_controller");
    private static final ResourceLocation TWEAKED_COMPONENT =
            ResourceLocation.fromNamespaceAndPath(Integrations.TWEAKED, "tweaked_controller_items");
    private static final ResourceLocation TYPEWRITER_ITEM =
            ResourceLocation.fromNamespaceAndPath("simulated", "linked_typewriter");

    private ImportSources() {
    }

    /**
     * Whether a transmitter of tier {@code target} can import {@code stack}: any controller of the other kinds, or a
     * transmitter of a lower tier (a T2 takes a T1, a T3 a T1 or a T2).
     */
    public static boolean isImportable(ItemStack stack, TransmitterTier target) {
        Kind kind = kindOf(stack);
        return kind != null && (kind != Kind.TRANSMITTER || TransmitterBindings.tierOf(stack).ordinal() < target.ordinal());
    }

    @Nullable
    public static Kind kindOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof LinkedControllerItem) {
            return Kind.LINKED;
        }
        if (TransmitterBindings.tierOf(stack) != null) {
            return Kind.TRANSMITTER;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (TWEAKED_ITEM.equals(id)) {
            return Kind.TWEAKED;
        }
        return TYPEWRITER_ITEM.equals(id) ? Kind.TYPEWRITER : null;
    }

    /** The commands of an importable item, or {@code null} for any other stack. */
    @Nullable
    public static Origin read(ItemStack stack, HolderLookup.Provider registries) {
        Kind kind = kindOf(stack);
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case LINKED -> pairs(kind, stack.getOrDefault(AllDataComponents.LINKED_CONTROLLER_ITEMS,
                    ItemContainerContents.EMPTY));
            case TWEAKED -> pairs(kind, tweakedContents(stack));
            case TYPEWRITER -> typewriter(stack, registries);
            case TRANSMITTER -> new Origin(kind, List.of());
        };
    }

    /** The commands of a Typewriter placed in the world. */
    public static Origin read(LinkedTypewriterBlockEntity typewriter) {
        return entries(typewriter.getTypewriterEntries());
    }

    private static ItemContainerContents tweakedContents(ItemStack stack) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(TWEAKED_COMPONENT);
        return type != null && stack.get(type) instanceof ItemContainerContents contents
                ? contents : ItemContainerContents.EMPTY;
    }

    private static Origin pairs(Kind kind, ItemContainerContents contents) {
        List<Source> sources = new ArrayList<>();
        int slots = contents.getSlots();
        for (int pair = 0; pair * 2 < slots; pair++) {
            ItemStack first = contents.getStackInSlot(pair * 2);
            ItemStack second = pair * 2 + 1 < slots ? contents.getStackInSlot(pair * 2 + 1) : ItemStack.EMPTY;
            sources.add(new Source(pair, FrequencyPair.of(first, second), -1));
        }
        return new Origin(kind, sources);
    }

    private static Origin typewriter(ItemStack stack, HolderLookup.Provider registries) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        ListTag keys = data == null ? new ListTag() : data.copyTag().getList("Keys", Tag.TAG_COMPOUND);
        return entries(LinkedTypewriterEntries.readKeys(registries, keys, BlockPos.ZERO));
    }

    private static Origin entries(LinkedTypewriterEntries entries) {
        List<Source> sources = new ArrayList<>();
        int index = 0;
        for (LinkedTypewriterEntries.KeyboardEntry entry : entries.getEntries()) {
            sources.add(new Source(index++, FrequencyPair.of(entry.getAsCouple()), entry.getGLFWKeyCode()));
        }
        return new Origin(Kind.TYPEWRITER, sources);
    }
}
