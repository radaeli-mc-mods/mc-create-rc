package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/** The worn transmitter: putting it on from the hand, where it may be worn, and the in-use state on the server. */
@PrefixGameTestTemplate(false)
public final class TransmitterTests {
    private static final String TEMPLATE = "empty";

    private static ItemStack transmitter() {
        return new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
    }

    /** Uses the item in {@code hand} and puts the result back in the hand, as the game does. */
    private static InteractionResult use(ServerPlayer player, InteractionHand hand) {
        var result = player.getItemInHand(hand).use(player.level(), player, hand);
        player.setItemInHand(hand, result.getObject());
        return result.getResult();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_equip",
            timeoutTicks = 100)
    public static void usingItFromTheHandPutsItOnTheChest(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.hold(player, transmitter());
                    player.setShiftKeyDown(false);
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "a plain use did not put it on");
                    check(Transmitters.isTransmitter(player.getItemBySlot(EquipmentSlot.CHEST)), "not in the chest slot");
                    check(player.getMainHandItem().isEmpty(), "the hand still holds it");

                    RcuScene.hold(player, transmitter());
                    check(!use(player, InteractionHand.MAIN_HAND).consumesAction(), "swapped while the first is being put on");
                    check(Transmitters.isTransmitter(player.getMainHandItem()), "the second one left the hand");

                    player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    player.setItemInHand(InteractionHand.OFF_HAND, transmitter());
                    RcuScene.hold(player, ItemStack.EMPTY);
                    check(use(player, InteractionHand.OFF_HAND).consumesAction(), "the off hand did not put it on");
                    check(!Transmitters.worn(player).isEmpty(), "not worn from the off hand");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** From the chest slot and, with Curios, from its slot over a chestplate; never while the worn one is in use. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_swap",
            timeoutTicks = 400)
    public static void usingAnotherSwapsItWithTheWornOne(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        int equip = (int) TransmitterMotion.EQUIP.length(TransmitterTier.ADVANCED);

        helper.startSequence()
                .thenExecute(() -> {
                    player.setShiftKeyDown(false);
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModContent.BASIC_CONTROLLER.get()));
                    TransmitterPoseService.toggle(player);
                    RcuScene.hold(player, new ItemStack(ModContent.ADVANCED_CONTROLLER.get()));
                    check(!use(player, InteractionHand.MAIN_HAND).consumesAction(), "swapped while in use");
                })
                .thenIdle((int) TransmitterMotion.ACTIVATE.length(TransmitterTier.BASIC))
                .thenExecute(() -> TransmitterPoseService.toggle(player))
                .thenIdle((int) TransmitterMotion.DEACTIVATE.length(TransmitterTier.BASIC))
                .thenExecute(() -> {
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "not swapped");
                    check(Transmitters.wornTier(player) == TransmitterTier.ADVANCED, "the held one is not worn");
                    check(player.getMainHandItem().is(ModContent.BASIC_CONTROLLER.get()), "the worn one is not in the hand");
                })
                .thenIdle(equip)
                .thenExecute(() -> {
                    if (!Integrations.curios()) {
                        return;
                    }
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "not put on over a chestplate");
                })
                .thenIdle(equip)
                .thenExecute(() -> {
                    if (!Integrations.curios()) {
                        return;
                    }
                    RcuScene.hold(player, new ItemStack(ModContent.ADVANCED_CONTROLLER.get()));
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "not swapped in the Curios slot");
                    check(Transmitters.wornTier(player) == TransmitterTier.ADVANCED, "the held one is not in the slot");
                    check(player.getMainHandItem().is(ModContent.BASIC_CONTROLLER.get()), "the slot's one is not in the hand");
                    check(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "the chestplate moved");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_basic",
            timeoutTicks = 200)
    public static void theBasicTransmitterGoesOnAndUpWithItsOwnTiming(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        int length = (int) TransmitterMotion.ACTIVATE.length(TransmitterTier.BASIC);

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.hold(player, new ItemStack(ModContent.BASIC_CONTROLLER.get()));
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "the T1 was not put on");
                    check(Transmitters.wornTier(player) == TransmitterTier.BASIC, "the T1 is not the worn tier");
                })
                .thenIdle((int) TransmitterMotion.EQUIP.length(TransmitterTier.BASIC))
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "the key did not raise the T1");
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "the T1 was lowered while it still moved");
                })
                .thenIdle(length)
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(player);
                    check(!TransmitterPoseService.isActive(player.getUUID()), "the key did not lower the T1");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_advanced",
            timeoutTicks = 260)
    public static void theAdvancedTransmitterGoesOnAndUpWithItsOwnTiming(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        int length = (int) TransmitterMotion.ACTIVATE.length(TransmitterTier.ADVANCED);

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.hold(player, new ItemStack(ModContent.ADVANCED_CONTROLLER.get()));
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "the T3 was not put on");
                    check(Transmitters.wornTier(player) == TransmitterTier.ADVANCED, "the T3 is not the worn tier");
                })
                .thenIdle((int) TransmitterMotion.EQUIP.length(TransmitterTier.ADVANCED))
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "the key did not raise the T3");
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "the T3 was lowered while it still moved");
                })
                .thenIdle(length)
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(player);
                    check(!TransmitterPoseService.isActive(player.getUUID()), "the key did not lower the T3");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_armour",
            timeoutTicks = 100)
    public static void overAChestplateItGoesToCuriosOrSwaps(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);

        helper.startSequence()
                .thenExecute(() -> {
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    RcuScene.hold(player, transmitter());
                    player.setShiftKeyDown(false);
                    check(use(player, InteractionHand.MAIN_HAND).consumesAction(), "not put on over a chestplate");
                    check(!Transmitters.worn(player).isEmpty(), "not worn");
                    if (Integrations.curios()) {
                        check(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),
                                "with Curios the chestplate stays on");
                        check(player.getMainHandItem().isEmpty(), "with Curios the hand is empty");
                    } else {
                        check(player.getMainHandItem().is(Items.IRON_CHESTPLATE), "without Curios it swaps");
                    }
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "transmitter_use",
            timeoutTicks = 200)
    public static void theKeyRaisesItOnlyWhenWornAndNotWhileItMoves(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        int length = (int) TransmitterMotion.ACTIVATE.length(TransmitterTier.INTERMEDIATE);

        helper.startSequence()
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(player);
                    check(!TransmitterPoseService.isActive(player.getUUID()), "raised without a transmitter");
                    player.setItemSlot(EquipmentSlot.CHEST, transmitter());
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "the key did not raise it");
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "lowered while it still moved");
                    TransmitterPoseService.input(player, 0b1L, new byte[]{15, 0, 0, -15, 0, 0});
                })
                .thenIdle(length)
                .thenExecute(() -> {
                    check(TransmitterPoseService.isActive(player.getUUID()), "it came down by itself");
                    TransmitterPoseService.toggle(player);
                    check(!TransmitterPoseService.isActive(player.getUUID()), "the key did not lower it");
                })
                .thenIdle(length)
                .thenExecute(() -> {
                    TransmitterPoseService.toggle(player);
                    check(TransmitterPoseService.isActive(player.getUUID()), "not raised again");
                    player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                })
                .thenIdle(2)
                .thenExecute(() -> check(!TransmitterPoseService.isActive(player.getUUID()),
                        "still in use after it was taken off"))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
