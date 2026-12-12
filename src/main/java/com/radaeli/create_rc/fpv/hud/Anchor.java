package com.radaeli.create_rc.fpv.hud;

/**
 * The nine points of the screen an element of the FPV HUD can hang from: the corners, the middles of the edges and the
 * centre. Offsets are measured from the point into the screen, so an element keeps its place when the resolution or the
 * GUI scale changes.
 */
public enum Anchor {
    TOP_LEFT(0, 0),
    TOP(1, 0),
    TOP_RIGHT(2, 0),
    LEFT(0, 1),
    CENTER(1, 1),
    RIGHT(2, 1),
    BOTTOM_LEFT(0, 2),
    BOTTOM(1, 2),
    BOTTOM_RIGHT(2, 2);

    private static final Anchor[][] GRID = {
            {TOP_LEFT, TOP, TOP_RIGHT},
            {LEFT, CENTER, RIGHT},
            {BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT}};

    private final int column;
    private final int row;

    Anchor(int column, int row) {
        this.column = column;
        this.row = row;
    }

    /** 0 left, 1 centre, 2 right. */
    public int column() {
        return column;
    }

    /** 0 top, 1 middle, 2 bottom. */
    public int row() {
        return row;
    }

    /** The anchor of the screen's third that holds ({@code x}, {@code y}), in a {@code width} by {@code height} screen. */
    public static Anchor nearest(int x, int y, int width, int height) {
        return GRID[third(y, height)][third(x, width)];
    }

    private static int third(int at, int size) {
        return Math.max(0, Math.min(2, (int) (3L * at / Math.max(1, size))));
    }

    /**
     * Where a box of {@code size} starts on one axis for {@code offset} from this anchor's point: {@code place} is
     * {@link #column} or {@link #row}. A start edge and a centre count the offset rightwards or downwards, an end edge
     * counts it back into the screen.
     */
    static int start(int place, int screen, int size, int offset) {
        return switch (place) {
            case 0 -> offset;
            case 1 -> Math.floorDiv(screen - size, 2) + offset;
            default -> screen - size - offset;
        };
    }

    /** The inverse of {@link #start}: the offset that puts a box of {@code size} at {@code at}. */
    static int offset(int place, int screen, int size, int at) {
        return switch (place) {
            case 0 -> at;
            case 1 -> at - Math.floorDiv(screen - size, 2);
            default -> screen - size - at;
        };
    }
}
