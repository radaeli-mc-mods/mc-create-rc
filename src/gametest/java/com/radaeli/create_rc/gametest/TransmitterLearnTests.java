package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.config.TransmitterConfigService;
import com.radaeli.create_rc.transmitter.config.TransmitterLearn;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.GlfwKeys;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.menu.StackLocator;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Binding a transmitter by learning a Redstone Link, and the bindings staying put (A2 of the post-phase-12 plan,
 * items 5 to 7): the click on a link with a transmitter in hand is taken on both sides and does not retune the link,
 * the pair the player picks is written to the stack in that hand, and that pair survives opening and closing the
 * configuration, which edits the stack where it is (hand or worn) and never a copy. Each test has its own batch.
 */
@PrefixGameTestTemplate(false)
public final class TransmitterLearnTests {
    private static final String TEMPLATE = "empty";

    private TransmitterLearnTests() {
    }

    private static FrequencyPair pair(Item first, Item second) {
        return FrequencyPair.of(new ItemStack(first), new ItemStack(second));
    }

    private static FrequencyPair pairOf(ItemStack transmitter, String ref) {
        ControlLayout layout = ControlLayout.of(TransmitterBindings.tierOf(transmitter));
        return TransmitterBindings.of(transmitter).pair(layout, layout.slot(ref).orElseThrow());
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_learn_hand")
    public static void aLearnedPairIsWrittenToTheHandAndSurvivesTheConfiguration(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos link = helper.absolutePos(new BlockPos(1, 2, 1));
        PilotScene.linkOnFloor(level, link, true);
        ServerPlayer player = RcuScene.placer(level);
        RcuScene.stand(player, link);
        ItemStack held = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
        RcuScene.hold(player, held);
        FrequencyPair tuned = pair(PilotScene.FREQUENCY[0], PilotScene.FREQUENCY[1]);

        helper.startSequence()
                .thenWaitUntil(() -> PilotScene.awaitLink(level, link))
                .thenExecute(() -> PilotScene.tune(level, link))
                .thenExecute(() -> {
                    var click = RcuScene.rightClick(player, link, false);
                    check(click.isCanceled() && click.getCancellationResult() == InteractionResult.SUCCESS,
                            "a click on a link with a transmitter in hand must be canceled with SUCCESS");
                    check(tuned.equals(TransmitterLearn.pairAt(level, link)),
                            "the click retuned the link to the held transmitter");
                    check(TransmitterBindings.of(player.getMainHandItem()).equals(TransmitterBindings.of(
                            new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get()))), "the click alone bound something");
                })
                .thenExecute(() -> {
                    TransmitterLearn.Outcome outcome = TransmitterLearn.learn(player, link, InteractionHand.MAIN_HAND,
                            "face_down");
                    check(outcome == TransmitterLearn.Outcome.LEARNED, "learn: " + outcome);
                    check(held == player.getMainHandItem(), "the learn replaced the stack instead of writing to it");
                    check(tuned.equals(pairOf(player.getMainHandItem(), "face_down")),
                            "the learned pair is not on face down");
                })
                .thenExecute(() -> {
                    // Open, edit another control, close: the learned pair must still be there afterwards.
                    check(TransmitterConfigService.open(player, StackLocator.MAIN_HAND), "the configuration did not open");
                    int session = TransmitterConfigService.sessionOf(player.getUUID()).id();
                    TransmitterConfigService.setFrequency(player,
                            new ConfigPayloads.SetFrequency(session, "m1", 0, new ItemStack(Items.GOLD_INGOT, 5)));
                    TransmitterConfigService.setFrequency(player,
                            new ConfigPayloads.SetFrequency(session, "m1", 1, new ItemStack(Items.COPPER_INGOT)));
                    TransmitterConfigService.close(player, session);
                    check(TransmitterConfigService.sessionOf(player.getUUID()) == null, "the session outlived the close");
                })
                .thenExecuteAfter(2, () -> {
                    ItemStack after = player.getMainHandItem();
                    check(tuned.equals(pairOf(after, "face_down")), "the learned pair did not survive the configuration");
                    check(pair(Items.GOLD_INGOT, Items.COPPER_INGOT).equals(pairOf(after, "m1")),
                            "the edit in the configuration did not stick");
                    check(player.getInventory().countItem(Items.GOLD_INGOT) == 0,
                            "a frequency item is a reference and must not enter the inventory");
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_learn_worn")
    public static void theWornConfigurationEditsTheWornStack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        ItemStack worn = new ItemStack(ModContent.BASIC_CONTROLLER.get());
        player.setItemSlot(EquipmentSlot.CHEST, worn);
        ControlLayout layout = ControlLayout.of(TransmitterTier.BASIC);

        check(TransmitterConfigService.open(player, StackLocator.WORN), "the worn configuration did not open");
        int session = TransmitterConfigService.sessionOf(player.getUUID()).id();
        TransmitterConfigService.setFrequency(player,
                new ConfigPayloads.SetFrequency(session, "space", 0, new ItemStack(Items.DIAMOND)));
        TransmitterConfigService.setKey(player, new ConfigPayloads.SetKey(session, "space", KeyRef.key(GlfwKeys.W)));
        TransmitterConfigService.close(player, session);
        // An edit for a closed session is ignored.
        TransmitterConfigService.setFrequency(player,
                new ConfigPayloads.SetFrequency(session, "w", 0, new ItemStack(Items.EMERALD)));

        ItemStack after = player.getItemBySlot(EquipmentSlot.CHEST);
        check(after == worn, "the worn stack was replaced");
        check(pairOf(after, "space").equals(FrequencyPair.of(new ItemStack(Items.DIAMOND), ItemStack.EMPTY)),
                "the frequency set on the worn transmitter did not stick: " + pairOf(after, "space"));
        check(TransmitterBindings.of(after).key(layout, layout.slot("space").orElseThrow()).equals(KeyRef.key(GlfwKeys.W)),
                "the key set on the worn transmitter did not stick");
        check(pairOf(after, "w").isEmpty(), "an edit after the close was applied");
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_learn_refusals")
    public static void aLearnIsRefusedWithoutTransmitterSlotReachOrLink(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos link = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos bare = helper.absolutePos(new BlockPos(3, 2, 1));
        PilotScene.linkOnFloor(level, link, false);
        ServerPlayer player = RcuScene.placer(level);
        RcuScene.stand(player, link);
        ItemStack held = new ItemStack(ModContent.BASIC_CONTROLLER.get());

        helper.startSequence()
                .thenWaitUntil(() -> PilotScene.awaitLink(level, link))
                .thenExecute(() -> {
                    RcuScene.hold(player, ItemStack.EMPTY);
                    check(TransmitterLearn.learn(player, link, InteractionHand.MAIN_HAND, "w")
                            == TransmitterLearn.Outcome.NO_TRANSMITTER, "learned with an empty hand");
                    RcuScene.hold(player, held);
                    check(TransmitterLearn.learn(player, link, InteractionHand.MAIN_HAND, "w")
                            == TransmitterLearn.Outcome.NO_FREQUENCY, "learned a link with no frequency");
                    check(TransmitterLearn.learn(player, link, InteractionHand.MAIN_HAND, "face_down")
                            == TransmitterLearn.Outcome.UNKNOWN_SLOT, "learned onto a control the T1 does not have");
                    check(TransmitterLearn.learn(player, bare, InteractionHand.MAIN_HAND, "w")
                            == TransmitterLearn.Outcome.NO_LINK, "learned where there is no link");
                })
                .thenExecute(() -> PilotScene.tune(level, link))
                .thenExecute(() -> {
                    player.setPos(link.getX() + 0.5, link.getY(), link.getZ() + 40.5);
                    check(TransmitterLearn.learn(player, link, InteractionHand.MAIN_HAND, "w")
                            == TransmitterLearn.Outcome.OUT_OF_REACH, "learned from out of reach");
                    check(TransmitterBindings.of(held).equals(TransmitterBindings.of(
                            new ItemStack(ModContent.BASIC_CONTROLLER.get()))), "a refused learn changed the bindings");
                    RcuScene.stand(player, link);
                    check(TransmitterLearn.learn(player, link, InteractionHand.MAIN_HAND, "w")
                            == TransmitterLearn.Outcome.LEARNED, "the learn back in reach failed");
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_learn_pairing")
    public static void pairingATransmitterTakesTheClickAndOpensNothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos unit = new BlockPos(3300, 100, 3000);
        RcuScene.force(level, unit, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, unit, owner);
        Item[] tiers = {ModContent.BASIC_CONTROLLER.get(), ModContent.INTERMEDIATE_CONTROLLER.get(),
                ModContent.ADVANCED_CONTROLLER.get()};

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, unit) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    RcuScene.stand(owner, unit);
                    for (Item tier : tiers) {
                        RcuScene.hold(owner, new ItemStack(tier));
                        var shifted = RcuScene.rightClick(owner, unit, true);
                        check(shifted.isCanceled() && shifted.getCancellationResult() == InteractionResult.SUCCESS,
                                "pairing did not cancel the click for " + tier);
                        check(RcuScene.unitId(level, unit).equals(RcuScene.heldBinding(owner)), tier + " was not bound");
                        check(TransmitterConfigService.sessionOf(owner.getUUID()) == null,
                                "pairing " + tier + " opened its configuration");
                    }
                    owner.setShiftKeyDown(false);
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
