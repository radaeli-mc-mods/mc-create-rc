package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/** The redstone output of an RCU block, read from the live pilot sessions of its identity. */
public final class PilotOutput {
    private PilotOutput() {
    }

    /** Full power while at least one pilot of the RCU at {@code pos} is active; zero otherwise, and always zero on the client. */
    public static int strength(BlockGetter level, BlockPos pos) {
        if (!(level instanceof ServerLevel)) {
            return 0;
        }
        if (!(level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit)) {
            return 0;
        }
        UUID rcuId = unit.rcuId();
        if (rcuId == null) {
            return 0;
        }
        boolean piloted = SessionRegistry.pilot().anyMatch(
                session -> session.state() == SessionState.ACTIVE && rcuId.equals(session.intent().rcuId()));
        return PilotOutputRule.strengthFor(piloted);
    }

    /** Whether the block at {@code pos} is an RCU still showing an output that no longer matches its pilots. */
    public static boolean isStale(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(RemoteControlUnitBlock.POWERED)
                && state.getValue(RemoteControlUnitBlock.POWERED) != strength(level, pos) > 0;
    }

    /** Brings the block at {@code pos}, if it is an RCU, and its neighbours up to date with the output. */
    public static void refresh(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(RemoteControlUnitBlock.POWERED)) {
            return;
        }
        if (isStale(level, pos)) {
            level.setBlock(pos, state.setValue(RemoteControlUnitBlock.POWERED, strength(level, pos) > 0),
                    Block.UPDATE_ALL);
        } else {
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }
}
