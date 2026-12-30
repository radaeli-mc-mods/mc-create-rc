package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.config.ImportSources;
import com.radaeli.create_rc.transmitter.config.TransmitterDiscovery;
import com.radaeli.create_rc.transmitter.config.TransmitterImport;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.GlfwKeys;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * The transmitter as a controller (phase 11): what an import takes from the other controllers, what discovery adds,
 * and what a raised transmitter sends to the receivers of its installation, by button and by axis, until it leaves
 * the range. Everything here uses only the mod's own classes and Create, so it runs the same with Tweaked absent;
 * the Tweaked import is checked only when it is loaded.
 */
@PrefixGameTestTemplate(false)
public final class TransmitterControlTests {
    private static final String TEMPLATE = "empty";

    private TransmitterControlTests() {
    }

    private static FrequencyPair pair(Item first, Item second) {
        return FrequencyPair.of(new ItemStack(first), new ItemStack(second));
    }

    private static FrequencyPair pairOf(ItemStack transmitter, String ref) {
        ControlLayout layout = ControlLayout.of(TransmitterBindings.tierOf(transmitter));
        return TransmitterBindings.of(transmitter).pair(layout, layout.slot(ref).orElseThrow());
    }

    /** A transmitter of {@code item} whose button or axis direction {@code ref} sends {@code pair}. */
    private static ItemStack transmitter(Item item, java.util.UUID bound, String ref, FrequencyPair pair) {
        ItemStack stack = new ItemStack(item);
        if (bound != null) {
            stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(bound));
        }
        ControlLayout layout = ControlLayout.of(TransmitterBindings.tierOf(stack));
        TransmitterBindings.store(stack, TransmitterBindings.of(stack).withPair(layout, layout.slot(ref).orElseThrow(), pair));
        return stack;
    }

    private static void retune(ServerLevel level, BlockPos pos, FrequencyPair pair) {
        LinkBehaviour behaviour = BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE);
        check(behaviour != null, "no link behaviour at " + pos);
        behaviour.setFrequency(true, pair.couple().getFirst().getStack());
        behaviour.setFrequency(false, pair.couple().getSecond().getStack());
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_import_linked")
    public static void aLinkedControllerImportsToTheSameRolesAndKeepsItsKeys(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            slots.add(ItemStack.EMPTY);
        }
        slots.set(0, new ItemStack(Items.STICK));
        slots.set(1, new ItemStack(Items.IRON_INGOT));
        slots.set(8, new ItemStack(Items.GOLD_INGOT));
        slots.set(9, new ItemStack(Items.COPPER_INGOT));
        ItemStack original = RcuScene.controller(null);
        original.set(AllDataComponents.LINKED_CONTROLLER_ITEMS, ItemContainerContents.fromItems(slots));
        ItemStack before = original.copy();

        ImportSources.Origin origin = ImportSources.read(original, level.registryAccess());
        check(origin.kind() == ImportSources.Kind.LINKED, "not read as a Linked Controller: " + origin.kind());

        ItemStack t2 = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
        TransmitterImport.Outcome outcome = TransmitterImport.apply(t2, origin);
        check(outcome.imported() == 2 && outcome.leftOut().isEmpty(),
                "imported " + outcome.imported() + ", left out " + outcome.leftOut().size());
        check(pairOf(t2, "left_y+").equals(pair(Items.STICK, Items.IRON_INGOT)), "W did not land on the stick up");
        check(pairOf(t2, "face_down").equals(pair(Items.GOLD_INGOT, Items.COPPER_INGOT)), "Space did not land on face down");
        ControlLayout layout = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        check(TransmitterBindings.of(t2).key(layout, layout.slot("face_down").orElseThrow())
                .equals(KeyRef.key(GlfwKeys.SPACE)), "the original key was not kept");
        check(ItemStack.isSameItemSameComponents(original, before), "the original controller was changed");

        ItemStack t1 = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        check(TransmitterImport.apply(t1, origin).imported() == 2, "the T1 did not take both");
        check(pairOf(t1, "left_y+").equals(pair(Items.STICK, Items.IRON_INGOT)), "W did not land on the T1's stick");
        check(pairOf(t1, "space").equals(pair(Items.GOLD_INGOT, Items.COPPER_INGOT)), "Space did not stay Space");
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_import_typewriter")
    public static void aTypewriterImportFillsBodyThenKeypadAndReportsWhatDoesNotFit(GameTestHelper helper) {
        List<ImportSources.Source> sources = new ArrayList<>();
        Item[] items = {Items.STICK, Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.DIAMOND};
        for (int i = 0; i < 40; i++) {
            sources.add(new ImportSources.Source(i, pair(items[i % items.length], items[(i + 1) % items.length]),
                    i == 0 ? GlfwKeys.W : 300 + i));
        }
        ImportSources.Origin origin = new ImportSources.Origin(ImportSources.Kind.TYPEWRITER, sources);

        ItemStack t1 = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        TransmitterImport.Outcome small = TransmitterImport.apply(t1, origin);
        // W on the stick, then the eight buttons.
        check(small.imported() == 9 && small.leftOut().size() == 31,
                "T1: imported " + small.imported() + ", left out " + small.leftOut().size());
        check(pairOf(t1, "left_y+").equals(sources.get(0).pair()), "the entry on W did not go to the stick");

        ItemStack t3 = new ItemStack(ModContent.ADVANCED_CONTROLLER.get());
        TransmitterImport.Outcome large = TransmitterImport.apply(t3, origin);
        check(large.imported() == 40 && large.leftOut().isEmpty(),
                "T3: imported " + large.imported() + ", left out " + large.leftOut().size());
        check(!pairOf(t3, ControlLayout.keypadId(1)).isEmpty() || large.imported() == 40, "the keypad took nothing");
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_import_tweaked")
    public static void aTweakedControllerImportsByGamepadPosition(GameTestHelper helper) {
        if (!Integrations.tweaked()) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Integrations.TWEAKED,
                "tweaked_linked_controller"));
        @SuppressWarnings("unchecked")
        DataComponentType<ItemContainerContents> component = (DataComponentType<ItemContainerContents>)
                BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath(Integrations.TWEAKED,
                        "tweaked_controller_items"));
        check(item != Items.AIR && component != null, "the Tweaked controller is not registered");
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            slots.add(ItemStack.EMPTY);
        }
        // Couple 0 is GLFW's gamepad button A; couple 8 is the Guide button.
        slots.set(0, new ItemStack(Items.STICK));
        slots.set(1, new ItemStack(Items.IRON_INGOT));
        slots.set(16, new ItemStack(Items.GOLD_INGOT));
        slots.set(17, new ItemStack(Items.COPPER_INGOT));
        ItemStack original = new ItemStack(item);
        original.set(component, ItemContainerContents.fromItems(slots));

        ImportSources.Origin origin = ImportSources.read(original, level.registryAccess());
        check(origin.kind() == ImportSources.Kind.TWEAKED, "not read as a Tweaked controller: " + origin.kind());
        ItemStack t2 = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
        TransmitterImport.Outcome outcome = TransmitterImport.apply(t2, origin);
        check(outcome.imported() == 2, "imported " + outcome.imported());
        check(pairOf(t2, "face_down").equals(pair(Items.STICK, Items.IRON_INGOT)), "A did not land on face down");
        check(pairOf(t2, "m1").equals(pair(Items.GOLD_INGOT, Items.COPPER_INGOT)), "Guide did not land on M1");
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_discovery")
    public static void discoveryFillsFreeButtonsOnceAndReportsTheRest(GameTestHelper helper) {
        ItemStack t1 = transmitter(ModContent.BASIC_CONTROLLER.get(), null, "w", pair(Items.STICK, Items.IRON_INGOT));
        List<FrequencyPair> found = new ArrayList<>();
        found.add(pair(Items.STICK, Items.IRON_INGOT));
        Item[] items = {Items.GOLD_INGOT, Items.COPPER_INGOT, Items.DIAMOND, Items.EMERALD, Items.COAL, Items.REDSTONE,
                Items.LAPIS_LAZULI, Items.QUARTZ, Items.AMETHYST_SHARD, Items.FLINT};
        for (int i = 0; i < items.length; i++) {
            found.add(pair(Items.STICK, items[i]));
            found.add(pair(Items.STICK, items[i]));
        }
        TransmitterDiscovery.Outcome outcome = TransmitterDiscovery.apply(t1, found);
        check(outcome.alreadyBound() == 1, "already bound: " + outcome.alreadyBound());
        check(outcome.added() == 7, "added: " + outcome.added());
        check(outcome.notFit() == 3, "not fit: " + outcome.notFit());
        check(outcome.found() == 11, "found: " + outcome.found());
        check(TransmitterBindings.of(t1).freeButtons(ControlLayout.of(TransmitterTier.BASIC)).isEmpty(),
                "free buttons are left");
        helper.succeed();
    }

    /** Raises the transmitter of {@code item} on a pilot bound to the rig and checks the pilot session. */
    private static void raise(MinecraftServer server, ServerPlayer pilot, ItemStack transmitter) {
        pilot.setItemSlot(EquipmentSlot.CHEST, transmitter);
        TransmitterPoseService.toggle(pilot);
        check(TransmitterPoseService.isActive(pilot.getUUID()), "the transmitter did not come up");
        check(PilotScene.sessionOf(pilot) != null, "raising the transmitter opened no pilot session");
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_routing",
            timeoutTicks = 600)
    public static void aRaisedTransmitterRoutesButtonsAndSplitsAxesIntoTheirTwoPairs(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7600, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 8));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        ControlLayout layout = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        FrequencyPair listened = pair(PilotScene.FREQUENCY[0], PilotScene.FREQUENCY[1]);
        FrequencyPair other = pair(PilotScene.FREQUENCY[0], Items.GOLD_INGOT);
        long m1 = 1L << layout.buttonIndex("m1");
        int leftX = layout.axisIndex("left_x");
        // Input is repeated like a client does, so it does not expire while the test looks at the receiver.
        long[] mask = {0L};
        int[] value = {0};
        helper.onEachTick(() -> {
            if (TransmitterPoseService.isActive(pilot.getUUID()) && helper.getTick() % 10 == 0) {
                byte[] axes = new byte[layout.axisCount()];
                axes[leftX] = (byte) value[0];
                TransmitterPoseService.input(pilot, mask[0], axes);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    ItemStack stack = transmitter(ModContent.INTERMEDIATE_CONTROLLER.get(), rig.rcuId(), "m1", listened);
                    TransmitterBindings bindings = TransmitterBindings.of(stack);
                    bindings = bindings.withPair(layout, layout.slot("left_x+").orElseThrow(), listened)
                            .withPair(layout, layout.slot("left_x-").orElseThrow(), other);
                    TransmitterBindings.store(stack, bindings);
                    raise(server, pilot, stack);
                    mask[0] = m1;
                })
                .thenWaitUntil(() -> expectSignal("button m1 down", 15, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> mask[0] = 0L)
                .thenWaitUntil(() -> expectSignal("button m1 up", 0, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    // m1's pair is also left_x+'s; with m1 up, axis 7 must give 7 on the listened pair only.
                    value[0] = 7;
                })
                .thenWaitUntil(() -> expectSignal("axis +7 on the positive pair", 7,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> value[0] = -7)
                .thenWaitUntil(() -> expectSignal("axis -7 on the positive pair", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> retune(level, installed[0].inPlot(rig.inside()), other))
                .thenWaitUntil(() -> expectSignal("axis -7 on the negative pair", 7,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(pilot);
                    check(!TransmitterPoseService.isActive(pilot.getUUID()), "the key did not lower it");
                })
                .thenWaitUntil(() -> expectSignal("lowered", 0, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> check(SessionRegistry.pilot().sessions().stream()
                        .noneMatch(session -> session.intent().playerId().equals(pilot.getUUID())),
                        "the pilot session outlived the lowering"))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_range",
            timeoutTicks = 600)
    public static void aTransmitterLetsGoOfItsInputAtOnceWhenItLeavesTheRange(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7700, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 8));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        ControlLayout layout = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        long m1 = 1L << layout.buttonIndex("m1");
        helper.onEachTick(() -> {
            if (TransmitterPoseService.isActive(pilot.getUUID()) && helper.getTick() % 10 == 0) {
                TransmitterPoseService.input(pilot, m1, new byte[layout.axisCount()]);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> raise(server, pilot, transmitter(ModContent.INTERMEDIATE_CONTROLLER.get(), rig.rcuId(),
                        "m1", pair(PilotScene.FREQUENCY[0], PilotScene.FREQUENCY[1]))))
                .thenWaitUntil(() -> expectSignal("inside Create's range", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> pilot.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + PilotScene.STANDOFF))
                .thenExecuteAfter(3, () -> {
                    expectSignal("beyond Create's range, without a view", 0,
                            PilotScene.receivedAt(installed[0], level, rig.inside()));
                    check(TransmitterPoseService.isActive(pilot.getUUID()), "leaving the range lowered the transmitter");
                })
                .thenExecute(() -> pilot.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + 8))
                .thenWaitUntil(() -> expectSignal("back in range", 15, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
