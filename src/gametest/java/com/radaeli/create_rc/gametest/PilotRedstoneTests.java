package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.pilot.PilotOutput;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.session.SessionKind;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.UseIntent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * The RCU's redstone output (PRD 4.6): full power while a pilot is active and the owner turned the output on,
 * nothing otherwise. The block's powered state follows the pilots alone.
 */
@PrefixGameTestTemplate(false)
public final class PilotRedstoneTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_redstone",
            timeoutTicks = 300)
    public static void theRcuPowersItsNeighboursOnlyWhileAPilotIsActive(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3800, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> setOutput(level, installed[0], rig, true))
                .thenExecute(() -> {
                    expectSignal("no pilot", 0, powerNextTo(level, installed[0], rig));
                    check(!isRcuPowered(level, installed[0], rig), "RCU powered property must be false without pilot");
                    RcuScene.hold(pilot, PilotScene.controller(rig.rcuId()));
                    // A session that has not connected yet does not power the RCU.
                    SessionService.Result opened = SessionService.open(server, pilot,
                            new UseIntent(SessionKind.PILOT, pilot.getUUID(), rig.rcuId(), null));
                    check(opened.succeeded(), "the session was refused: " + opened.outcome());
                    expectSignal("connecting session", 0, powerNextTo(level, installed[0], rig));
                    check(!isRcuPowered(level, installed[0], rig), "RCU powered property must be false while connecting");
                    // Starting again renews that session, which is what makes it active.
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.ALREADY_OPEN,
                            "the start did not renew the open session");
                    expectSignal("active pilot", 15, powerNextTo(level, installed[0], rig));
                    check(isRcuPowered(level, installed[0], rig), "RCU powered property must be true with active pilot");
                })
                .thenExecute(() -> {
                    PilotActivity.stop(pilot);
                    expectSignal("pilot switched off", 0, powerNextTo(level, installed[0], rig));
                    check(!isRcuPowered(level, installed[0], rig), "RCU powered property must return to false");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_two_pilots",
            timeoutTicks = 300)
    public static void twoPilotsOnOneInstallationKeepThePowerUntilTheLastOneStops(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3810, 100, 3000);
        ServerPlayer first = PilotScene.pilot(level, origin.offset(0, 0, 100));
        ServerPlayer second = PilotScene.pilot(level, origin.offset(1, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];

        PilotScene.build(helper.startSequence(), rig, first, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> RcuRegistry.applyAccess(server,
                        RcuScene.unit(level, installed[0].inPlot(rig.rcuPos())), AccessMode.PUBLIC, Set.of()))
                .thenExecute(() -> setOutput(level, installed[0], rig, true))
                .thenExecute(() -> {
                    PilotScene.startPilot(server, first, rig.rcuId());
                    PilotScene.startPilot(server, second, rig.rcuId());
                    expectSignal("two pilots", 15, powerNextTo(level, installed[0], rig));
                    checkShownPilot(level, installed[0], rig, first);
                })
                .thenExecute(() -> {
                    PilotActivity.stop(first);
                    expectSignal("one pilot left", 15, powerNextTo(level, installed[0], rig));
                    checkShownPilot(level, installed[0], rig, second);
                })
                .thenExecute(() -> {
                    PilotActivity.stop(second);
                    expectSignal("no pilot left", 0, powerNextTo(level, installed[0], rig));
                    checkShownPilot(level, installed[0], rig, null);
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_output_setting",
            timeoutTicks = 300)
    public static void theOutputIsOffUntilTheOwnerTurnsItOn(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3820, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    check(!RcuScene.unit(level, installed[0].inPlot(rig.rcuPos())).redstoneOutput(),
                            "a new RCU must come with its output off");
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    // Piloted, so the block shows it, but with the output off nothing reaches the neighbours.
                    check(isRcuPowered(level, installed[0], rig), "RCU powered property must follow the pilot");
                    expectSignal("piloted, output off", 0, powerNextTo(level, installed[0], rig));
                })
                .thenExecute(() -> {
                    // Turned on during the flight: the neighbours get the signal at once.
                    setOutput(level, installed[0], rig, true);
                    expectSignal("piloted, output on", 15, powerNextTo(level, installed[0], rig));
                })
                .thenExecute(() -> {
                    setOutput(level, installed[0], rig, false);
                    expectSignal("piloted, output off again", 0, powerNextTo(level, installed[0], rig));
                    check(isRcuPowered(level, installed[0], rig), "turning the output off must not end the pilot");
                })
                .thenExecute(() -> PilotActivity.stop(pilot))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** Turns the RCU's output on or off, as the output screen does once it has checked the player. */
    private static void setOutput(ServerLevel level, RcuScene.Vehicle vehicle, PilotScene.Rig rig, boolean enabled) {
        BlockPos pos = vehicle.inPlot(rig.rcuPos());
        RcuScene.unit(level, pos).setRedstoneOutput(enabled);
        PilotOutput.refresh(level, pos);
    }

    /** What a block next to the RCU reads from it, which is what Redstone passes on to its neighbours. */
    private static int powerNextTo(ServerLevel level, RcuScene.Vehicle vehicle, PilotScene.Rig rig) {
        return level.getBestNeighborSignal(vehicle.inPlot(rig.rcuPos()).above());
    }

    /** Whom clients are told the dish antenna is to follow; and they are told nothing else of what the RCU keeps. */
    private static void checkShownPilot(ServerLevel level, RcuScene.Vehicle vehicle, PilotScene.Rig rig, @Nullable ServerPlayer pilot) {
        CompoundTag sent = RcuScene.unit(level, vehicle.inPlot(rig.rcuPos())).getUpdateTag(level.registryAccess());
        check(sent.getAllKeys().equals(Set.of("Pilot")), "clients are sent " + sent);
        check(sent.getString("Pilot").equals(pilot == null ? "" : pilot.getUUID().toString()), "the pilot shown is " + sent);
    }

    private static boolean isRcuPowered(ServerLevel level, RcuScene.Vehicle vehicle, PilotScene.Rig rig) {
        return level.getBlockState(vehicle.inPlot(rig.rcuPos())).getValue(RemoteControlUnitBlock.POWERED);
    }
}
