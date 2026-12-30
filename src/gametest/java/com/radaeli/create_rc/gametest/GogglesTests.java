package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.pilot.ActiveController;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.transmitter.Transmitters;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/** FPV Goggles: pairing, the helmet slot, and the guarantee that goggles are never a controller. */
@PrefixGameTestTemplate(false)
public final class GogglesTests {
    private static final String TEMPLATE = "empty";

    private static ItemStack goggles(UUID bound) {
        ItemStack stack = new ItemStack(ModContent.FPV_GOGGLES.get());
        if (bound != null) {
            stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(bound));
        }
        return stack;
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_pairing",
            timeoutTicks = 200)
    public static void shiftClickBindsGogglesAndADeniedPlayerCannot(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3000, 100, 6000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        RcuScene.hold(owner, goggles(null));
        RcuScene.hold(stranger, goggles(null));
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    id[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuRegistry.applyAccess(level.getServer(), RcuScene.unit(level, pos), AccessMode.PRIVATE, Set.of());
                    RcuScene.stand(stranger, pos);
                    var denied = RcuScene.rightClick(stranger, pos, true);
                    check(denied.getUseBlock() == TriState.FALSE, "pairing did not claim the click for goggles");
                    check(RcuScene.heldBinding(stranger) == null, "a stranger bound goggles to a private RCU");

                    RcuScene.stand(owner, pos);
                    RcuScene.rightClick(owner, pos, true);
                    check(PairableItems.isPairable(owner.getMainHandItem()), "goggles are not pairable");
                    check(id[0].equals(RcuScene.heldBinding(owner)), "the owner could not bind goggles");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_slot",
            timeoutTicks = 100)
    public static void onlyTheHelmetSlotCountsAsWornGoggles(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        UUID id = UUID.randomUUID();

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.hold(player, goggles(id));
                    check(FpvGoggles.worn(player).isEmpty(), "goggles in hand counted as worn");
                    check(FpvGoggles.wornBinding(player) == null, "goggles in hand gave a binding");

                    player.setItemSlot(EquipmentSlot.HEAD, goggles(id));
                    check(FpvGoggles.isGoggles(FpvGoggles.worn(player)), "worn goggles were not found");
                    check(id.equals(FpvGoggles.wornBinding(player)), "the worn binding was not read");

                    player.setItemSlot(EquipmentSlot.HEAD, goggles(null));
                    check(FpvGoggles.wornBinding(player) == null, "unbound worn goggles gave a binding");

                    player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    check(FpvGoggles.worn(player).isEmpty(), "an empty head slot counted as worn");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** Vanilla leaves a copy in the hand in creative; the mod's worn items move, or change places with what is worn. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_creative_equip",
            timeoutTicks = 100)
    public static void equippingFromTheHandInCreativeNeverDuplicates(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerPlayer player = RcuScene.placer(helper.getLevel());
        helper.startSequence()
                .thenExecute(() -> {
                    player.setGameMode(GameType.CREATIVE);
                    for (Item item : List.of(ModContent.FPV_GOGGLES.get(), ModContent.BASIC_CONTROLLER.get(),
                            ModContent.INTERMEDIATE_CONTROLLER.get(), ModContent.ADVANCED_CONTROLLER.get())) {
                        EquipmentSlot slot = item == ModContent.FPV_GOGGLES.get() ? EquipmentSlot.HEAD : EquipmentSlot.CHEST;
                        player.setItemSlot(slot, ItemStack.EMPTY);
                        RcuScene.hold(player, new ItemStack(item));
                        use(player);
                        check(player.getItemBySlot(slot).is(item), item + " was not put on");
                        check(player.getMainHandItem().isEmpty(), item + " stayed in the hand too");

                        player.setItemSlot(slot, new ItemStack(slot == EquipmentSlot.HEAD ? Items.IRON_HELMET
                                : Items.IRON_CHESTPLATE));
                        RcuScene.hold(player, new ItemStack(item));
                        use(player);
                        if (slot == EquipmentSlot.CHEST && Integrations.curios()) {
                            // Its free body slot comes before taking off a chestplate.
                            check(Transmitters.worn(player).is(item), item + " did not go to the body slot");
                            check(player.getMainHandItem().isEmpty(), item + " stayed in the hand too");
                            Transmitters.worn(player).copyAndClear();
                            continue;
                        }
                        check(player.getItemBySlot(slot).is(item), item + " did not take the occupied slot");
                        check(player.getMainHandItem().is(slot == EquipmentSlot.HEAD ? Items.IRON_HELMET
                                : Items.IRON_CHESTPLATE), "what was worn did not come to the hand");
                    }
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** As the game mode does with an item used in the air. */
    private static void use(ServerPlayer player) {
        player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_not_controller",
            timeoutTicks = 100)
    public static void boundGogglesInHandNeverPilot(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RcuScene.placer(level);
        UUID id = UUID.randomUUID();

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.hold(player, goggles(id));
                    check(ActiveController.boundRcu(player) == null, "bound goggles were read as the controller");
                    check(!PairableItems.holdsBindingTo(player, id, bound -> bound), "goggles satisfied the pilot binding check");
                    check(PilotActivity.start(level.getServer(), player) == SessionService.Outcome.NOT_PAIRED,
                            "goggles started a pilot");
                    check(SessionRegistry.all().isEmpty(), "goggles left a session behind");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
