package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.range.AntennaTier;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.SessionState;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlock;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlockEntity;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerInputPacket;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Fixtures for the pilot GameTests. A pilot is a fake player holding a Linked Controller bound to an RCU. The
 * controller and every receiver in these tests use the same frequency, so a press reaches the receivers that
 * the controller's own frequency and the pilot's session allow.
 */
final class PilotScene {
    /** The frequency of every controller and receiver in these tests. */
    static final Item[] FREQUENCY = {Items.STICK, Items.IRON_INGOT};

    /**
     * How far a pilot stands from its installation in the tests that hold a controller down. Create and Sable let a
     * held controller power an installation within twice the link range (256 blocks by default) on their own, so
     * a pilot further away than that measures only the router.
     */
    static final int STANDOFF = 600;

    /**
     * How far a pilot stands in the tests about loading: within Create's own range, where a pilot without FPV still
     * reaches its installation and so keeps it loaded.
     */
    static final int NEARBY = 100;

    private PilotScene() {
    }

    /** A pilot standing at {@code pos}. Fake players are not joined to the world, which GameTests cannot do. */
    static ServerPlayer pilot(ServerLevel level, BlockPos pos) {
        ServerPlayer pilot = RcuScene.placer(level);
        pilot.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return pilot;
    }

    /** A Linked Controller bound to {@code bound}, whose first button uses {@link #FREQUENCY}. */
    static ItemStack controller(@Nullable UUID bound) {
        ItemStack stack = RcuScene.controller(bound);
        stack.set(AllDataComponents.LINKED_CONTROLLER_ITEMS,
                ItemContainerContents.fromItems(List.of(new ItemStack(FREQUENCY[0]), new ItemStack(FREQUENCY[1]))));
        return stack;
    }

    /** What the client sends when the first button changes, handled by Create's own server entry point. */
    static void press(ServerPlayer pilot, boolean pressed) {
        new LinkedControllerInputPacket(List.of(0), pressed).handle(pilot);
    }

    /** Holds a bound controller and starts a pilot through the server's own start, which must open it. */
    static Session startPilot(MinecraftServer server, ServerPlayer pilot, UUID rcu) {
        RcuScene.hold(pilot, controller(rcu));
        SessionService.Outcome outcome = PilotActivity.start(server, pilot);
        check(outcome == SessionService.Outcome.OPENED, "the pilot did not start: " + outcome);
        return sessionOf(pilot);
    }

