package com.radaeli.create_rc.rcu;

import java.util.List;

/**
 * Where things sit on the RCU's screen, relative to the panel: the menu places its slots with it and the screen its
 * rows, so neither can drift from the other. Pure; {@code RcuScreenLayoutTest} holds the pieces apart and inside the
 * smallest window the game gives (320 x 240).
 */
public final class RcuScreenLayout {
    public static final int WIDTH = 200;
    public static final int HEIGHT = 204;
    public static final int PAD = 8;
    public static final int CONTENT_WIDTH = WIDTH - 2 * PAD;
    /** Item positions; the frame is one pixel around them. */
    public static final int UPGRADE_X = PAD + 1;
    public static final int UPGRADE_Y = 25;
    public static final int UPGRADE_STEP = 24;
    /** The upgrade slots there is room for; one per {@link UpgradeType}. */
    public static final int UPGRADES = 2;
    public static final int UPGRADE_TEXT_X = UPGRADE_X + 22;
    public static final int ROW_HEIGHT = 16;
    public static final int FIRST_RULE_Y = 71;
    public static final int ACCESS_Y = 75;
    public static final int OUTPUT_Y = 93;
    public static final int SECOND_RULE_Y = 113;
    public static final int INVENTORY_X = (WIDTH - 9 * 18) / 2 + 1;
    public static final int INVENTORY_Y = 120;
    public static final int HOTBAR_Y = 179;

    /** The players plate, to the left of the panel; the right stays free for JEI. */
    public static final int PLATE_WIDTH = 110;
    public static final int PLATE_GAP = 4;

    private RcuScreenLayout() {
    }

    /** One piece of the panel: x, y, width and height, frames included. */
    public record Area(String name, int x, int y, int width, int height) {
        public boolean overlaps(Area other) {
            return x < other.x + other.width && other.x < x + width && y < other.y + other.height && other.y < y + height;
        }
    }

    public static int upgradeY(int slot) {
        return UPGRADE_Y + slot * UPGRADE_STEP;
    }

    /** Every piece of the panel below its title. */
    public static List<Area> areas() {
        return List.of(
                new Area("antenna slot", UPGRADE_X - 1, upgradeY(0) - 1, 18, 18),
                new Area("antenna text", UPGRADE_TEXT_X, upgradeY(0) - 1, WIDTH - PAD - UPGRADE_TEXT_X, 19),
                new Area("GPS slot", UPGRADE_X - 1, upgradeY(1) - 1, 18, 18),
                new Area("GPS text", UPGRADE_TEXT_X, upgradeY(1) - 1, WIDTH - PAD - UPGRADE_TEXT_X, 19),
                new Area("first rule", PAD, FIRST_RULE_Y, CONTENT_WIDTH, 1),
                new Area("access", PAD, ACCESS_Y, CONTENT_WIDTH, ROW_HEIGHT),
                new Area("output", PAD, OUTPUT_Y, CONTENT_WIDTH, ROW_HEIGHT),
                new Area("second rule", PAD, SECOND_RULE_Y, CONTENT_WIDTH, 1),
                new Area("inventory", INVENTORY_X - 1, INVENTORY_Y - 1, 9 * 18, 3 * 18),
                new Area("hotbar", INVENTORY_X - 1, HOTBAR_Y - 1, 9 * 18, 18));
    }

    /** The panel's left edge in a window {@code width} wide: centred, or moved right so that the players plate fits. */
    public static int left(int width, boolean plate) {
        int centred = (width - WIDTH) / 2;
        return plate ? Math.max(centred, PLATE_WIDTH + 2 * PLATE_GAP) : centred;
    }
}
