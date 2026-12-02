package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;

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
}
