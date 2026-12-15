package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Phase 6: FPV through the goggles and the FPV key, as the server sees it. The key is simulated by calling
 * {@link FpvService#toggle}, which is what the client's TOGGLE report runs. Fake players send no heartbeats, so
 * the tests send them every tick.
 */
@PrefixGameTestTemplate(false)
public final class GogglesSessionTests {
    private static final String TEMPLATE = "empty";

    private static ItemStack goggles(@Nullable UUID bound) {
        ItemStack stack = new ItemStack(ModContent.FPV_GOGGLES.get());
        if (bound != null) {
            stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(bound));
        }
        return stack;
    }

    private static void wear(ServerPlayer player, ItemStack stack) {
        player.setItemSlot(EquipmentSlot.HEAD, stack);
    }

    private static void placeCamera(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, ModContent.FPV_CAMERA.get().defaultBlockState().setValue(FpvCameraBlock.FACING, facing), 3);
    }

    @Nullable
    private static UUID cameraId(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera.cameraId() : null;
    }

    @Nullable
    private static Session fpvOf(ServerPlayer player) {
        return SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst().orElse(null);
    }

    @Nullable
    private static Session pilotOf(ServerPlayer player) {
        return SessionRegistry.pilot().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst().orElse(null);
    }

    private static Session expectFpv(ServerPlayer player, SessionState state) {
        Session session = fpvOf(player);
        check(session != null, "no FPV session");
        check(session.state() == state, "the FPV session is " + session.state() + ", expected " + state);
        return session;
    }

    private static void expectClosed(Session session, CloseReason reason) {
        check(session.state() == SessionState.CLOSED && session.closeReason().orElse(null) == reason,
                "the FPV session is " + session.state() + " / " + session.closeReason().orElse(null) + ", expected " + reason);
    }

    /**
     * Opens a chest menu the way {@code ServerPlayer.openMenu} does: the menu becomes the player's container and
     * the open event is posted. A fake player's own {@code openMenu} opens nothing.
     */
    private static void openChest(ServerPlayer player) {
        ChestMenu menu = ChestMenu.threeRows(1, player.getInventory());
        player.containerMenu = menu;
        NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, menu));
    }

    private static void reset(MinecraftServer server) {
        RcuScene.releaseAll();
        LoadingConfig.clearOverrides();
        LoadingService.onServerStopping(server);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_session",
            timeoutTicks = 400)
    public static void theKeyOpensFromWornGogglesAndEveryExitRestoresTheView(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        BlockPos rcuPos = new BlockPos(3000, 100, 7000);
        BlockPos cameraPos = rcuPos.offset(4, 0, 0);
        RcuScene.force(level, rcuPos, 1);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(rcuPos.getX() + 0.5, rcuPos.getY(), rcuPos.getZ() + 600.5);
        UUID[] ids = new UUID[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> FpvService.heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, observer);
                    placeCamera(level, cameraPos, Direction.NORTH);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, rcuPos);
                    check(ids[0] != null && cameraId(level, cameraPos) != null, "identities not assigned yet");
                })
                .thenExecute(() -> {
                    ((FpvCameraBlockEntity) level.getBlockEntity(cameraPos)).setLinkedRcu(ids[0]);
                    // The key with nothing worn, with goggles in hand, and with unbound goggles opens nothing.
                    FpvService.toggle(server, observer);
                    RcuScene.hold(observer, goggles(ids[0]));
                    FpvService.toggle(server, observer);
                    RcuScene.hold(observer, ItemStack.EMPTY);
                    wear(observer, goggles(null));
                    FpvService.toggle(server, observer);
                    check(fpvOf(observer) == null, "FPV opened without bound goggles worn");
                    // Wearing bound goggles alone opens nothing either (PRD 8.5).
                    wear(observer, goggles(ids[0]));
                    check(fpvOf(observer) == null, "wearing the goggles opened a session");
                    FpvService.toggle(server, observer);
                    session[0] = expectFpv(observer, SessionState.ACTIVE);
                    check(RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream did not open");
                })
                .thenExecuteAfter(2, () -> {
                    // No inventory opens while observing.
                    openChest(observer);
                    check(observer.containerMenu == observer.inventoryMenu, "a container stayed open during FPV");
                    // The key again ends it.
                    FpvService.toggle(server, observer);
                    expectClosed(session[0], CloseReason.VOLUNTARY);
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream outlived the session");
                    // Outside FPV, containers open normally.
                    openChest(observer);
                    check(observer.containerMenu != observer.inventoryMenu, "a container was blocked outside FPV");
                    observer.closeContainer();
                    FpvService.toggle(server, observer);
                    session[0] = expectFpv(observer, SessionState.ACTIVE);
                    // Taking the goggles off ends it on the next check.
                    wear(observer, ItemStack.EMPTY);
                })
                .thenExecuteAfter(2, () -> {
                    expectClosed(session[0], CloseReason.EQUIPMENT_REMOVED);
                    wear(observer, goggles(ids[0]));
                    FpvService.toggle(server, observer);
                    session[0] = expectFpv(observer, SessionState.ACTIVE);
                    // Goggles bound to another RCU are another item.
                    wear(observer, goggles(UUID.randomUUID()));
                })
                .thenExecuteAfter(2, () -> {
                    expectClosed(session[0], CloseReason.ITEM_CHANGED);
                    wear(observer, goggles(ids[0]));
                    FpvService.toggle(server, observer);
                    session[0] = expectFpv(observer, SessionState.ACTIVE);
                    // Fake players cannot be hurt, so the death is posted as the game posts it.
                    NeoForge.EVENT_BUS.post(new LivingDeathEvent(observer, level.damageSources().generic()));
                    expectClosed(session[0], CloseReason.DEATH);
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer was left after death");
                })
                .thenExecute(() -> reset(server))
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_independent",
            timeoutTicks = 600)
    public static void pilotingAndObservingAreIndependentSessions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        BlockPos origin = new BlockPos(3040, 100, 7000);
        BlockPos cameraPos = origin.offset(-1, 1, 0);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        ServerPlayer observer = PilotScene.pilot(level, origin.offset(1, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] sessions = new Session[3];
        helper.onEachTick(() -> {
            PilotActivity.heartbeat(server, pilot);
            FpvService.heartbeat(server, pilot);
            FpvService.heartbeat(server, observer);
        });

        helper.startSequence()
                .thenExecute(() -> {
                    rig.place(pilot);
                    placeCamera(level, cameraPos, Direction.WEST);
                })
                .thenWaitUntil(rig::awaitReady)
                .thenExecute(rig::tune)
                .thenExecuteAfter(5, () -> installed[0] = RcuScene.assembleWith(level, origin, List.of(rig.inside(), cameraPos)))
                .thenWaitUntil(() -> {
                    RcuEntry entry = RcuScene.entry(level, rig.rcuId());
                    check(entry != null && installed[0].sublevelId().equals(entry.sublevelId())
                            && RcuRegistry.isReady(server, entry), "the installation is not ready yet");
                    check(CameraRegistry.camerasOf(server, entry).size() == 1, "the vehicle camera is not found yet");
                })
                .thenExecute(() -> {
                    RcuRegistry.applyAccess(server, RcuScene.unit(level, installed[0].inPlot(rig.rcuPos())),
                            AccessMode.PUBLIC, Set.of());
                    // Piloting without goggles, observing without a controller, and both by the same person.
                    sessions[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    wear(observer, goggles(rig.rcuId()));
                    FpvService.toggle(server, observer);
                    wear(pilot, goggles(rig.rcuId()));
                    FpvService.toggle(server, pilot);
                })
                .thenWaitUntil(() -> {
                    check(sessions[0].state() == SessionState.ACTIVE, "the pilot is " + sessions[0].state());
                    sessions[1] = expectFpv(observer, SessionState.ACTIVE);
                    sessions[2] = expectFpv(pilot, SessionState.ACTIVE);
                })
                .thenExecute(() -> {
                    check(LoadingService.references().isRequested(installed[0].sublevelId()),
                            "the sessions hold no loading reference");
                    // The pilot leaves FPV: piloting and the other observer go on.
                    FpvService.toggle(server, pilot);
                    expectClosed(sessions[2], CloseReason.VOLUNTARY);
                    check(sessions[0].state() == SessionState.ACTIVE, "leaving FPV ended the pilot");
                    check(sessions[1].state() == SessionState.ACTIVE, "leaving FPV ended another observer");
                    // The pilot stops piloting: the observer goes on.
                    PilotActivity.stop(pilot);
                    check(sessions[0].state() == SessionState.CLOSED, "the pilot did not stop");
                    check(sessions[1].state() == SessionState.ACTIVE, "the end of the pilot ended the observer");
                    check(pilotOf(observer) == null, "the observer got a pilot session");
                })
                .thenExecuteAfter(5, () -> {
                    check(sessions[1].state() == SessionState.ACTIVE, "the observer did not survive the pilot's exit");
                    check(RemoteViewTracker.INSTANCE.isOpen(sessions[1].id()), "the observer's stream closed");
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "goggles_loading",
            timeoutTicks = 1500)
    public static void anObserverAloneLoadsAnUnloadedVehicleAndCanCancelWhileItLoads(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        BlockPos origin = new BlockPos(3080, 100, 7000);
        BlockPos rcuPos = origin.above();
        BlockPos cameraPos = origin.offset(1, 1, 0);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 600.5);
        UUID[] ids = new UUID[1];
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> FpvService.heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.force(level, origin, 1);
                    RcuScene.placeUnit(level, rcuPos, observer);
                    level.setBlock(origin.offset(1, 0, 0), Blocks.STONE.defaultBlockState(), 3);
                    placeCamera(level, cameraPos, Direction.SOUTH);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, rcuPos);
                    check(ids[0] != null && cameraId(level, cameraPos) != null, "identities not assigned yet");
                })
                .thenExecuteAfter(5, () -> vehicle[0] = RcuScene.assembleWith(level, origin, List.of(cameraPos)))
                .thenWaitUntil(() -> {
                    RcuEntry entry = RcuScene.entry(level, ids[0]);
                    check(entry != null && vehicle[0].sublevelId().equals(entry.sublevelId())
                            && RcuRegistry.isReady(server, entry), "the installation is not ready yet");
                    check(RcuRegistry.lastChunk(server, vehicle[0].sublevelId()).isPresent(),
                            "the index has not recorded the sublevel's chunk yet");
                })
                // Nothing keeps the vehicle loaded any more.
                .thenExecute(() -> {
                    RcuScene.releaseAll();
                    LoadingConfig.override("fpvLocalView", false); // releaseAll cleared it
                })
                .thenWaitUntil(() -> check(!loaded(level, vehicle[0]), "waiting for the vehicle to unload"))
                .thenExecute(() -> {
                    level.save(null, true, false);
                    wear(observer, goggles(ids[0]));
                    FpvService.toggle(server, observer);
                    session[0] = expectFpv(observer, SessionState.LOADING);
                    check(LoadingService.references().isRequested(vehicle[0].sublevelId()),
                            "an observer alone did not request the vehicle (D02)");
                    // Cancelled while connecting: the session ends and nothing it held stays requested.
                    FpvService.toggle(server, observer);
                    expectClosed(session[0], CloseReason.VOLUNTARY);
                    check(LoadingService.references().holderCount(vehicle[0].sublevelId()) == 0,
                            "the cancelled session kept its loading reference");
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "a cancelled session opened a stream");
                    FpvService.toggle(server, observer);
                    session[0] = expectFpv(observer, SessionState.LOADING);
                })
                .thenWaitUntil(() -> check(session[0].state() == SessionState.ACTIVE,
                        "waiting for the vehicle to load; the session is " + session[0].state()))
                .thenExecute(() -> {
                    check(loaded(level, vehicle[0]), "ACTIVE, yet the vehicle is not loaded");
                    check(RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream did not open after loading");
                    reset(server);
                })
                .thenSucceed();
    }

    private static boolean loaded(ServerLevel level, RcuScene.Vehicle vehicle) {
        return SubLevelContainer.getContainer(level).getSubLevel(vehicle.sublevelId()) instanceof ServerSubLevel sub
                && !sub.isRemoved();
    }
}
