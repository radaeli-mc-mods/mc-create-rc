package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;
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
        return pilotOf(unit) != null;
    }

    /** The player piloting through {@code unit}, the first to connect when there are several; null without one. */
    @Nullable
    private static UUID pilotOf(RemoteControlUnitBlockEntity unit) {
        UUID rcuId = unit.rcuId();
        return rcuId == null ? null : SessionRegistry.pilot().sessions().stream()
                .filter(session -> session.state() == SessionState.ACTIVE && rcuId.equals(session.intent().rcuId()))
                .min(Comparator.comparingLong(Session::stateSince))
                .map(session -> session.intent().playerId()).orElse(null);
    }

    /** Whether the block at {@code pos} is an RCU that no longer shows who pilots it. */
    public static boolean isStale(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        RemoteControlUnitBlockEntity unit = unitAt(level, pos);
        UUID pilot = unit == null ? null : pilotOf(unit);
        return state.hasProperty(RemoteControlUnitBlock.POWERED)
                && (state.getValue(RemoteControlUnitBlock.POWERED) != (pilot != null)
                || unit != null && !Objects.equals(unit.pilot(), pilot));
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
        RemoteControlUnitBlockEntity unit = unitAt(level, pos);
        UUID pilot = unit == null ? null : pilotOf(unit);
        boolean changedHands = unit != null && !Objects.equals(unit.pilot(), pilot);
        if (changedHands) {
            unit.setPilot(pilot);
        }
        if (state.getValue(RemoteControlUnitBlock.POWERED) != (pilot != null)) {
            // The block's change takes the pilot along to the clients.
            level.setBlock(pos, state.setValue(RemoteControlUnitBlock.POWERED, pilot != null), Block.UPDATE_ALL);
            return;
        }
        if (changedHands) {
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
        level.updateNeighborsAt(pos, state.getBlock());
    }
}
