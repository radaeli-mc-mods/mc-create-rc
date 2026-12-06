package com.radaeli.create_rc.range;

/**
 * How far a remote link reaches: no extension at all, a number of blocks, or without limit. Pure, so the range
 * rules can be tested without a world, and small enough to travel to the client as one int ({@link #encode}).
 *
 * <p>Only an unlimited range crosses dimensions; a range in blocks is measured in one dimension.
 */
public final class LinkRange {
    /** No extension: only Create's own link range applies. */
    public static final LinkRange NONE = new LinkRange(Kind.NONE, 0);
    /** Reaches any distance, in any dimension. */
    public static final LinkRange UNLIMITED = new LinkRange(Kind.UNLIMITED, 0);

    private static final int ENCODED_NONE = -2;
    private static final int ENCODED_UNLIMITED = -1;

    public enum Kind { NONE, BLOCKS, UNLIMITED }

    private final Kind kind;
    private final int blocks;

    private LinkRange(Kind kind, int blocks) {
        this.kind = kind;
        this.blocks = blocks;
    }

    /** A range of {@code blocks} blocks, Euclidean. Zero or less means no extension. */
    public static LinkRange blocks(int blocks) {
        return blocks <= 0 ? NONE : new LinkRange(Kind.BLOCKS, blocks);
    }

    public Kind kind() {
        return kind;
    }

    /** The range in blocks; only meaningful for {@link Kind#BLOCKS}. */
    public int blocks() {
        return blocks;
    }

    public boolean isNone() {
        return kind == Kind.NONE;
    }

    public boolean isUnlimited() {
        return kind == Kind.UNLIMITED;
    }

    /**
     * Whether a target at {@code distance} blocks is reached. {@code sameDimension} false means the distance is
     * not defined, which only an unlimited range covers.
     */
    public boolean reaches(boolean sameDimension, double distance) {
        return switch (kind) {
            case NONE -> false;
            case UNLIMITED -> true;
            case BLOCKS -> sameDimension && distance <= blocks;
        };
    }

    /** The longer of two ranges. */
    public LinkRange max(LinkRange other) {
        if (isUnlimited() || other.isNone()) {
            return this;
        }
        if (other.isUnlimited() || isNone()) {
            return other;
        }
        return blocks >= other.blocks ? this : other;
    }

    /** One int for the network: -2 none, -1 unlimited, otherwise the blocks. */
    public int encode() {
        return switch (kind) {
            case NONE -> ENCODED_NONE;
            case UNLIMITED -> ENCODED_UNLIMITED;
            case BLOCKS -> blocks;
        };
    }

    public static LinkRange decode(int encoded) {
        if (encoded == ENCODED_UNLIMITED) {
            return UNLIMITED;
        }
        return encoded > 0 ? blocks(encoded) : NONE;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LinkRange range && range.kind == kind && range.blocks == blocks;
    }

    @Override
    public int hashCode() {
        return kind.hashCode() * 31 + blocks;
    }

    @Override
    public String toString() {
        return switch (kind) {
            case NONE -> "none";
            case UNLIMITED -> "unlimited";
            case BLOCKS -> blocks + " blocks";
        };
    }
}
