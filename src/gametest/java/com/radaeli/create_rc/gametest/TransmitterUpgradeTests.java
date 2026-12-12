package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.ButtonBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.config.ImportSources;
import com.radaeli.create_rc.transmitter.config.TransmitterImport;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.GlfwKeys;
import com.radaeli.create_rc.transmitter.control.ImportMapper;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.upgrade.TransmitterUpgradeRecipe;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * The upper tiers of the transmitter (phase 12): the upgrade recipes keep what the player set up, a controller bigger
 * than the tier is imported whole or reported, and a keypad key reaches its receiver. Only the mod's own classes and
 * Create are used, except for the Tweaked import, which runs only when Tweaked is loaded.
 */
@PrefixGameTestTemplate(false)
public final class TransmitterUpgradeTests {
    private static final String TEMPLATE = "empty";
    private static final int F5 = 294;
    private static final int F6 = 295;

    private TransmitterUpgradeTests() {
    }

    private static FrequencyPair pair(Item first, Item second) {
        return FrequencyPair.of(new ItemStack(first), new ItemStack(second));
    }

    private static FrequencyPair pairOf(ItemStack transmitter, String ref) {
        ControlLayout layout = ControlLayout.of(TransmitterBindings.tierOf(transmitter));
        return TransmitterBindings.of(transmitter).pair(layout, layout.slot(ref).orElseThrow());
    }

    private static KeyRef keyOf(ItemStack transmitter, String ref) {
        ControlLayout layout = ControlLayout.of(TransmitterBindings.tierOf(transmitter));
        return TransmitterBindings.of(transmitter).key(layout, layout.slot(ref).orElseThrow());
    }

