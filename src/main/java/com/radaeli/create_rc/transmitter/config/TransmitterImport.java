package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.ButtonBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.ImportMapper;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import dev.simulated_team.simulated.content.blocks.redstone.linked_typewriter.LinkedTypewriterBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Copies the bindings of another controller into a transmitter (C7, C10, C11): from a controller in the player's
 * inventory chosen on the configuration screen's import slot, or from a placed Linked Typewriter right-clicked with the transmitter in hand. The original is never changed. The
 * placement rules are {@link ImportMapper}'s; this applies them to the item's bindings, takes the carried keys off
 * the slots that only had them as a default, and reports what did not fit.
 *
 * <p>Importing is additive: the slots it fills are overwritten (pair and key), every other slot is kept.
 */
public final class TransmitterImport {
    /** What an import did, for tests and the report to the screen. */
    public record Outcome(ImportSources.Kind kind, int imported, List<ConfigPayloads.LeftOut> leftOut) {
    }

    private TransmitterImport() {
    }

    /**
     * Imports {@code original} into {@code transmitter} and reports to the player and to the configuration screen of
     * {@code session}. Returns whether {@code original} was a controller it could read.
     */
    public static boolean run(ServerPlayer player, int session, ItemStack transmitter, ItemStack original) {
        ImportSources.Origin origin = ImportSources.read(original, player.registryAccess());
        if (origin == null) {
            return false;
        }
        if (origin.kind() == ImportSources.Kind.TRANSMITTER) {
            Outcome outcome = apply(transmitter, original);
            if (outcome == null) {
                return false;
            }
            report(player, session, outcome);
            return true;
        }
        report(player, session, apply(transmitter, origin));
        return true;
    }

    /**
     * Imports what {@code original}, a transmitter of a lower tier, has set into {@code transmitter}: every command
     * the original configured (a pair, a key of its own, a toggle, an axis with anything set) goes to the place it has
     * on the higher tier ({@link ControlLayout#upgradeMap}, the same places an upgrade keeps it in), with the settings
     * it had. What the original left as it came changes nothing; a key the original did not choose leaves the key the
     * target's slot has. The stack is changed in place, the original is only read. Returns {@code null} when
     * {@code original} is not a transmitter of a lower tier than {@code transmitter}.
     */
    public static Outcome apply(ItemStack transmitter, ItemStack original) {
        TransmitterTier to = TransmitterBindings.tierOf(transmitter);
        TransmitterTier from = TransmitterBindings.tierOf(original);
        if (to == null || from == null || from.ordinal() >= to.ordinal()) {
            return null;
        }
        ControlLayout source = ControlLayout.of(from);
        ControlLayout layout = ControlLayout.of(to);
        TransmitterBindings set = TransmitterBindings.of(original);
        TransmitterBindings carried = set.upgraded(from, to);
        TransmitterBindings result = TransmitterBindings.of(transmitter);
        Set<KeyRef> claimed = new HashSet<>();
        Set<String> chosen = new HashSet<>();
        int imported = 0;
        for (ControlLayout.Button button : source.buttons()) {
            ButtonBinding stored = set.buttons().get(button.id());
            String id = ControlLayout.upgradedButton(from, to, button.id());
            if (stored == null || id == null) {
                continue;
            }
            ButtonBinding next = carried.button(layout, id);
            boolean own = !stored.key().equals(button.defaultKey());
            KeyRef key = own ? next.key() : result.button(layout, id).key();
            if (own) {
                claimed.add(key);
                chosen.add(id);
            }
            result = result.withButton(layout, id, new ButtonBinding(next.frequencies(), key, next.toggle()));
            imported++;
        }
        for (ControlLayout.Axis axis : source.axes()) {
            AxisBinding stored = set.axes().get(axis.id());
            String id = ControlLayout.upgradedAxis(from, to, axis.id());
            if (stored == null || id == null) {
                continue;
            }
            AxisBinding next = carried.axis(layout, id);
            AxisBinding current = result.axis(layout, id);
            boolean ownNegative = !stored.negativeKey().equals(axis.defaultNegative());
            boolean ownPositive = !stored.positiveKey().equals(axis.defaultPositive());
            KeyRef negative = ownNegative ? next.negativeKey() : current.negativeKey();
            KeyRef positive = ownPositive ? next.positiveKey() : current.positiveKey();
            if (ownNegative) {
                claimed.add(negative);
                chosen.add(id + "-");
            }
            if (ownPositive) {
                claimed.add(positive);
                chosen.add(id + "+");
            }
            result = result.withAxis(layout, id, new AxisBinding(next.positive(), next.negative(), next.source(),
                    negative, positive, next.travel(), next.sensitivity(), next.deadZone(), next.springBack(),
                    next.springDelayMs()));
            imported++;
        }
        result = result.dropDefaultKeys(layout, claimed, chosen);
        TransmitterBindings.store(transmitter, result);
        return new Outcome(ImportSources.Kind.TRANSMITTER, imported, List.of());
    }

