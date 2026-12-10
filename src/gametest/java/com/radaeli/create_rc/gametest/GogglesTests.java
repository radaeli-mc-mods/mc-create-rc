package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.pilot.ActiveController;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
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
