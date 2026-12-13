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
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The redstone output of an RCU block, read from the live pilot sessions of its identity. The block's
 * {@link RemoteControlUnitBlock#POWERED} state shows whether it is piloted, which lights it, whatever the output; the
 * signal itself also needs the output turned on ({@link RemoteControlUnitBlockEntity#redstoneOutput()}).
 */
public final class PilotOutput {
    private PilotOutput() {
    }

    /**
     * Full power while at least one pilot of the RCU at {@code pos} is active and its output is on; zero otherwise,
     * and always zero on the client.
     */
    public static int strength(BlockGetter level, BlockPos pos) {
        RemoteControlUnitBlockEntity unit = unitAt(level, pos);
        return unit == null ? 0 : PilotOutputRule.strengthFor(piloted(unit), unit.redstoneOutput());
    }

    /** Whether the RCU at {@code pos} has an active pilot; false on the client. */
    public static boolean piloted(BlockGetter level, BlockPos pos) {
        RemoteControlUnitBlockEntity unit = unitAt(level, pos);
        return unit != null && piloted(unit);
    }

    @Nullable
    private static RemoteControlUnitBlockEntity unitAt(BlockGetter level, BlockPos pos) {
        if (!(level instanceof ServerLevel)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit ? unit : null;
    }

    private static boolean piloted(RemoteControlUnitBlockEntity unit) {
        UUID rcuId = unit.rcuId();
        return rcuId != null && SessionRegistry.pilot().anyMatch(
                session -> session.state() == SessionState.ACTIVE && rcuId.equals(session.intent().rcuId()));
    }

    /** Whether the block at {@code pos} is an RCU whose powered state no longer matches its pilots. */
    public static boolean isStale(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(RemoteControlUnitBlock.POWERED)
                && state.getValue(RemoteControlUnitBlock.POWERED) != piloted(level, pos);
    }

    /**
     * Brings the block at {@code pos}, if it is an RCU, and its neighbours up to date with its pilots and its output:
     * after a session change, or after the output was turned on or off.
     */
    public static void refresh(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(RemoteControlUnitBlock.POWERED)) {
            return;
        }
        if (isStale(level, pos)) {
            level.setBlock(pos, state.setValue(RemoteControlUnitBlock.POWERED, piloted(level, pos)), Block.UPDATE_ALL);
        } else {
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }
}
