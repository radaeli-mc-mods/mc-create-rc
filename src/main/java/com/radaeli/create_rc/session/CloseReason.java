package com.radaeli.create_rc.session;

/**
 * Why a session ended. Closing is final: none of these reasons leads to an automatic reconnection (PRD 14.3).
 */
public enum CloseReason {
    /** The player deactivated the session. */
    VOLUNTARY,
    /** The controller or goggles were removed from the player. */
    EQUIPMENT_REMOVED,
    /** The player changed the held item. */
    ITEM_CHANGED,
    DEATH,
    LOGOUT,
    /** The RCU was destroyed, or its identity was invalidated. */
    RCU_DESTROYED,
    /** The player is no longer authorised to use the RCU. */
    ACCESS_REVOKED,
    /** The installation is in a territory (a claim) where the player may not use it, or entered one. */
    PROTECTED_AREA,
    /** Connection, loading or reconnection did not complete in time. */
    TIMEOUT,
    /** The destination sublevel was destroyed, or could not be found or loaded (phase 4). */
    DESTINATION_LOST,
    /** The structure was disassembled: a static installation cannot be piloted (D05). */
    DISASSEMBLED,
    SERVER_STOPPING
}
