package com.radaeli.create_rc.fpv;

import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.SessionState;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FpvSignalTest {
    private static FpvSignal of(SessionState state) {
        return FpvSignal.of(state, Optional.empty(), Optional.empty());
    }

    private static FpvSignal interrupted(InterruptCause cause) {
        return FpvSignal.of(SessionState.INTERRUPTED, Optional.of(cause), Optional.empty());
    }

    private static FpvSignal closed(CloseReason reason) {
        return FpvSignal.of(SessionState.CLOSED, Optional.empty(), Optional.of(reason));
    }

    @Test
    void openStatesMapToTheirHudStates() {
        assertEquals(FpvSignal.CONNECTING, of(SessionState.CONNECTING));
        assertEquals(FpvSignal.LOADING, of(SessionState.LOADING));
        assertEquals(FpvSignal.CONNECTED, of(SessionState.ACTIVE));
        assertEquals(FpvSignal.RECONNECTING, of(SessionState.RECONNECTING));
    }

    @Test
    void aMissingCameraGivesTheViewBackWhileOtherInterruptionsWaitBehindTheSignalScreen() {
        FpvSignal camera = interrupted(InterruptCause.CAMERA_UNAVAILABLE);
        assertEquals(FpvSignal.CAMERA_UNAVAILABLE, camera);
        assertFalse(camera.coversView(), "PRD 15.3: with no camera the original perspective comes back");
        for (InterruptCause cause : new InterruptCause[]{InterruptCause.DESTINATION_UNLOADED,
                InterruptCause.DIMENSION_CHANGED, InterruptCause.TRACKING_LOST}) {
            assertEquals(FpvSignal.RECONNECTING, interrupted(cause));
        }
        assertTrue(FpvSignal.RECONNECTING.coversView());
    }

    @Test
    void aViewOutOfRangeShowsStaticOverTheView() {
        assertEquals(FpvSignal.SIGNAL_LOST, interrupted(InterruptCause.OUT_OF_RANGE));
        assertTrue(FpvSignal.SIGNAL_LOST.coversView());
        assertFalse(FpvSignal.SIGNAL_LOST.terminal(), "the session is still there, waiting for the link");
    }

    @Test
    void onlyWaitingStatesCoverTheView() {
        assertTrue(FpvSignal.CONNECTING.coversView());
        assertTrue(FpvSignal.LOADING.coversView());
        assertFalse(FpvSignal.CONNECTED.coversView(), "a live image is never covered");
        assertFalse(FpvSignal.CONNECTION_LOST.coversView());
        assertFalse(FpvSignal.ENDED.coversView());
    }

    @Test
    void failuresEndAsConnectionLostAndEverythingElseSimplyEnds() {
        assertEquals(FpvSignal.CONNECTION_LOST, closed(CloseReason.TIMEOUT));
        assertEquals(FpvSignal.CONNECTION_LOST, closed(CloseReason.DESTINATION_LOST));
        for (CloseReason reason : CloseReason.values()) {
            FpvSignal signal = closed(reason);
            assertTrue(signal.terminal(), reason + " must end the HUD session");
            if (reason != CloseReason.TIMEOUT && reason != CloseReason.DESTINATION_LOST) {
                assertEquals(FpvSignal.ENDED, signal, reason.name());
            }
        }
        assertEquals(FpvSignal.ENDED, of(SessionState.CLOSED));
    }

    @Test
    void idsRoundTripAndUnknownIdsEnd() {
        for (FpvSignal signal : FpvSignal.values()) {
            assertEquals(signal, FpvSignal.byId(signal.ordinal()));
        }
        assertEquals(FpvSignal.ENDED, FpvSignal.byId(-1));
        assertEquals(FpvSignal.ENDED, FpvSignal.byId(99));
    }
}
