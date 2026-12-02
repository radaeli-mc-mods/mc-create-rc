package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/** What refuses a pilot before it starts, and what a repeated start does. */
@PrefixGameTestTemplate(false)
public final class PilotActivationTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_unbound",
            timeoutTicks = 200)
    public static void anUnboundControllerStartsNothing(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos origin = new BlockPos(3900, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);

        helper.startSequence()
                .thenExecute(() -> rig.place(pilot))
                .thenWaitUntil(rig::awaitReady)
                .thenExecute(() -> {
                    RcuScene.hold(pilot, PilotScene.controller(null));
                    check(PilotActivity.start(level.getServer(), pilot) == SessionService.Outcome.NOT_PAIRED,
                            "an unbound controller was not refused");
                    check(SessionRegistry.all().isEmpty(), "an unbound controller left a session behind");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** Decision D05 is open, so a static installation (never assembled into a sublevel) is refused. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_static",
            timeoutTicks = 200)
    public static void aStaticInstallationIsRefusedUntilDecisionD05(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3910, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);

        helper.startSequence()
                .thenExecute(() -> rig.place(pilot))
                .thenWaitUntil(rig::awaitReady)
                .thenExecute(() -> {
                    RcuScene.hold(pilot, PilotScene.controller(rig.rcuId()));
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.STATIC_UNSUPPORTED,
                            "a static installation was not refused");
                    check(SessionRegistry.all().isEmpty(), "a refused static installation left a session behind");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_spectator",
            timeoutTicks = 300)
    public static void aSpectatorCannotPilot(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3920, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenExecute(() -> {
                    pilot.gameMode.changeGameModeForPlayer(GameType.SPECTATOR);
                    RcuScene.hold(pilot, PilotScene.controller(rig.rcuId()));
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.DENIED,
                            "a spectator was not refused");
                    check(SessionRegistry.all().isEmpty(), "a refused spectator left a session behind");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_second_start",
            timeoutTicks = 300)
    public static void aSecondStartOnTheSameInstallationRenewsInsteadOfOpeningAnother(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3930, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenExecute(() -> {
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.ALREADY_OPEN,
                            "a second start opened another session");
                    check(SessionRegistry.pilot().size() == 1, "the second start left a duplicate session");
                })
                .thenExecute(() -> {
                    PilotActivity.stop(pilot);
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }
}
