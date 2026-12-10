package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.level.block.Rotation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/** Fixtures for the lifecycle GameTests: structure changes through Sable's own primitives, and session probes. */
final class LifecycleScene {
    private LifecycleScene() {
    }

    /** Clears the fixture, the sessions, every loading request and the configuration overrides. */
    static void reset(MinecraftServer server) {
        RcuScene.releaseAll();
        LoadingConfig.clearOverrides();
        LoadingService.onServerStopping(server);
    }

    /** What the client of each player sends while it has a controller switched on or a view open. */
    static void heartbeats(MinecraftServer server, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            PilotActivity.heartbeat(server, player);
            FpvService.heartbeat(server, player);
        }
    }

    /** The blocks of a {@link PilotScene.Rig} before it was assembled: floor, RCU, receiver and camera. */
    static List<BlockPos> rigBlocks(PilotScene.Rig rig) {
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                blocks.add(rig.origin().offset(x, 0, z));
            }
        }
        // The camera before what stands on the floor beside it, so that no block loses its support on the way.
        blocks.add(rig.origin().offset(0, 1, 1));
        blocks.add(rig.rcuPos());
        blocks.add(rig.inside());
        return blocks;
    }

    /**
     * Moves {@code blocks} with the primitive Sable uses to assemble, disassemble and merge, so that the block at
     * {@code from} ends up at {@code to}.
     */
    static void move(ServerLevel level, List<BlockPos> blocks, BlockPos from, BlockPos to) {
        try {
            SubLevelAssemblyHelper.moveBlocks(level, new AssemblyTransform(from, to, 0, Rotation.NONE, level), blocks);
        } catch (RuntimeException error) {
            throw new GameTestAssertException("Sable move failed: " + error);
        }
    }

    /** Disassembles a rig back to where it was built. */
    static void disassemble(ServerLevel level, PilotScene.Rig rig, RcuScene.Vehicle vehicle) {
        move(level, rigBlocks(rig).stream().map(vehicle::inPlot).toList(), vehicle.inPlot(rig.origin()), rig.origin());
    }

    /** Assembles exactly {@code blocks} around {@code anchor} and holds the sublevel loaded for the test. */
    static ServerSubLevel assemble(ServerLevel level, BlockPos anchor, List<BlockPos> blocks) {
        BoundingBox3i bounds = new BoundingBox3i(
                blocks.stream().mapToInt(BlockPos::getX).min().orElseThrow(),
                blocks.stream().mapToInt(BlockPos::getY).min().orElseThrow(),
                blocks.stream().mapToInt(BlockPos::getZ).min().orElseThrow(),
                blocks.stream().mapToInt(BlockPos::getX).max().orElseThrow(),
                blocks.stream().mapToInt(BlockPos::getY).max().orElseThrow(),
                blocks.stream().mapToInt(BlockPos::getZ).max().orElseThrow());
        ServerSubLevel subLevel = SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, bounds);
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        container.addForceLoadTicket(subLevel, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE);
        return subLevel;
    }

    static RcuEntry entry(MinecraftServer server, UUID rcu) {
        return RcuRegistry.indexOf(server).find(rcu)
                .orElseThrow(() -> new GameTestAssertException("RCU " + rcu + " is not indexed"));
    }

    /** Waits until the installation of {@code rcu} is indexed on a sublevel, ready, and its camera is back. */
    static void awaitInstalled(MinecraftServer server, UUID rcu) {
        RcuEntry entry = RcuRegistry.indexOf(server).find(rcu).orElse(null);
        check(entry != null && entry.sublevelId() != null, "the installation is not on a sublevel yet");
        check(RcuRegistry.isReady(server, entry), "the installation is not ready yet");
        check(!CameraRegistry.camerasOf(server, entry).isEmpty(), "the camera has not followed yet");
    }

    /** Opens the diagnostic view of {@code rcu}, which is also what extends a pilot's range to it. */
    static Session view(MinecraftServer server, ServerPlayer player, UUID rcu) {
        SessionService.Outcome outcome = FpvService.start(server, player, rcu, null, true);
        check(outcome == SessionService.Outcome.OPENED, "the view did not open: " + outcome);
        return SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst()
                .orElseThrow(() -> new GameTestAssertException("no FPV session for this player"));
    }

    static void expectClosed(String what, Session session, CloseReason reason) {
        check(session.closeReason().orElse(null) == reason,
                what + " is " + session.state() + " " + session.closeReason().orElse(null) + ", expected " + reason);
    }
}
