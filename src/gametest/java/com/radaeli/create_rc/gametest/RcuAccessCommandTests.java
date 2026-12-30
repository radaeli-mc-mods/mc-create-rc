package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionKind;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.UseIntent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * {@code /create_rc rcu access}: who may read and who may change, what a refusal looks like, and that
 * revoking a player ends their session. Each test has its own batch because {@link RcuScene} keeps shared state.
 *
 * <p>The game-test server has no profile cache, so a player's name cannot be resolved here. The list is
 * therefore set through {@link RcuRegistry} directly; the name-based {@code allow} and {@code revoke} are
 * checked in game, as listed in {@code docs/VALIDACAO-FASE-2.md}.
 */
@PrefixGameTestTemplate(false)
public final class RcuAccessCommandTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "access_owner_only", timeoutTicks = 200)
    public static void onlyTheOwnerChangesTheModeAndAStrangerIsRefused(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3230, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    RcuScene.stand(stranger, pos);
                    check(RcuScene.command(stranger, "create_rc rcu access " + at + " mode private") == 0,
                            "a stranger changed the access mode");
                    check(RcuScene.command(stranger, "create_rc rcu access " + at + " show") == 1,
                            "a nearby player could not read the access settings");
                    check(entry(level, pos).accessMode() == AccessMode.PUBLIC, "the refused change was applied");

                    RcuScene.stand(owner, pos);
                    check(RcuScene.command(owner, "create_rc rcu access " + at + " mode private") == 1,
                            "the owner could not change the access mode");
                    check(entry(level, pos).accessMode() == AccessMode.PRIVATE, "the owner's change was not indexed");
                    check(RcuScene.unit(level, pos).accessMode() == AccessMode.PRIVATE,
                            "the owner's change was not written to the block");
                })
                .thenExecute(() -> {
                    RcuScene.stand(stranger, pos);
                    check(RcuScene.command(stranger, "create_rc rcu access " + at + " mode public") == 0,
                            "a stranger changed a private RCU back to public");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "access_shared_revoke", timeoutTicks = 200)
    public static void sharingAllowsAListedPlayerAndRevokingEndsTheirSession(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3240, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer guest = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();
        UUID[] rcu = new UUID[1];
        Session[] session = new Session[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    check(RcuScene.command(owner, "create_rc rcu access " + at + " allow nobody_here") == 0,
                            "an unknown player was added to the list");
                    check(RcuScene.command(owner, "create_rc rcu access " + at + " mode shared") == 1,
                            "the owner could not share the RCU");

                    RcuRegistry.applyAccess(level.getServer(), RcuScene.unit(level, pos), AccessMode.SHARED,
                            Set.of(guest.getUUID()));
                    check(entry(level, pos).allowedPlayers().contains(guest.getUUID()), "the list was not indexed");
                    check(PermissionService.mayUse(level.getServer(), rcu[0], guest.getUUID()),
                            "a listed player is refused by a shared RCU");

                    RcuScene.hold(guest, RcuScene.controller(rcu[0]));
                    RcuScene.stand(guest, pos);
                    SessionService.Result opened = SessionService.open(level.getServer(), guest,
                            new UseIntent(SessionKind.PILOT, guest.getUUID(), rcu[0], null));
                    check(opened.succeeded(), "a listed player could not open a session: " + opened.outcome());
                    session[0] = SessionRegistry.pilot().find(opened.sessionId()).orElseThrow();
                })
                .thenExecute(() -> {
                    RcuRegistry.applyAccess(level.getServer(), RcuScene.unit(level, pos), AccessMode.SHARED, Set.of());
                    check(!PermissionService.mayUse(level.getServer(), rcu[0], guest.getUUID()),
                            "a revoked player is still authorised");
                    check(PermissionService.reevaluate(level.getServer(), rcu[0]) == 1,
                            "revoking the player did not close their session");
                    check(session[0].closeReason().orElse(null) == CloseReason.ACCESS_REVOKED,
                            "the session closed for another reason: " + session[0].closeReason());
                    check(SessionRegistry.all().isEmpty(), "a revoked session is still registered");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "access_service_screen", timeoutTicks = 200)
    public static void accessServiceEnforcesOwnerModeAndRevoke(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3250, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    rcu[0] = RcuScene.unitId(level, pos);
                    check(rcu[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RcuScene.stand(stranger, pos);
                    RcuAccessPayloads.Snapshot denied = RcuAccessService.setMode(stranger, rcu[0], AccessMode.PRIVATE.ordinal());
                    check(denied.feedbackError(), "stranger must be refused by access service");
                    check(entry(level, pos).accessMode() == AccessMode.PUBLIC, "mode must stay public");

                    RcuScene.stand(owner, pos);
                    RcuAccessPayloads.Snapshot shared = RcuAccessService.setMode(owner, rcu[0], AccessMode.SHARED.ordinal());
                    check(!shared.feedbackError(), "owner could not switch mode via service");
                    check(shared.modeOrdinal() == AccessMode.SHARED.ordinal(), "snapshot mode mismatch");

                    RcuRegistry.applyAccess(level.getServer(), RcuScene.unit(level, pos), AccessMode.SHARED,
                            Set.of(stranger.getUUID()));
                    RcuScene.hold(stranger, RcuScene.controller(rcu[0]));
                    SessionService.Result opened = SessionService.open(level.getServer(), stranger,
                            new UseIntent(SessionKind.PILOT, stranger.getUUID(), rcu[0], null));
                    check(opened.succeeded(), "listed player could not open session");

                    RcuAccessPayloads.Snapshot revoked = RcuAccessService.revokeAllowed(owner, rcu[0], stranger.getUUID());
                    check(!revoked.feedbackError(), "owner revoke failed");
                    check(revoked.allowed().isEmpty(), "revoked player still in snapshot");
                    check(SessionRegistry.all().isEmpty(), "revoking via service did not close active session");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** Only the owner names an RCU; the name is on the block, in the index and saved, and an empty one takes it away. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_rename", timeoutTicks = 200)
    public static void onlyTheOwnerRenamesAnRcuAndTheNameLastsAsLongAsTheBlock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3270, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    rcu[0] = RcuScene.unitId(level, pos);
                    check(rcu[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RcuScene.stand(stranger, pos);
                    check(RcuAccessService.rename(stranger, rcu[0], "Stolen").feedbackError(), "a stranger renamed it");
                    check(entry(level, pos).name().isEmpty(), "the refused name was kept");

                    RcuScene.stand(owner, pos);
                    RcuAccessPayloads.Snapshot named = RcuAccessService.rename(owner, rcu[0], "  Falcon ");
                    check(!named.feedbackError() && named.name().equals("Falcon"), "the owner could not name it");
                    check(RcuScene.unit(level, pos).unitName().equals("Falcon"), "the block has no name");
                    check(RcuRegistry.nameOf(level.getServer(), rcu[0]).equals("Falcon"), "the index has no name");
                    CompoundTag saved = RcuScene.unit(level, pos).saveWithoutMetadata(level.registryAccess());
                    RcuScene.unit(level, pos).loadWithComponents(saved, level.registryAccess());
                    check(RcuScene.unit(level, pos).unitName().equals("Falcon"), "the name was not saved with the block");
                })
                .thenExecuteAfter(RcuRegistry.SWEEP_INTERVAL_TICKS + 1, () -> {
                    check(entry(level, pos).name().equals("Falcon"), "the sweep lost the name");
                    check(RcuAccessService.rename(owner, rcu[0], " ").name().isEmpty(), "an empty name was not taken");
                    check(entry(level, pos).name().isEmpty(), "the index kept the old name");
                    RcuAccessService.rename(owner, rcu[0], "Falcon");
                    level.removeBlock(pos, false);
                    check(RcuRegistry.nameOf(level.getServer(), rcu[0]).isEmpty(), "a broken RCU kept its name");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    private static RcuEntry entry(ServerLevel level, BlockPos pos) {
        UUID id = RcuScene.unitId(level, pos);
        return RcuRegistry.indexOf(level.getServer()).find(id).orElseThrow();
    }
}
