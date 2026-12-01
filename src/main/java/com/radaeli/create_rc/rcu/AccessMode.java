package com.radaeli.create_rc.rcu;

/** Who may use an RCU. The initial mode proposed by the PRD is {@link #PUBLIC} (section 16.1). */
public enum AccessMode {
    PUBLIC,
    PRIVATE,
    SHARED;

    /**
     * Parses a stored value. Unknown or missing values fall back to {@link #PRIVATE}, the most
     * restrictive mode, so corrupted data never grants access by accident.
     */
    public static AccessMode fromSerializedName(String name) {
        for (AccessMode mode : values()) {
            if (mode.name().equalsIgnoreCase(name)) {
                return mode;
            }
        }
        return PRIVATE;
    }
}
