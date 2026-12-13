package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.gps.GpsFix;
import com.radaeli.create_rc.fpv.gps.GpsReport;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.range.RangeSettings;
import com.radaeli.create_rc.range.ReachRules;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuSavedData;
import com.radaeli.create_rc.rcu.RcuUpgradesMenu;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * The GPS upgrade (PLANO-HUD-E-GPS H2): its slot, its copy in the index and in the save, and what the FPV status
 * says of it. The merge and disassembly cases are in {@link StructureChangeTests}.
 */
@PrefixGameTestTemplate(false)
public final class GpsTests {
    private static final String TEMPLATE = "empty";
    /** The copper antenna's 700 blocks, so a view can be walked out of range. */
    private static final RangeSettings TEST_RANGES = new RangeSettings(700, 1000, 1500, false, 2000, 0.15, true);

    private GpsTests() {
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "gps_mirror",
            timeoutTicks = 300)
    public static void theGpsGoesIntoItsSlotTheIndexAndTheSave(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(7600, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    RcuScene.stand(owner, pos);
                    check(!unit.upgradeMirror().gps() && !shown(level, pos) && !RcuScene.entry(level, id[0]).gps(),
                            "a new RCU has a GPS");
                    check(card(unit).lines().get(0).valueKey().equals("upgrade.create_rc.gps.none"),
                            "the empty slot: " + card(unit).lines());

                    useOn(level, pos, owner, new ItemStack(ModContent.GPS_MODULE.get()));
                    check(unit.upgradeMirror().gps(), "the GPS was not installed from the hand");
                    check(shown(level, pos), "the block state does not show the GPS");
                    check(RcuScene.entry(level, id[0]).gps(), "the index does not hold the GPS");
                    check(owner.getMainHandItem().isEmpty(), "the installed GPS stayed in hand");
                    check(unit.antennaTier() == 0, "the GPS counted as an antenna");
                    check(card(unit).installed().is(ModContent.GPS_MODULE.get())
                            && card(unit).lines().get(0).valueKey().equals("upgrade.create_rc.gps.fpv"),
                            "the card: " + card(unit));

                    useOn(level, pos, owner, new ItemStack(ModContent.GPS_MODULE.get()));
                    check(owner.getMainHandItem().is(ModContent.GPS_MODULE.get()), "a second GPS was swallowed");

                    useOn(level, pos, owner, new ItemStack(ModContent.COPPER_ANTENNA.get()));
                    RcuEntry entry = RcuScene.entry(level, id[0]);
                    check(entry.gps() && entry.antennaTier() == 1, "the two upgrades: " + entry.upgrades());

                    CompoundTag block = unit.saveWithFullMetadata(level.registryAccess());
                    RemoteControlUnitBlockEntity loaded = new RemoteControlUnitBlockEntity(pos, level.getBlockState(pos));
                    loaded.loadWithComponents(block, level.registryAccess());
                    check(loaded.upgradeMirror().equals(unit.upgradeMirror()), "the block lost an upgrade on reload");

                    RcuSavedData live = level.getServer().overworld().getDataStorage()
                            .computeIfAbsent(RcuSavedData.FACTORY, RcuSavedData.DATA_NAME);
                    CompoundTag saved = live.save(new CompoundTag(), level.registryAccess());
                    check(reload(saved, level, id[0]).gps(), "the index lost the GPS on reload");
                    // A file from before the GPS has no key for it.
                    ListTag entries = saved.getList("Entries", Tag.TAG_COMPOUND);
                    for (int i = 0; i < entries.size(); i++) {
                        entries.getCompound(i).remove("Gps");
                    }
                    RcuEntry old = reload(saved, level, id[0]);
                    check(!old.gps() && old.antennaTier() == 1, "an older save: " + old.upgrades());

                    unit.upgrades().setItem(RcuUpgradesMenu.GPS_SLOT, ItemStack.EMPTY);
                    check(!shown(level, pos), "the block state still shows the GPS");
                    entry = RcuScene.entry(level, id[0]);
                    check(!entry.gps() && entry.antennaTier() == 1, "taking the GPS out: " + entry.upgrades());
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "gps_status",
            timeoutTicks = 1200)
    public static void theStatusCarriesThePositionOnlyWithTheModuleAndASignal(GameTestHelper helper) {
        RcuScene.releaseAll();
        LoadingConfig.override("rangeSettings", TEST_RANGES);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7700, 100, 3000);
        ServerPlayer observer = PilotScene.pilot(level, origin.offset(0, 0, 300));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin).withAntenna(1).withGps();
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 3) {
                FpvService.heartbeat(server, observer);
            }
        });

        PilotScene.build(helper.startSequence(), rig, observer, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> PilotScene.awaitView(server, observer, rig.rcuId()))
                .thenExecute(() -> {
                    check(RcuScene.entry(level, rig.rcuId()).gps(), "the GPS did not travel with the block");
                    FpvPayloads.Status status = status(server, observer);
                    GpsFix fix = status.gps().fix();
                    check(status.gps().installed() && fix != null && fix.sameDimension(), "no position: " + status);
                    // The same place the range is measured to.
                    ReachRules.Position reach = RemoteReach.positionOf(server, observer, rig.rcuId()).orElseThrow();
                    double distance = new Vec3(fix.x(), fix.y(), fix.z()).distanceTo(observer.position());
                    check(Math.abs(distance - reach.distance()) < 0.01,
                            "the GPS says " + distance + " and the range " + reach.distance());
                    check(sent(status).equals(status), "the status changed on the wire: " + sent(status));
                    moveTo(observer, origin, 900);
                })
                .thenExecuteAfter(2, () -> {
                    FpvPayloads.Status status = status(server, observer);
                    check(status.outOfRange() && status.gps().equals(GpsReport.NO_FIX),
                            "a position went out without signal: " + status);
                    check(sent(status).equals(status), "the status changed on the wire: " + sent(status));
                    moveTo(observer, origin, 300);
                })
                .thenWaitUntil(() -> check(view(observer).state() == SessionState.ACTIVE, "not back in range"))
                .thenExecute(() -> {
                    check(status(server, observer).gps().fix() != null, "no position back in range");
                    unit(level, installed[0], rig).upgrades().setItem(RcuUpgradesMenu.GPS_SLOT, ItemStack.EMPTY);
                    FpvPayloads.Status status = status(server, observer);
                    check(status.gps().equals(GpsReport.NONE), "the GPS outlived its removal: " + status);
                    check(view(observer).state() == SessionState.ACTIVE, "taking the GPS out ended the view");
                    check(sent(status).equals(status), "the status changed on the wire: " + sent(status));
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    private static boolean shown(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(RemoteControlUnitBlock.GPS);
    }

    private static RcuAccessPayloads.UpgradeCard card(RemoteControlUnitBlockEntity unit) {
        return RcuAccessService.upgradeCards(unit).get(UpgradeType.GPS.slot());
    }

    private static void useOn(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static RcuEntry reload(CompoundTag saved, ServerLevel level, UUID id) {
        return RcuSavedData.FACTORY.deserializer().apply(saved, level.registryAccess()).index().find(id).orElseThrow();
    }

    private static Session view(ServerPlayer player) {
        List<Session> sessions = SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID())
                        && !session.state().equals(SessionState.CLOSED))
                .toList();
        check(sessions.size() == 1, "FPV sessions: " + sessions.size());
        return sessions.get(0);
    }

    private static FpvPayloads.Status status(MinecraftServer server, ServerPlayer player) {
        return FpvService.status(server, view(player));
    }

    /** The status as the client reads it. */
    private static FpvPayloads.Status sent(FpvPayloads.Status status) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        FpvPayloads.Status.STREAM_CODEC.encode(buffer, status);
        FpvPayloads.Status read = FpvPayloads.Status.STREAM_CODEC.decode(buffer);
        check(buffer.readableBytes() == 0, "bytes left over: " + buffer.readableBytes());
        buffer.release();
        return read;
    }

    private static RemoteControlUnitBlockEntity unit(ServerLevel level, RcuScene.Vehicle vehicle,
                                                     PilotScene.Rig rig) {
        BlockPos pos = vehicle.inPlot(rig.rcuPos());
        check(level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity, "no RCU on the vehicle at " + pos);
        return (RemoteControlUnitBlockEntity) level.getBlockEntity(pos);
    }

    private static void moveTo(ServerPlayer player, BlockPos origin, int distance) {
        player.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + distance);
    }
}
