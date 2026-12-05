package com.radaeli.create_rc.session;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * What a player asked to do: a request, not a session. The binding is the persistent link on the item,
 * the intent is this immutable request, and the session is the temporary state the manager keeps for it.
 *
 * @param kind     pilot or FPV
 * @param playerId the requesting player, taken from the server's own connection
 * @param rcuId    the installation the player wants to use
 * @param cameraId the camera to observe, for FPV sessions; {@code null} when not chosen yet
 */
public record UseIntent(SessionKind kind, UUID playerId, UUID rcuId, @Nullable UUID cameraId, boolean diagnostic) {
    /** An ordinary intent, opened by a player through their equipment. */
    public UseIntent(SessionKind kind, UUID playerId, UUID rcuId, @Nullable UUID cameraId) {
        this(kind, playerId, rcuId, cameraId, false);
    }

    public UseIntent {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(rcuId, "rcuId");
    }
}