    /** Applies {@code origin} to the transmitter's bindings. The stack is changed in place. */
    public static Outcome apply(ItemStack transmitter, ImportSources.Origin origin) {
        TransmitterTier tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null || origin.kind() == ImportSources.Kind.TRANSMITTER) {
            // A transmitter is imported from its own bindings: apply(ItemStack, ItemStack).
            return new Outcome(origin.kind(), 0, List.of());
        }
        ControlLayout layout = ControlLayout.of(tier);
        TransmitterBindings bindings = TransmitterBindings.of(transmitter);

        ImportMapper.Result result = switch (origin.kind()) {
            case LINKED -> ImportMapper.linked(layout, index -> !origin.pairAt(index).isEmpty());
            case TWEAKED -> ImportMapper.tweaked(layout, index -> !origin.pairAt(index).isEmpty());
            case TRANSMITTER -> throw new IllegalStateException("handled above");
            case TYPEWRITER -> {
                List<ImportSources.Source> keyed = origin.sources().stream()
                        .filter(source -> !source.pair().isEmpty()).toList();
                final TransmitterBindings current = bindings;
                int[] keys = keyed.stream().mapToInt(ImportSources.Source::glfwKey).toArray();
                ImportMapper.Result typed = ImportMapper.typewriter(layout, keys,
                        id -> current.button(layout, id).frequencies().isEmpty());
                // The mapper numbers the entries it was given; map them back to the origin's own numbers.
                yield new ImportMapper.Result(typed.placements().stream()
                        .map(p -> new ImportMapper.Placement(keyed.get(p.source()).index(), p.part(), p.id(), p.key()))
                        .toList(),
                        typed.leftOut().stream().map(i -> keyed.get(i).index()).toList());
            }
        };

        Set<KeyRef> claimed = new HashSet<>();
        Set<String> placed = new HashSet<>();
        for (ImportMapper.Placement placement : result.placements()) {
            ControlLayout.Slot slot = layout.slot(placement.slotRef()).orElse(null);
            if (slot == null) {
                continue;
            }
            bindings = bindings.withPair(layout, slot, origin.pairAt(placement.source()));
            if (!placement.key().isNone()) {
                bindings = bindings.withKey(layout, slot, placement.key());
                claimed.add(placement.key());
            }
            placed.add(slot.ref());
        }
        bindings = bindings.dropDefaultKeys(layout, claimed, placed);
        TransmitterBindings.store(transmitter, bindings);

        List<ConfigPayloads.LeftOut> leftOut = new ArrayList<>();
        for (int index : result.leftOut()) {
            leftOut.add(new ConfigPayloads.LeftOut(describe(origin, index), keyOf(origin, index), origin.pairAt(index)));
        }
        return new Outcome(origin.kind(), result.placements().size(), leftOut);
    }

    private static String describe(ImportSources.Origin origin, int index) {
        return switch (origin.kind()) {
            case LINKED -> "linked." + index;
            case TWEAKED -> index < ImportMapper.TWEAKED_BUTTONS ? "tweaked.button." + index
                    : "tweaked.axis." + (index - ImportMapper.TWEAKED_BUTTONS);
            case TYPEWRITER -> "typewriter";
            case TRANSMITTER -> "transmitter";
        };
    }

    private static KeyRef keyOf(ImportSources.Origin origin, int index) {
        return origin.kind() == ImportSources.Kind.TYPEWRITER ? KeyRef.key(origin.sources().get(index).glfwKey())
                : KeyRef.NONE;
    }

    private static void report(ServerPlayer player, int session, Outcome outcome) {
        PacketDistributor.sendToPlayer(player, new ConfigPayloads.ImportReport(session, outcome.kind().ordinal(),
                outcome.imported(), outcome.leftOut()));
        player.displayClientMessage(outcome.leftOut().isEmpty()
                ? Component.translatable("message.create_rc.transmitter.imported", outcome.imported())
                : Component.translatable("message.create_rc.transmitter.imported_partial", outcome.imported(),
                outcome.leftOut().size()), true);
    }

    /**
     * Right-clicking a placed Linked Typewriter with a transmitter in hand imports its keys, and nothing else happens:
     * the Typewriter's own screen does not open and the transmitter is not put on.
     */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (TransmitterBindings.tierOf(held) == null
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof LinkedTypewriterBlockEntity typewriter)) {
            return;
        }
        // Cancelled rather than denied, so the click does not fall through to Item.use and put the transmitter on.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            report(player, -1, apply(held, ImportSources.read(typewriter)));
        }
    }
}
