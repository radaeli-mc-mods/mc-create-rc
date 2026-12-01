package com.radaeli.create_rc.rcu;

import java.util.Objects;

/**
 * Where an RCU block sits: a dimension and a block position inside it. For an RCU mounted on a
 * sublevel the position is the plot position, which is what Sable uses to address the block.
 *
 * <p>The dimension is stored as its resource location string so this type stays free of game
 * classes and can be exercised by plain unit tests.
 */
public record RcuLocation(String dimension, int x, int y, int z) {
    public RcuLocation {
        Objects.requireNonNull(dimension, "dimension");
    }
}