    /** Puts the recipe's lower-tier transmitter ingredient in a grid of the recipe's shape and crafts it. */
    @SuppressWarnings("unchecked")
    private static ItemStack craft(ServerLevel level, String recipeId, ItemStack transmitter) {
        RecipeHolder<?> holder = level.getRecipeManager()
                .byKey(ResourceLocation.fromNamespaceAndPath("create_rc", recipeId))
                .orElseThrow(() -> new IllegalStateException("recipe " + recipeId + " is not loaded"));
        check(holder.value() instanceof TransmitterUpgradeRecipe, recipeId + " is not a transmitter upgrade recipe");
        TransmitterUpgradeRecipe recipe = (TransmitterUpgradeRecipe) holder.value();
        List<ItemStack> grid = new ArrayList<>();
        boolean placed = false;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) {
                grid.add(ItemStack.EMPTY);
            } else if (!placed && ingredient.test(transmitter)) {
                grid.add(transmitter.copy());
                placed = true;
            } else {
                grid.add(ingredient.getItems()[0].copy());
            }
        }
        check(placed, recipeId + " has no place for the transmitter");
        CraftingInput input = CraftingInput.of(recipe.getWidth(), recipe.getHeight(), grid);
        check(((Recipe<CraftingInput>) recipe).matches(input, level), recipeId + " does not match its own grid");
        return ((Recipe<CraftingInput>) recipe).assemble(input, level.registryAccess());
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_upgrade_recipe")
    public static void theUpgradeRecipesKeepTheBindingsAndThePairing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        java.util.UUID rcu = java.util.UUID.randomUUID();
        ControlLayout t1 = ControlLayout.of(TransmitterTier.BASIC);
        ControlLayout t2 = ControlLayout.of(TransmitterTier.INTERMEDIATE);

        ItemStack basic = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        basic.set(ModContent.RCU_BINDING.get(), new RcuBinding(rcu));
        basic.set(DataComponents.CUSTOM_NAME, Component.literal("Scout"));
        TransmitterBindings bindings = TransmitterBindings.of(basic)
                .withPair(t1, t1.slot("w").orElseThrow(), pair(Items.STICK, Items.IRON_INGOT))
                .withPair(t1, t1.slot("q").orElseThrow(), pair(Items.GOLD_INGOT, Items.COPPER_INGOT))
                .withKey(t1, t1.slot("q").orElseThrow(), KeyRef.key(GlfwKeys.F))
                .withPair(t1, t1.slot("left_x+").orElseThrow(), pair(Items.DIAMOND, Items.EMERALD));
        bindings = bindings.withButton(t1, "e", bindings.button(t1, "e").withToggle(true));
        TransmitterBindings.store(basic, bindings);
        ItemStack before = basic.copy();

        ItemStack second = craft(level, "intermediate_controller", basic);
        check(second.getItem() == ModContent.INTERMEDIATE_CONTROLLER.get(), "the T2 recipe gave " + second);
        check(ItemStack.isSameItemSameComponents(basic, before), "crafting changed the ingredient stack");
        RcuBinding pairing = second.get(ModContent.RCU_BINDING.get());
        check(pairing != null && pairing.equals(new RcuBinding(rcu)), "the RCU pairing was lost");
        check(second.get(DataComponents.CUSTOM_NAME) != null
                && "Scout".equals(second.get(DataComponents.CUSTOM_NAME).getString()), "the name was lost");
        check(pairOf(second, "face_up").equals(pair(Items.STICK, Items.IRON_INGOT)), "W did not become face up");
        check(pairOf(second, "m1").equals(pair(Items.GOLD_INGOT, Items.COPPER_INGOT)), "Q did not become M1");
        check(keyOf(second, "m1").equals(KeyRef.key(GlfwKeys.F)), "the key chosen for Q was not kept on M1");
        check(keyOf(second, "face_up").equals(t2.button("face_up").defaultKey()),
                "an untouched key did not take the new slot's default");
        check(TransmitterBindings.of(second).button(t2, "m2").toggle(), "the toggle of E was lost");
        check(pairOf(second, "left_x+").equals(pair(Items.DIAMOND, Items.EMERALD)), "the stick lost its pair");
        // A key drives one slot: counting the slots that have a key must equal the distinct keys.
        long keyed = t2.slots().stream().filter(slot -> !keyOf(second, slot.ref()).isNone()).count();
        check(TransmitterBindings.of(second).usedKeys(t2).size() == keyed, "a key is used by two slots");

        ItemStack third = craft(level, "advanced_controller", second);
        check(third.getItem() == ModContent.ADVANCED_CONTROLLER.get(), "the T3 recipe gave " + third);
        check(third.get(ModContent.RCU_BINDING.get()) != null && third.get(ModContent.RCU_BINDING.get())
                .equals(new RcuBinding(rcu)), "the pairing was lost on the T3");
        ControlLayout t3 = ControlLayout.of(TransmitterTier.ADVANCED);
        for (ControlLayout.Slot slot : t2.slots()) {
            check(pairOf(third, slot.ref()).equals(pairOf(second, slot.ref())), slot.ref() + " changed pair on the T3");
            check(keyOf(third, slot.ref()).equals(keyOf(second, slot.ref())), slot.ref() + " changed key on the T3");
        }
        check(TransmitterBindings.of(third).freeButtons(t3).containsAll(
                List.of(ControlLayout.keypadId(1), ControlLayout.keypadId(40))), "the keypad did not start empty");

        // A transmitter that was never touched upgrades to one that is still blank.
        ItemStack blank = craft(level, "intermediate_controller", new ItemStack(ModContent.BASIC_CONTROLLER.get()));
        check(blank.get(ModContent.TRANSMITTER_BINDINGS.get()) == null && blank.get(ModContent.RCU_BINDING.get()) == null,
                "a blank transmitter came out with data");
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_upgrade_sync")
    public static void theUpgradeRecipeSurvivesTheNetworkRoundTrip(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String id : new String[]{"intermediate_controller", "advanced_controller"}) {
            RecipeHolder<?> holder = level.getRecipeManager()
                    .byKey(ResourceLocation.fromNamespaceAndPath("create_rc", id)).orElseThrow();
            TransmitterUpgradeRecipe recipe = (TransmitterUpgradeRecipe) holder.value();
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            TransmitterUpgradeRecipe.Serializer serializer = new TransmitterUpgradeRecipe.Serializer();
            serializer.streamCodec().encode(buffer, recipe);
            TransmitterUpgradeRecipe decoded = serializer.streamCodec().decode(buffer);
            check(decoded.getResultItem(level.registryAccess()).getItem() == recipe.getResultItem(level.registryAccess())
                    .getItem(), id + " changed its result on the wire");
            check(decoded.getIngredients().size() == recipe.getIngredients().size(), id + " changed its shape on the wire");
        }
        helper.succeed();
    }

    private static ImportSources.Origin typewriter(int count) {
        List<ImportSources.Source> sources = new ArrayList<>();
        Item[] items = {Items.STICK, Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.DIAMOND};
        for (int i = 0; i < count; i++) {
            // Entry 0 is Backspace, which is the key of the T2/T3 Select button.
            sources.add(new ImportSources.Source(i, pair(items[i % items.length], items[(i * 3 + 1) % items.length]),
                    i == 0 ? GlfwKeys.BACKSPACE : 300 + i));
        }
        return new ImportSources.Origin(ImportSources.Kind.TYPEWRITER, sources);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_import_big_typewriter")
    public static void aTypewriterWithSixtyTwoKeysFitsTheT3AndOneWithMoreReportsTheRest(GameTestHelper helper) {
        ImportSources.Origin full = typewriter(62);
        ItemStack t3 = new ItemStack(ModContent.ADVANCED_CONTROLLER.get());
        TransmitterImport.Outcome outcome = TransmitterImport.apply(t3, full);
        check(outcome.imported() == 62 && outcome.leftOut().isEmpty(),
                "62 keys: imported " + outcome.imported() + ", left out " + outcome.leftOut().size());
        ControlLayout layout = ControlLayout.of(TransmitterTier.ADVANCED);
        check(pairOf(t3, "select").equals(full.sources().get(0).pair()), "the Backspace entry did not take Select");
        check(keyOf(t3, "select").equals(KeyRef.key(GlfwKeys.BACKSPACE)), "Select lost its key");
        check(TransmitterBindings.of(t3).freeButtons(layout).isEmpty(), "62 entries left a button free");
        check(!pairOf(t3, ControlLayout.keypadId(40)).isEmpty() && keyOf(t3, ControlLayout.keypadId(40)).code() >= 300,
                "the last keypad key got nothing");
        check(TransmitterBindings.of(t3).usedKeys(layout).size() >= 62, "the keys of the entries were not all kept");

        ItemStack again = new ItemStack(ModContent.ADVANCED_CONTROLLER.get());
        TransmitterImport.Outcome over = TransmitterImport.apply(again, typewriter(65));
        check(over.imported() == 62 && over.leftOut().size() == 3,
                "65 keys: imported " + over.imported() + ", left out " + over.leftOut().size());

        ItemStack t1 = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        TransmitterImport.Outcome small = TransmitterImport.apply(t1, full);
        check(small.imported() == 8 && small.leftOut().size() == 54,
                "T1: imported " + small.imported() + ", left out " + small.leftOut().size());
        helper.succeed();
    }

    /** A transmitter takes what a transmitter of a lower tier set, in the places an upgrade would put it, and no other. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_import_lower_tier")
    public static void aTransmitterImportsWhatALowerTierSetAndRefusesTheRest(GameTestHelper helper) {
        ControlLayout t1 = ControlLayout.of(TransmitterTier.BASIC);
        ControlLayout t2 = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        ItemStack basic = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        TransmitterBindings bindings = TransmitterBindings.of(basic)
                .withPair(t1, t1.slot("w").orElseThrow(), pair(Items.STICK, Items.IRON_INGOT))
                .withPair(t1, t1.slot("q").orElseThrow(), pair(Items.GOLD_INGOT, Items.COPPER_INGOT))
                .withKey(t1, t1.slot("q").orElseThrow(), KeyRef.key(GlfwKeys.F))
                .withPair(t1, t1.slot("left_x+").orElseThrow(), pair(Items.DIAMOND, Items.EMERALD));
        bindings = bindings.withButton(t1, "e", bindings.button(t1, "e").withToggle(true));
        TransmitterBindings.store(basic, bindings);
        ItemStack basicBefore = basic.copy();

        // The T2 already has its own setup: a pair on the pad, and a key of its own on the face-up button.
        ItemStack intermediate = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
        TransmitterBindings own = TransmitterBindings.of(intermediate)
                .withPair(t2, t2.slot("dpad_up").orElseThrow(), pair(Items.REDSTONE, Items.LAPIS_LAZULI))
                .withKey(t2, t2.slot("face_up").orElseThrow(), KeyRef.key(GlfwKeys.G));
        TransmitterBindings.store(intermediate, own);

        TransmitterImport.Outcome outcome = TransmitterImport.apply(intermediate, basic);
        check(outcome != null && outcome.kind() == ImportSources.Kind.TRANSMITTER, "the import was not done: " + outcome);
        check(outcome.imported() == 4, "expected 4 commands (W, Q, E and the stick), got " + outcome.imported());
        check(outcome.leftOut().isEmpty(), "something was left out");
        check(ItemStack.isSameItemSameComponents(basic, basicBefore), "the import changed the original");
        check(pairOf(intermediate, "face_up").equals(pair(Items.STICK, Items.IRON_INGOT)), "W did not land on face up");
        check(keyOf(intermediate, "face_up").equals(KeyRef.key(GlfwKeys.G)),
                "a key the original did not choose replaced the one the target's slot had");
        check(pairOf(intermediate, "m1").equals(pair(Items.GOLD_INGOT, Items.COPPER_INGOT)), "Q did not land on M1");
        check(keyOf(intermediate, "m1").equals(KeyRef.key(GlfwKeys.F)), "the key chosen for Q was lost");
        check(TransmitterBindings.of(intermediate).button(t2, "m2").toggle(), "the toggle of E was lost");
        check(pairOf(intermediate, "left_x+").equals(pair(Items.DIAMOND, Items.EMERALD)), "the stick pair was lost");
        check(pairOf(intermediate, "dpad_up").equals(pair(Items.REDSTONE, Items.LAPIS_LAZULI)),
                "a slot the original did not set was changed");
        long keyed = t2.slots().stream().filter(slot -> !keyOf(intermediate, slot.ref()).isNone()).count();
        check(TransmitterBindings.of(intermediate).usedKeys(t2).size() == keyed, "a key is used by two slots");

        // The T3 takes the same T1 straight, and a T2 as well.
        ItemStack advanced = new ItemStack(ModContent.ADVANCED_CONTROLLER.get());
        check(TransmitterImport.apply(advanced, basic).imported() == 4, "the T3 did not take the T1");
        check(pairOf(advanced, "face_up").equals(pair(Items.STICK, Items.IRON_INGOT)), "the T1's W is not on the T3's face up");
        check(TransmitterImport.apply(advanced, intermediate).imported() >= 5, "the T3 did not take the T2");
        check(pairOf(advanced, "dpad_up").equals(pair(Items.REDSTONE, Items.LAPIS_LAZULI)), "the T2's pad is not on the T3");

        // Never a transmitter of the same or a higher tier, nor an untouched one's way into the player's inventory.
        check(TransmitterImport.apply(basic, intermediate) == null, "a T1 imported a T2");
        check(TransmitterImport.apply(intermediate, advanced) == null, "a T2 imported a T3");
        check(TransmitterImport.apply(intermediate, new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get())) == null,
                "a T2 imported a T2");
        check(ImportSources.isImportable(basic, TransmitterTier.INTERMEDIATE), "a T2 could not offer to import a T1");
        check(ImportSources.isImportable(intermediate, TransmitterTier.ADVANCED), "a T3 could not offer to import a T2");
        check(!ImportSources.isImportable(basic, TransmitterTier.BASIC), "a T1 offered to import a T1");
        check(!ImportSources.isImportable(advanced, TransmitterTier.INTERMEDIATE), "a T2 offered to import a T3");
        // An untouched transmitter imports nothing and leaves the target as it was.
        ItemStack blank = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
        ItemStack blankBefore = blank.copy();
        check(TransmitterImport.apply(blank, new ItemStack(ModContent.BASIC_CONTROLLER.get())).imported() == 0,
                "an untouched T1 imported something");
        check(ItemStack.isSameItemSameComponents(blank, blankBefore), "importing nothing changed the target");
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_import_big_tweaked")
    public static void aWholeTweakedControllerFitsTheT2AndTheT1ListsWhatDidNot(GameTestHelper helper) {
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
        // All twenty-five commands: fifteen buttons and ten axis directions, each with its own second item.
        Item[] pool = {Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.DIAMOND, Items.EMERALD, Items.COAL,
                Items.REDSTONE, Items.LAPIS_LAZULI, Items.QUARTZ, Items.AMETHYST_SHARD, Items.FLINT, Items.CLAY_BALL,
                Items.BRICK, Items.NETHERITE_SCRAP, Items.SLIME_BALL, Items.GLOWSTONE_DUST, Items.GUNPOWDER,
                Items.BONE, Items.STRING, Items.FEATHER, Items.LEATHER, Items.PAPER, Items.SUGAR, Items.EGG,
                Items.SNOWBALL};
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            slots.add(ItemStack.EMPTY);
        }
        for (int i = 0; i < ImportMapper.TWEAKED_SOURCES; i++) {
            slots.set(i * 2, new ItemStack(Items.STICK));
            slots.set(i * 2 + 1, new ItemStack(pool[i]));
        }
        ItemStack original = new ItemStack(item);
        original.set(component, ItemContainerContents.fromItems(slots));
        ItemStack before = original.copy();

        ImportSources.Origin origin = ImportSources.read(original, level.registryAccess());
        ItemStack t2 = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
        TransmitterImport.Outcome whole = TransmitterImport.apply(t2, origin);
        check(whole.imported() == ImportMapper.TWEAKED_SOURCES && whole.leftOut().isEmpty(),
                "T2: imported " + whole.imported() + ", left out " + whole.leftOut().size());
        ControlLayout layout = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        // M2 is the one slot the Tweaked has no counterpart for (M1 takes its Guide button); all the others are filled.
        for (ControlLayout.Slot slot : layout.slots()) {
            check(pairOf(t2, slot.ref()).isEmpty() == slot.ref().equals("m2"),
                    "the T2 slot " + slot.ref() + (slot.ref().equals("m2") ? " should be empty" : " stayed empty"));
        }
        check(ItemStack.isSameItemSameComponents(original, before), "the original controller was changed");

        ItemStack t1 = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        TransmitterImport.Outcome small = TransmitterImport.apply(t1, origin);
        check(small.imported() == 12 && small.leftOut().size() == ImportMapper.TWEAKED_SOURCES - 12,
                "T1: imported " + small.imported() + ", left out " + small.leftOut().size());
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_keypad_routing",
            timeoutTicks = 600)
    public static void aKeypadKeyRoutesToItsReceiverThroughTheButtonChannel(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos origin = new BlockPos(7800, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 8));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        ControlLayout layout = ControlLayout.of(TransmitterTier.ADVANCED);
        FrequencyPair listened = pair(PilotScene.FREQUENCY[0], PilotScene.FREQUENCY[1]);
        FrequencyPair other = pair(PilotScene.FREQUENCY[0], Items.GOLD_INGOT);
        String first = ControlLayout.keypadId(1);
        String last = ControlLayout.keypadId(ControlLayout.KEYPAD_KEYS);
        long[] mask = {0L};
        helper.onEachTick(() -> {
            if (TransmitterPoseService.isActive(pilot.getUUID()) && helper.getTick() % 10 == 0) {
                TransmitterPoseService.input(pilot, mask[0], new byte[layout.axisCount()]);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    ItemStack stack = new ItemStack(ModContent.ADVANCED_CONTROLLER.get());
                    stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(rig.rcuId()));
                    TransmitterBindings bindings = TransmitterBindings.of(stack);
                    ButtonBinding key40 = bindings.button(layout, last).withFrequencies(listened)
                            .withKey(KeyRef.key(F5));
                    ButtonBinding key1 = bindings.button(layout, first).withFrequencies(other)
                            .withKey(KeyRef.key(F6));
                    TransmitterBindings.store(stack, bindings.withButton(layout, last, key40)
                            .withButton(layout, first, key1));
                    pilot.setItemSlot(EquipmentSlot.CHEST, stack);
                    TransmitterPoseService.toggle(pilot);
                    check(TransmitterPoseService.isActive(pilot.getUUID()), "the T3 did not come up");
                    mask[0] = 1L << layout.buttonIndex(last);
                })
                .thenWaitUntil(() -> expectSignal("keypad key 40 down", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> mask[0] = 1L << layout.buttonIndex(first))
                .thenWaitUntil(() -> expectSignal("key 40 up, key 1 is on another pair", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> mask[0] = 0L)
                .thenExecuteAfter(3, () -> expectSignal("everything up", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
