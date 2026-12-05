package com.radaeli.create_rc.rcu;

import java.util.Objects;

/**
 * The last world chunk where a sublevel was seen (plan phase 4; ARQUITETURA D04). Sable's own tracking
 * pointer can be empty when a sublevel unloads before its first save, so the mod persists this fallback to
 * find an unloaded structure again.
 *
 * @param dimension the dimension's resource location, as in {@link RcuLocation}
 */
public record SublevelChunk(String dimension, int x, int z) {
    public SublevelChunk {
        Objects.requireNonNull(dimension, "dimension");
    }
}
