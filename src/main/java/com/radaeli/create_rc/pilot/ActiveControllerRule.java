package com.radaeli.create_rc.pilot;

/**
 * Which hand holds the controller that is in use. Pure, so it can be tested without a world.
 *
 * <p>Create decides this the same way on both sides: the main hand when it holds a Linked Controller,
 * otherwise the off hand. Its client sends the inputs and its server reads the frequencies from that same
 * item, so the pilot session must follow that choice, not whichever hand happens to be bound.
 */
public final class ActiveControllerRule {

    public enum Hand { MAIN, OFFHAND, NONE }

    private ActiveControllerRule() {
    }

    public static Hand select(boolean mainHandPairable, boolean offHandPairable) {
        if (mainHandPairable) {
            return Hand.MAIN;
        }
        return offHandPairable ? Hand.OFFHAND : Hand.NONE;
    }
}
