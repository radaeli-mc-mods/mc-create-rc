package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.labels.LabelService;
import com.radaeli.create_rc.labels.LinkLabelBehaviour;
import com.radaeli.create_rc.labels.SignalCatalog;
import com.radaeli.create_rc.labels.SignalSurvey;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.config.TransmitterLearn;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Signal labels: the Label Gun writes one on a Redstone Link, in the world and on a vehicle, it is saved and moved with
 * the link and read by goggles, and the signals a player can pick are those of the bound vehicle and of the links nearby.
 */
@PrefixGameTestTemplate(false)
public final class LabelTests {
    private static final String TEMPLATE = "empty";

    private LabelTests() {
    }

    private static void tune(ServerLevel level, BlockPos pos, Item first, Item second) {
        LinkBehaviour behaviour = BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE);
        check(behaviour != null, "no link behaviour at " + pos);
        behaviour.setFrequency(true, new ItemStack(first));
        behaviour.setFrequency(false, new ItemStack(second));
    }

    private static FrequencyPair pair(Item first, Item second) {
        return FrequencyPair.of(new ItemStack(first), new ItemStack(second));
    }

    private static String labelAt(ServerLevel level, BlockPos pos) {
        return LinkLabelBehaviour.labelOf(level.getBlockEntity(pos));
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "label_gun")
    public static void theLabelGunNamesALinkInTheWorldAndItsLabelIsSaved(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos link = helper.absolutePos(new BlockPos(1, 2, 1));
        PilotScene.linkOnFloor(level, link, true);
        ServerPlayer player = RcuScene.placer(level);
        RcuScene.stand(player, link);
        ItemStack gun = new ItemStack(ModContent.LABEL_GUN.get());

        helper.startSequence()
                .thenWaitUntil(() -> PilotScene.awaitLink(level, link))
                .thenExecute(() -> {
                    PilotScene.tune(level, link);
                    FrequencyPair tuned = TransmitterLearn.pairAt(level, link);
                    // What goggles draw is client code, checked in game; here only that they ask the link.
                    check(level.getBlockEntity(link) instanceof IHaveGoggleInformation, "goggles do not ask a Redstone Link");
                    check(LabelService.label(player, link, "Doors") == LabelService.Outcome.NO_GUN, "labelled without the gun");
                    RcuScene.hold(player, gun);
                    var click = RcuScene.rightClick(player, link, false);
                    check(click.isCanceled() && click.getCancellationResult() == InteractionResult.SUCCESS,
                            "a click on a link with the gun must be canceled with SUCCESS");
                    check(tuned.equals(TransmitterLearn.pairAt(level, link)), "the click tuned the link to the gun");
                    check(LabelService.label(player, link, "  Hangar\n doors ") == LabelService.Outcome.LABELLED, "not labelled");
                    check(labelAt(level, link).equals("Hangar doors"), "the label is " + labelAt(level, link));

                    BlockEntity entity = level.getBlockEntity(link);
                    CompoundTag saved = entity.saveWithFullMetadata(level.registryAccess());
                    BlockEntity loaded = BlockEntity.loadStatic(link, entity.getBlockState(), saved, level.registryAccess());
                    check(LinkLabelBehaviour.labelOf(loaded).equals("Hangar doors"), "the label did not survive saving");
                    check(entity.getUpdateTag(level.registryAccess()).toString().contains("Hangar doors"),
                            "the label is not sent to players");

                    check(LabelService.label(player, link.above(3), "x") == LabelService.Outcome.NO_LINK, "labelled the air");
                    player.setPos(link.getX() + 0.5, link.getY(), link.getZ() + 40.5);
                    check(LabelService.label(player, link, "x") == LabelService.Outcome.OUT_OF_REACH, "labelled from afar");
                    RcuScene.stand(player, link);
                    check(LabelService.label(player, link, " ") == LabelService.Outcome.CLEARED, "the label did not come off");
                    check(labelAt(level, link).isEmpty(), "a label is still there");
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "label_vehicle", timeoutTicks = 300)
    public static void aLabelRidesWithTheVehicleAndItsSignalsAreOffered(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos origin = new BlockPos(3400, 100, 3000);
        BlockPos aboard = origin.offset(1, 1, 0);
        BlockPos plain = origin.offset(-1, 1, 0);
        BlockPos near = origin.offset(0, 0, 9);
        BlockPos blank = origin.offset(3, 0, 9);
        RcuScene.force(level, origin, 1);
        ServerPlayer player = RcuScene.placer(level);
        player.setPos(origin.getX() + 0.5, origin.getY() + 1, origin.getZ() + 4.5);
        RcuScene.hold(player, new ItemStack(ModContent.LABEL_GUN.get()));
        String[] floor = new String[1];
        UUID[] rcu = new UUID[1];
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, origin.above(), player);
                    PilotScene.linkOnFloor(level, aboard, true);
                    PilotScene.linkOnFloor(level, plain, true);
                    PilotScene.linkOnFloor(level, near, false);
                    PilotScene.linkOnFloor(level, blank, true);
                })
                .thenWaitUntil(() -> {
                    rcu[0] = RcuScene.unitId(level, origin.above());
                    check(rcu[0] != null, "identity not assigned yet");
                    for (BlockPos pos : List.of(aboard, plain, near, blank)) {
                        PilotScene.awaitLink(level, pos);
                    }
                })
                .thenExecute(() -> {
                    tune(level, aboard, Items.REDSTONE, Items.STICK);
                    tune(level, plain, Items.IRON_INGOT, Items.STICK);
                    tune(level, near, Items.GOLD_INGOT, Items.STICK);
                    check(LabelService.label(player, aboard, "Wheels") == LabelService.Outcome.LABELLED, "aboard, before");
                    floor[0] = level.getBlockState(plain.below()).getBlock().getDescriptionId();
                    vehicle[0] = RcuScene.assembleWith(level, origin, List.of(aboard, plain));
                })
                .thenWaitUntil(() -> PilotScene.awaitLink(level, vehicle[0].inPlot(aboard)))
                // The links join Create's networks again on their own first tick on the vehicle.
                .thenWaitUntil(() -> check(SignalSurvey.around(player, rcu[0]).stream().filter(SignalCatalog.Entry::aboard).count() == 2,
                        "waiting for the vehicle's links"))
                .thenExecute(() -> {
                    BlockPos moved = vehicle[0].inPlot(aboard);
                    check(labelAt(level, moved).equals("Wheels"), "the label did not move with the vehicle");
                    check(LabelService.label(player, moved, "Landing gear") == LabelService.Outcome.LABELLED,
                            "a link on a vehicle cannot be labelled");
                    check(LabelService.label(player, near, "Beacon") == LabelService.Outcome.LABELLED, "in the world");

                    var signals = SignalSurvey.around(player, rcu[0]);
                    check(signals.equals(List.of(
                            new SignalCatalog.Entry<>(pair(Items.GOLD_INGOT, Items.STICK), "Beacon", List.of(), 1, false),
                            new SignalCatalog.Entry<>(pair(Items.REDSTONE, Items.STICK), "Landing gear", List.of(), 1, true),
                            new SignalCatalog.Entry<>(pair(Items.IRON_INGOT, Items.STICK), "", List.of(floor[0]), 1, true))), "offered: " + signals);

                    // With no vehicle bound, the vehicle is only one more thing nearby; from far away, only the bound one is left.
                    check(SignalSurvey.around(player, null).stream().noneMatch(SignalCatalog.Entry::aboard), "aboard of nothing");
                    check(SignalSurvey.around(player, null).size() == 3, "links nearby need no RCU");
                    player.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 600.5);
                    check(SignalSurvey.around(player, rcu[0]).stream().map(SignalCatalog.Entry::label).toList()
                            .equals(List.of("Landing gear", "")), "from afar: " + SignalSurvey.around(player, rcu[0]));
                    RcuRegistry.applyAccess(level.getServer(), RcuScene.unit(level, vehicle[0].plotUnit()), AccessMode.PRIVATE,
                            Set.of());
                    check(SignalSurvey.around(RcuScene.placer(level), rcu[0]).stream().noneMatch(SignalCatalog.Entry::aboard),
                            "another player sees the signals of a private RCU");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
