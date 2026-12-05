package com.radaeli.create_rc.fpv.camera;

/** The decision of a link attempt (Shift + right-click with a bound item), free of game types. */
public final class CameraLinkRules {
    public enum Outcome {
        LINKED, UNBOUND_ITEM, UNKNOWN_RCU, DENIED, CAMERA_ON_SUBLEVEL, RCU_NOT_STATIC, OTHER_DIMENSION, TOO_FAR
    }

    private CameraLinkRules() {
    }

    /**
     * @param bound      the item carries an RCU binding
     * @param known      the bound RCU is in the index
     * @param allowed    the player may use that RCU
     * @param cameraOnSublevel the camera itself sits on a sublevel
     * @param rcuStatic  the RCU is a static installation
     */
    public static Outcome decide(boolean bound, boolean known, boolean allowed, boolean cameraOnSublevel,
                                 boolean rcuStatic, boolean sameDimension, boolean inRange) {
        if (!bound) {
            return Outcome.UNBOUND_ITEM;
        }
        if (!known) {
            return Outcome.UNKNOWN_RCU;
        }
        if (!allowed) {
            return Outcome.DENIED;
        }
        if (cameraOnSublevel) {
            return Outcome.CAMERA_ON_SUBLEVEL;
        }
        if (!rcuStatic) {
            return Outcome.RCU_NOT_STATIC;
        }
        if (!sameDimension) {
            return Outcome.OTHER_DIMENSION;
        }
        return inRange ? Outcome.LINKED : Outcome.TOO_FAR;
    }
}
