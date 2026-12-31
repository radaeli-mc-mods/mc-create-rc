package com.radaeli.create_rc.gametest;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** Development-only entry point that registers the RCU GameTests. Never shipped in the mod JAR. */
@Mod(RcuGameTestMod.MOD_ID)
public final class RcuGameTestMod {
    public static final String MOD_ID = "create_rc_gametest";

    public RcuGameTestMod(IEventBus modBus) {
        modBus.addListener((RegisterGameTestsEvent event) -> {
            event.register(RcuIdentityTests.class);
            event.register(RcuPairingTests.class);
            event.register(RcuAccessCommandTests.class);
            event.register(RcuSessionTests.class);
            event.register(PilotRoutingTests.class);
            event.register(PilotReachTests.class);
            event.register(ConnectedStructureTests.class);
            event.register(PilotActivationTests.class);
            event.register(PilotLifecycleTests.class);
            event.register(PilotRedstoneTests.class);
            event.register(LoadingTests.class);
            event.register(CameraTests.class);
            event.register(FpvTests.class);
            event.register(FpvCameraSwitchTests.class);
            event.register(GogglesTests.class);
            event.register(GogglesSessionTests.class);
            event.register(StructureChangeTests.class);
            event.register(SessionRecoveryTests.class);
            event.register(TransmitterTests.class);
            event.register(AntennaRangeTests.class);
            event.register(SignalRangeTests.class);
            event.register(RcuUpgradeTests.class);
        event.register(GpsTests.class);
            event.register(TransmitterControlTests.class);
            event.register(TransmitterUpgradeTests.class);
            event.register(TransmitterLearnTests.class);
            event.register(LabelTests.class);
            event.register(RecipeTests.class);
            event.register(BlockTests.class);
        });
    }
}
