package com.radaeli.create_rc.labels;

import com.radaeli.create_rc.rcu.RcuName;

/** What a player writes on a Redstone Link with the Label Gun: short, on one line, and empty for none. Pure. */
public final class SignalLabel {
    public static final int MAX_LENGTH = 24;

    private SignalLabel() {
    }

    /** What is kept of {@code typed}, by the rules of an RCU's name. */
    public static String clean(String typed) {
        return RcuName.clean(typed, MAX_LENGTH);
    }
}