    /**
     * Connects {@code pilot} to the installation through FPV, the diagnostic way (no goggles), which is what
     * extends the controller's range. A wait step: it starts the view once the installation's camera is known and
     * passes when the view is active.
     */
    static void awaitView(MinecraftServer server, ServerPlayer pilot, UUID rcu) {
        Session view = SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(pilot.getUUID()))
                .findFirst().orElse(null);
        if (view == null) {
            SessionService.Outcome outcome = FpvService.start(server, pilot, rcu, null, true);
            check(outcome == SessionService.Outcome.OPENED, "the view did not open yet: " + outcome);
            return;
        }
        check(view.state() == SessionState.ACTIVE, "the view is " + view.state());
    }

    /** The pilot session of {@code pilot}; there must be exactly one for these tests to be meaningful. */
    static Session sessionOf(ServerPlayer pilot) {
        return SessionRegistry.pilot().sessions().stream()
                .filter(session -> session.intent().playerId().equals(pilot.getUUID()))
                .findFirst()
                .orElseThrow(() -> new GameTestAssertException("no pilot session for this player"));
    }

    /** A redstone link placed the way a player places one, with the behaviour Create attaches on load. */
    static void link(ServerLevel level, BlockPos pos, boolean receiver) {
        level.setBlock(pos, AllBlocks.REDSTONE_LINK.getDefaultState()
                .setValue(RedstoneLinkBlock.RECEIVER, receiver)
                .setValue(RedstoneLinkBlock.FACING, Direction.UP), 3);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Transmitter", !receiver);
        level.getBlockEntity(pos).loadWithComponents(tag, level.registryAccess());
    }

    /** A redstone link standing on a stone block of its own. */
    static void linkOnFloor(ServerLevel level, BlockPos pos, boolean receiver) {
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        link(level, pos, receiver);
    }

    static void awaitLink(ServerLevel level, BlockPos pos) {
        check(BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE) != null,
                "waiting for the link behaviour at " + pos);
    }

    static void tune(ServerLevel level, BlockPos pos) {
        LinkBehaviour behaviour = BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE);
        check(behaviour != null, "no link behaviour at " + pos);
        behaviour.setFrequency(true, new ItemStack(FREQUENCY[0]));
        behaviour.setFrequency(false, new ItemStack(FREQUENCY[1]));
    }

    /** The signal a receiver currently holds, read at a position in the world. */
    static int received(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RedstoneLinkBlockEntity link) {
            return link.getReceivedSignal();
        }
        throw new GameTestAssertException("no redstone link at " + pos);
    }

    /** The signal of a receiver that was at {@code worldPos} before its sublevel moved. */
    static int receivedAt(RcuScene.Vehicle vehicle, ServerLevel level, BlockPos worldPos) {
        return received(level, vehicle.inPlot(worldPos));
    }


    static void expectSignal(String what, int expected, int actual) {
        check(expected == actual, what + ": expected " + expected + " but was " + actual);
    }

    /**
     * The world before a pilot test: a 3x3 floor, the RCU on top of it, a receiver and an FPV camera that will
     * ride in the sublevel, and a receiver that stays in the world. {@code origin} is the centre of the floor.
     */
    static final class Rig {
        private final ServerLevel level;
        private final BlockPos origin;
        private final BlockPos inside;
        private final BlockPos outside;
        private final BlockPos camera;
        /** The tier of the antenna the RCU is placed with; the aether antenna (unlimited) unless a test says so. */
        private int antennaTier = AntennaTier.AETHER.level();
        /** Whether the RCU is placed with a GPS module too. */
        private boolean gps;
        /** The RCU's identity, read once it is ready. It stays the same when the sublevel moves. */
        @Nullable
        private UUID rcu;

        private Rig(ServerLevel level, BlockPos origin) {
            this.level = level;
            this.origin = origin;
            this.inside = origin.offset(1, 1, 0);
            this.outside = origin.offset(3, 1, 0);
            this.camera = origin.offset(0, 1, 1);
        }

        static Rig at(ServerLevel level, BlockPos origin) {
            return new Rig(level, origin);
        }

        /** Places the RCU with the antenna of {@code tier} (1 to 4), or none for 0. */
        Rig withAntenna(int tier) {
            this.antennaTier = tier;
            return this;
        }

        Rig withGps() {
            this.gps = true;
            return this;
        }

        BlockPos origin() {
            return origin;
        }

        BlockPos inside() {
            return inside;
        }

        BlockPos outside() {
            return outside;
        }

        BlockPos rcuPos() {
            return origin.above();
        }

        /** Valid after {@link #awaitReady}: the world position of the RCU is empty once its sublevel has moved. */
        UUID rcuId() {
            check(rcu != null, "the RCU of this rig has no identity yet");
            return rcu;
        }

        void place(ServerPlayer owner) {
            RcuScene.force(level, origin, 2);
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    level.setBlock(origin.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 3);
                }
            }
            RemoteControlUnitBlockEntity unit = RcuScene.placeBareUnit(level, rcuPos(), owner);
            installAntenna(unit, antennaTier);
            if (gps) {
                unit.upgrades().setItem(UpgradeType.GPS.slot(), new ItemStack(ModContent.GPS_MODULE.get()));
            }
            link(level, inside, true);
            linkOnFloor(level, outside, true);
            level.setBlock(camera, ModContent.FPV_CAMERA.get().defaultBlockState()
                    .setValue(FpvCameraBlock.FACING, Direction.NORTH), 3);
        }

        void awaitReady() {
            if (rcu == null) {
                rcu = RcuScene.unitId(level, rcuPos());
            }
            check(rcu != null, "identity not assigned yet");
            awaitLink(level, inside);
            awaitLink(level, outside);
        }

        void tune() {
            PilotScene.tune(level, inside);
            PilotScene.tune(level, outside);
        }

        RcuScene.Vehicle assemble() {
            return RcuScene.assembleWith(level, origin, List.of(inside, camera));
        }
    }

    /** Puts the antenna of {@code tier} in the unit's slot, or empties it for 0. */
    static void installAntenna(RemoteControlUnitBlockEntity unit, int tier) {
        AntennaTier found = AntennaTier.ofLevel(tier);
        Item item = found == null ? null : switch (found) {
            case COPPER -> ModContent.COPPER_ANTENNA.get();
            case BRASS -> ModContent.BRASS_ANTENNA.get();
            case DISH -> ModContent.DISH_ANTENNA.get();
            case AETHER -> ModContent.AETHER_ANTENNA.get();
        };
        unit.upgrades().setItem(UpgradeType.ANTENNA.slot(), item == null ? ItemStack.EMPTY : new ItemStack(item));
    }

    /**
     * Adds the steps that build a rig: place it, wait for its identity and links, tune it, and assemble it five
     * ticks later. {@code assembled} receives the sublevel once it exists.
     */
    static GameTestSequence build(GameTestSequence sequence, Rig rig, ServerPlayer owner,
                                  Consumer<RcuScene.Vehicle> assembled) {
        return sequence
                .thenExecute(() -> rig.place(owner))
                .thenWaitUntil(rig::awaitReady)
                .thenExecute(rig::tune)
                .thenExecuteAfter(5, () -> assembled.accept(rig.assemble()));
    }

    /**
     * Buttons held down. Create's client repeats a held press every five ticks, and each pilot repeats it on
     * its own phase, so two pilots never send in the same tick.
     */
    static final class Holding {
        private final Map<ServerPlayer, Integer> phases = new LinkedHashMap<>();
        @Nullable
        private MinecraftServer heartbeats;

        /**
         * Also sends the heartbeats a real client sends while a controller is active, for tests that wait for
         * something longer than the activity timeout. Off by default: the timeout test relies on their absence.
         */
        Holding withHeartbeats(MinecraftServer server) {
            this.heartbeats = server;
            return this;
        }

        void start(ServerPlayer pilot, int phase) {
            phases.put(pilot, phase);
            press(pilot, true);
        }

        void release(ServerPlayer pilot) {
            phases.remove(pilot);
            press(pilot, false);
        }

        void clear() {
            phases.clear();
        }

        void tick(long tick) {
            phases.forEach((pilot, phase) -> {
                if (tick % 5 == phase) {
                    press(pilot, true);
                }
                if (heartbeats != null && tick % 10 == phase) {
                    PilotActivity.heartbeat(heartbeats, pilot);
                    FpvService.heartbeat(heartbeats, pilot);
                }
            });
        }
    }
}
