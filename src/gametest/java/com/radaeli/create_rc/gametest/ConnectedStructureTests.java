package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.spring.SpringBlockEntity;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * An installation is the whole structure it is part of: the sublevels joined to the RCU's own, by a swivel bearing, a
 * spring, a rope or a docking connector, answer its pilots, and stop the moment they come off.
 */
@PrefixGameTestTemplate(false)
public final class ConnectedStructureTests {
    private static final String TEMPLATE = "empty";
    /** The one place on a rig's floor, relative to its origin, that is free for a connecting block. */
    private static final BlockPos SPOT = new BlockPos(-1, 1, 0);

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "structure_swivel",
            timeoutTicks = 600)
    public static void aPilotReachesPartsOnSwivelBearingsUntilTheyComeOff(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(9000, 100, 5000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Rig neighbour = PilotScene.Rig.at(level, origin.offset(0, 0, 8));
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[2];
        BlockPos[] bearings = new BlockPos[2];
        UUID[] parts = new UUID[2];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle),
                        neighbour, pilot, vehicle -> installed[1] = vehicle)
                .thenExecute(() -> {
                    bearings[0] = installed[0].inPlot(origin.offset(SPOT));
                    placePart(level, bearings[0], Direction.UP);
                })
                .thenWaitUntil(() -> PilotScene.awaitLink(level, bearings[0].above(2)))
                .thenExecute(() -> PilotScene.tune(level, bearings[0].above(2)))
                .thenExecuteAfter(2, () -> parts[0] = assemblePart(level, bearings[0]))
                .thenExecuteAfter(2, () -> {
                    // A tip on a bearing of its own, on the side of the wing: joined to the RCU only through the wing.
                    bearings[1] = bearing(level, bearings[0]).getPlatePos().above().east();
                    placePart(level, bearings[1], Direction.EAST);
                })
                .thenWaitUntil(() -> PilotScene.awaitLink(level, bearings[1].east().above()))
                .thenExecute(() -> PilotScene.tune(level, bearings[1].east().above()))
                .thenExecuteAfter(2, () -> parts[1] = assemblePart(level, bearings[1]))
                .thenExecuteAfter(2, () -> {
                    check(Set.of(installed[0].sublevelId(), parts[0], parts[1]).size() == 3,
                            "the wing and its tip must be sublevels of their own");
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> {
                    expectSignal("main body", 15, PilotScene.receivedAt(installed[0], level, rig.inside()));
                    expectSignal("wing", 15, receivedOn(level, parts[0]));
                    expectSignal("wing tip", 15, receivedOn(level, parts[1]));
                })
                .thenExecute(() -> {
                    expectSignal("neighbour that is only near", 0,
                            PilotScene.receivedAt(installed[1], level, neighbour.inside()));
                    holding.release(pilot);
                })
                .thenExecuteAfter(2, () -> {
                    expectSignal("wing after release", 0, receivedOn(level, parts[0]));
                    expectSignal("wing tip after release", 0, receivedOn(level, parts[1]));
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> expectSignal("wing tip, held again", 15, receivedOn(level, parts[1])))
                // The wing comes off with the button still held.
                .thenExecute(() -> level.setBlock(bearings[0], Blocks.AIR.defaultBlockState(), 3))
                .thenExecuteAfter(2, () -> {
                    expectSignal("main body without the wing", 15,
                            PilotScene.receivedAt(installed[0], level, rig.inside()));
                    expectSignal("wing that came off", 0, receivedOn(level, parts[0]));
                    expectSignal("tip of the wing that came off", 0, receivedOn(level, parts[1]));
                })
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /** The transmitter has no transmission of Create's own, so even up close only the route reaches a wing. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "structure_transmitter",
            timeoutTicks = 600)
    public static void aTransmitterReachesAndDiscoversAPartOnASwivelBearing(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(9200, 100, 5000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 8));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        BlockPos[] bearing = new BlockPos[1];
        UUID[] wing = new UUID[1];
        ControlLayout layout = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        // Only the wing listens to this pair.
        FrequencyPair pair = FrequencyPair.of(new ItemStack(Items.STICK), new ItemStack(Items.GOLD_INGOT));
        helper.onEachTick(() -> {
            if (TransmitterPoseService.isActive(pilot.getUUID()) && helper.getTick() % 10 == 0) {
                TransmitterPoseService.input(pilot, 1L << layout.buttonIndex("m1"), new byte[layout.axisCount()]);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    bearing[0] = installed[0].inPlot(origin.offset(SPOT));
                    placePart(level, bearing[0], Direction.UP);
                })
                .thenWaitUntil(() -> PilotScene.awaitLink(level, bearing[0].above(2)))
                .thenExecute(() -> {
                    LinkBehaviour link = BlockEntityBehaviour.get(level, bearing[0].above(2), LinkBehaviour.TYPE);
                    link.setFrequency(true, new ItemStack(Items.STICK));
                    link.setFrequency(false, new ItemStack(Items.GOLD_INGOT));
                })
                .thenExecuteAfter(2, () -> wing[0] = assemblePart(level, bearing[0]))
                // The link rejoins Create's networks a few ticks after its sublevel is assembled.
                .thenWaitUntil(() -> check(RemoteReach.receiverPairs(server, rig.rcuId()).stream()
                                .map(FrequencyPair::of).anyMatch(pair::equals),
                        "discovery missed the receiver on the wing: " + RemoteReach.receiverPairs(server, rig.rcuId())
                                .stream().map(FrequencyPair::of).toList()))
                .thenExecute(() -> {
                    ItemStack stack = new ItemStack(ModContent.INTERMEDIATE_CONTROLLER.get());
                    stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(rig.rcuId()));
                    TransmitterBindings.store(stack, TransmitterBindings.of(stack)
                            .withPair(layout, layout.slot("m1").orElseThrow(), pair));
                    pilot.setItemSlot(EquipmentSlot.CHEST, stack);
                    TransmitterPoseService.toggle(pilot);
                })
                .thenWaitUntil(() -> expectSignal("wing", 15, receivedOn(level, wing[0])))
                .thenExecute(() -> {
                    expectSignal("main body, on another pair", 0,
                            PilotScene.receivedAt(installed[0], level, rig.inside()));
                })
                // The key does nothing while the transmitter is still on its way up.
                .thenWaitUntil(() -> {
                    TransmitterPoseService.toggle(pilot);
                    check(!TransmitterPoseService.isActive(pilot.getUUID()), "the transmitter is still raised");
                })
                .thenWaitUntil(() -> expectSignal("wing, transmitter lowered", 0, receivedOn(level, wing[0])))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "structure_spring",
            timeoutTicks = 600)
    public static void aPilotReachesAStructureHeldByASpring(GameTestHelper helper) {
        joinedBy(helper, new BlockPos(9400, 100, 5000), "spring", (level, first, second) -> {
            SpringBlockEntity a = (SpringBlockEntity) level.getBlockEntity(first);
            SpringBlockEntity b = (SpringBlockEntity) level.getBlockEntity(second);
            a.setPartnerPos(second, subLevelAt(level, second));
            b.setPartnerPos(first, subLevelAt(level, first));
            a.setController(true);
            b.setController(false);
            a.setDesiredLength(4);
            b.setDesiredLength(4);
        });
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "structure_rope",
            timeoutTicks = 600)
    public static void aPilotReachesAStructureHeldByARope(GameTestHelper helper) {
        joinedBy(helper, new BlockPos(9600, 100, 5000), "rope_connector", (level, first, second) ->
                check(BlockEntityBehaviour.get(level, first, RopeStrandHolderBehavior.TYPE).createRope(
                        BlockEntityBehaviour.get(level, second, RopeStrandHolderBehavior.TYPE), false),
                        "the rope was refused"));
    }

    /** The connectors are paired directly: extending and pulling them together is the docking connector's own work. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "structure_docking",
            timeoutTicks = 600)
    public static void aPilotReachesADockedStructure(GameTestHelper helper) {
        joinedBy(helper, new BlockPos(9800, 100, 5000), "docking_connector", (level, first, second) -> {
            DockingConnectorBlockEntity a = (DockingConnectorBlockEntity) level.getBlockEntity(first);
            DockingConnectorBlockEntity b = (DockingConnectorBlockEntity) level.getBlockEntity(second);
            a.otherConnectorPosition = second;
            a.otherConnectorSubLevelId = subLevelAt(level, second);
            b.otherConnectorPosition = first;
            b.otherConnectorSubLevelId = subLevelAt(level, first);
        });
    }

    private interface Joint {
        void join(ServerLevel level, BlockPos first, BlockPos second);
    }

    /**
     * Two vehicles side by side: the second one ignores the pilot of the first, answers once a pair of
     * {@code block} joins them, and stops when the first vehicle's one is broken with the button still held.
     */
    private static void joinedBy(GameTestHelper helper, BlockPos origin, String block, Joint joint) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Rig other = PilotScene.Rig.at(level, origin.offset(0, 0, 4));
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[2];
        BlockPos[] ends = new BlockPos[2];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        helper.startSequence()
                .thenExecute(() -> {
                    rig.place(pilot);
                    other.place(pilot);
                })
                .thenWaitUntil(() -> {
                    rig.awaitReady();
                    other.awaitReady();
                })
                .thenExecute(() -> {
                    rig.tune();
                    other.tune();
                })
                .thenExecuteAfter(5, () -> {
                    installed[0] = rig.assemble();
                    installed[1] = other.assemble();
                    ends[0] = installed[0].inPlot(rig.origin().offset(SPOT));
                    ends[1] = installed[1].inPlot(other.origin().offset(SPOT));
                    level.setBlock(ends[0], simulated(block, Direction.UP), 3);
                    level.setBlock(ends[1], simulated(block, Direction.UP), 3);
                    if (block.equals("spring")) {
                        // A spring without a partner breaks on its first tick.
                        joint.join(level, ends[0], ends[1]);
                    }
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("own vehicle", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    if (!block.equals("spring")) {
                        expectSignal("other vehicle, not joined yet", 0,
                                PilotScene.receivedAt(installed[1], level, other.inside()));
                        joint.join(level, ends[0], ends[1]);
                    }
                })
                .thenWaitUntil(() -> expectSignal("joined vehicle", 15,
                        PilotScene.receivedAt(installed[1], level, other.inside())))
                .thenExecuteAfter(20, () -> {
                    expectSignal("joined vehicle, a second later", 15,
                            PilotScene.receivedAt(installed[1], level, other.inside()));
                    level.setBlock(ends[0], Blocks.AIR.defaultBlockState(), 3);
                })
                .thenExecuteAfter(2, () -> {
                    expectSignal("own vehicle, separated", 15,
                            PilotScene.receivedAt(installed[0], level, rig.inside()));
                    expectSignal("other vehicle, separated", 0,
                            PilotScene.receivedAt(installed[1], level, other.inside()));
                })
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    private static BlockState simulated(String block, Direction facing) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("simulated", block);
        check(BuiltInRegistries.BLOCK.containsKey(id), "no block " + id);
        BlockState state = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING)
                ? state.setValue(BlockStateProperties.FACING, facing) : state;
    }

    /** A swivel bearing at {@code pos} with a stone block on its {@code facing} side and a receiver on that. */
    private static void placePart(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, simulated("swivel_bearing", facing), 3);
        PilotScene.linkOnFloor(level, pos.relative(facing).above(), true);
    }

    private static SwivelBearingBlockEntity bearing(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SwivelBearingBlockEntity bearing) {
            return bearing;
        }
        throw new GameTestAssertException("no swivel bearing at " + pos);
    }

    /** Assembles what a swivel bearing holds, as a click on it does, and returns its sublevel. */
    private static UUID assemblePart(ServerLevel level, BlockPos pos) {
        SwivelBearingBlockEntity bearing = bearing(level, pos);
        bearing.assemble();
        check(bearing.isAssembled() && bearing.getSubLevelID() != null,
                "the swivel bearing did not assemble: " + bearing.getLastAssemblyException());
        return bearing.getSubLevelID();
    }

    private static UUID subLevelAt(ServerLevel level, BlockPos pos) {
        SubLevel subLevel = Sable.HELPER.getContaining(level, pos);
        check(subLevel != null, "no sublevel at " + pos);
        return subLevel.getUniqueId();
    }

    /** The signal of the only receiver on a sublevel. */
    private static int receivedOn(ServerLevel level, UUID subLevelId) {
        for (Set<IRedstoneLinkable> network : Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(level).values()) {
            for (IRedstoneLinkable linkable : network) {
                if (linkable instanceof LinkBehaviour link && link.isListening() && link.isAlive()) {
                    SubLevel containing = Sable.HELPER.getContaining(level, link.getLocation());
                    if (containing != null && containing.getUniqueId().equals(subLevelId)
                            && link.blockEntity instanceof RedstoneLinkBlockEntity entity) {
                        return entity.getReceivedSignal();
                    }
                }
            }
        }
        throw new GameTestAssertException("no receiver on sublevel " + subLevelId);
    }
}
