package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.SchematicOutline;
import com.radaeli.create_rc.transmitter.TransmitterSchematic;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Optional;

/**
 * Draws a {@link TransmitterSchematic} flat on the screen, one model pixel to {@code scale} GUI pixels, and finds the
 * slot under the pointer. What each control shows comes from a {@link Look}: lit in redstone red while held, a cobalt
 * mark when it has a frequency pair, a copper rim under the pointer, the input mapped to it written on it. The choosing screen draws it with the bindings
 * ({@link #draw}); the FPV HUD draws it as line art with the live input ({@link #drawOutline}). Client only.
 */
public final class SchematicPainter {
    /** How each control looks this frame. */
    public interface Look {
        /** How far the control of {@code slotRef} is held, 0..1. */
        default float lit(String slotRef) {
            return 0F;
        }

        /** Whether it has a frequency pair. */
        default boolean bound(String slotRef) {
            return false;
        }

        /** Whether the pointer is on it. */
        default boolean hovered(String slotRef) {
            return false;
        }

        /** The few characters written on it, the input that drives it; empty for none. */
        default String label(String slotRef) {
            return "";
        }
    }

    private static final int OUTLINE = 0xFF0B0D10;
    private static final int BODY = 0xFF353A44;
    private static final int BODY_TOP = 0xFF424854;
    private static final int CHEEK = 0xFF9A5038;
    private static final int PLATE = 0xFF262A31;
    private static final int METAL = 0xFF6B717C;
    private static final int STICK = 0xFF1B1E24;
    private static final int KEY = 0xFF8A93A2;
    private static final int SWITCH = 0xFFB5A796;
    private static final int TRIGGER = 0xFF5C6370;
    private static final int KEYPAD_KEY = 0xFF5A606B;
    private static final int STICK_ZONE = 0x40FFFFFF;
    private static final int LABEL_DARK = 0xFF0E1013;
    private static final int LABEL_LIGHT = 0xFFFFFFFF;
    private static final int LIT = 0xFFE05252;
    private static final int HOVER = 0xFFE0895A;

    private SchematicPainter() {
    }

    /** The scale that fits the tier's drawing in {@code maxWidth} GUI pixels, even so half pixels land on whole ones. */
    public static int fitScale(TransmitterTier tier, int maxWidth) {
        return fitScale(TransmitterSchematic.of(tier), maxWidth, Integer.MAX_VALUE, 14);
    }

    /** The largest even scale up to {@code maxScale} at which the drawing fits in the area, at least 2. */
    public static int fitScale(TransmitterSchematic schematic, int maxWidth, int maxHeight, int maxScale) {
        TransmitterSchematic.Rect bounds = schematic.boundsWithoutMasts();
        int scale = (int) Math.floor(Math.min(maxWidth / bounds.width(), maxHeight / bounds.height()));
        scale -= scale % 2;
        return Math.max(2, Math.min(maxScale, scale));
    }

    public static int width(TransmitterSchematic schematic, int scale) {
        return Math.round(schematic.boundsWithoutMasts().width() * scale);
    }

    public static int height(TransmitterSchematic schematic, int scale) {
        return Math.round(schematic.boundsWithoutMasts().height() * scale);
    }

    /** The slot at GUI point ({@code mouseX}, {@code mouseY}) of a drawing whose top left corner is at ({@code left}, {@code top}). */
    public static Optional<String> slotAt(TransmitterSchematic schematic, int left, int top, int scale, double mouseX,
                                          double mouseY) {
        TransmitterSchematic.Rect bounds = schematic.boundsWithoutMasts();
        float x = (float) ((mouseX - left) / scale) + bounds.x1();
        float z = (float) ((mouseY - top) / scale) + bounds.z1();
        return schematic.slotAt(x, z);
    }

    public static void draw(GuiGraphics graphics, TransmitterSchematic schematic, int left, int top, int scale, Look look) {
        TransmitterSchematic.Rect bounds = schematic.boundsWithoutMasts();
        for (TransmitterSchematic.Part part : schematic.parts()) {
            int[] box = box(part.rect(), bounds, left, top, scale);
            switch (part.kind()) {
                case MAST -> {
                    // Only the line art of the HUD draws the stowed masts.
                }
                case PAD -> fill(graphics, box, KEY);
                case ANTENNA -> {
                    int color = schematic.tier() == TransmitterTier.BASIC ? CHEEK : METAL;
                    fill(graphics, box, OUTLINE);
                    fill(graphics, inset(box, 1), color);
                }
                case KEYPAD_PLATE -> {
                    fill(graphics, box, OUTLINE);
                    fill(graphics, inset(box, 1), PLATE);
                }
                case BODY -> {
                    fill(graphics, grow(box, 1), OUTLINE);
                    fill(graphics, box, BODY);
                    graphics.fill(box[0], box[1], box[2], box[1] + Math.max(1, scale / 4), BODY_TOP);
                }
                case CHEEK -> {
                    fill(graphics, grow(box, 1), OUTLINE);
                    fill(graphics, box, CHEEK);
                }
                case STICK -> {
                    // A round cap: the square with its corners cut.
                    int cut = Math.max(1, scale / 2);
                    graphics.fill(box[0] + cut, box[1] - 1, box[2] - cut, box[3] + 1, OUTLINE);
                    graphics.fill(box[0] - 1, box[1] + cut, box[2] + 1, box[3] - cut, OUTLINE);
                    graphics.fill(box[0] + cut, box[1], box[2] - cut, box[3], STICK);
                    graphics.fill(box[0], box[1] + cut, box[2], box[3] - cut, STICK);
                }
                default -> fill(graphics, box, BODY);
            }
        }
        for (TransmitterSchematic.Zone zone : schematic.zones()) {
            drawZone(graphics, zone, box(zone.rect(), bounds, left, top, scale), scale, look);
        }
    }

    /** Sub-pixels of a line: the drawing is made at twice the pixels it takes on the screen. */
    private static final int LINE = 2;
    private static final int LINE_COLOR = 0xFFFFFFFF;
    private static final int LINE_LIT = 0xFF4DFF7A;
    private static final int LINE_SHADOW = 0xA0000000;
    /** Room around the drawing for the lines on its edge and the shadow, in sub-pixels. */
    private static final int OUTLINE_MARGIN = LINE * 2;

    /** The outline drawing's width in GUI pixels: its bounds at {@code scale} sub-pixels per model pixel, halved. */
    public static int outlineWidth(TransmitterSchematic schematic, int scale) {
        return (Math.round(schematic.bounds().width() * scale) + OUTLINE_MARGIN * 2 + 1) / 2;
    }

    public static int outlineHeight(TransmitterSchematic schematic, int scale) {
        return (Math.round(schematic.bounds().height() * scale) + OUTLINE_MARGIN * 2 + 1) / 2;
    }

    /**
     * Draws the schematic as line art for the FPV HUD: white outlines and nothing else, a control's turning green
     * (the highlight) while {@code look} has it held, a stick's stem moving in its cap as far as its axes are, over a dark offset copy so the lines read on any view. The
     * drawing is made at twice the pixels of the screen, {@code scale} of them to a model pixel, so a line is one GUI
     * pixel and a model pixel is {@code scale / 2} of them: a scale of 7 is 3.5 GUI pixels to a model pixel.
     */
    public static void drawOutline(GuiGraphics graphics, TransmitterSchematic schematic, int left, int top, int scale,
                                   Look look) {
        TransmitterSchematic.Rect bounds = schematic.bounds();
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 0F);
        graphics.pose().scale(0.5F, 0.5F, 1F);
        List<SchematicOutline.Stroke> strokes = SchematicOutline.of(schematic);
        for (int pass = 0; pass < 3; pass++) {
            for (SchematicOutline.Stroke stroke : strokes) {
                boolean lit = stroke.slotRef() != null && look.lit(stroke.slotRef()) > 0.5F;
                int dx = 0;
                int dz = 0;
                SchematicOutline.Stick stick = stroke.stick();
                if (stick != null) {
                    float[] offset = stick.offset(look::lit);
                    dx = Math.round(offset[0] * scale);
                    dz = Math.round(offset[1] * scale);
                    lit = dx != 0 || dz != 0 || stick.click() != null && look.lit(stick.click()) > 0.5F;
                }
                if (!lit && !stroke.idle()) {
                    continue;
                }
                // Pass 0 is the shadow of every line shown, pass 1 the white ones, pass 2 the lit ones.
                if ((pass == 1 && lit) || (pass == 2 && !lit)) {
                    continue;
                }
                int shadow = pass == 0 ? LINE : 0;
                int offsetX = dx + shadow;
                int offsetY = dz + shadow;
                int color = pass == 0 ? LINE_SHADOW : pass == 1 ? LINE_COLOR : LINE_LIT;
                for (SchematicOutline.Seg seg : stroke.segments()) {
                    SchematicOutline.raster(seg, bounds, OUTLINE_MARGIN, scale, LINE, (x1, y1, x2, y2) ->
                            graphics.fill(x1 + offsetX, y1 + offsetY, x2 + offsetX, y2 + offsetY, color));
                }
            }
        }
        graphics.pose().popPose();
    }

    private static void drawZone(GuiGraphics graphics, TransmitterSchematic.Zone zone, int[] box, int scale, Look look) {
        String ref = zone.slotRef();
        float lit = look.lit(ref);
        boolean hovered = look.hovered(ref);
        int base = switch (zone.kind()) {
            case SWITCH -> SWITCH;
            case TRIGGER, PADDLE -> TRIGGER;
            case KEYPAD_KEY -> KEYPAD_KEY;
            case STICK_ZONE -> STICK_ZONE;
            default -> KEY;
        };
        int color = lit > 0.5F ? LIT : base;
        String label = look.label(ref);
        if (zone.kind() == TransmitterSchematic.Kind.STICK_ZONE) {
            // The directions and the click are marks on the cap, a little inside their third of it; one with a label
            // takes almost all of it, to hold the text.
            int[] mark = inset(box, label.isEmpty() ? Math.max(1, scale / 4) : 1);
            fill(graphics, mark, lit > 0.5F ? LIT : hovered ? HOVER : color);
        } else {
            fill(graphics, grow(box, 1), hovered ? HOVER : OUTLINE);
            fill(graphics, box, color);
        }
        if (!label.isEmpty()) {
            boolean light = color == SWITCH || color == KEY;
            drawLabel(graphics, box, label, light ? LABEL_DARK : LABEL_LIGHT);
        }
        if (look.bound(ref)) {
            // Smaller over a label, so the corner of the text stays readable.
            int size = Math.max(2, label.isEmpty() ? scale / 3 : scale / 5);
            graphics.fill(box[2] - size, box[1], box[2], box[1] + size, RcTheme.COBALT);
        }
    }

    /** Centred on the control, at full size when it fits and at half size otherwise, cut when even that does not. */
    private static void drawLabel(GuiGraphics graphics, int[] box, String label, int color) {
        Font font = Minecraft.getInstance().font;
        int width = box[2] - box[0];
        int height = box[3] - box[1];
        float size = font.width(label) <= width - 2 && height >= font.lineHeight ? 1F : 0.5F;
        String shown = font.plainSubstrByWidth(label, (int) ((width - 1) / size));
        graphics.pose().pushPose();
        graphics.pose().translate(box[0] + Math.round((width - (font.width(shown) - 1) * size) / 2F),
                box[1] + Math.round((height - 7 * size) / 2F), 0F);
        graphics.pose().scale(size, size, 1F);
        graphics.drawString(font, shown, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static int[] box(TransmitterSchematic.Rect rect, TransmitterSchematic.Rect bounds, int left, int top, int scale) {
        return new int[]{
                left + Math.round((rect.x1() - bounds.x1()) * scale),
                top + Math.round((rect.z1() - bounds.z1()) * scale),
                left + Math.round((rect.x2() - bounds.x1()) * scale),
                top + Math.round((rect.z2() - bounds.z1()) * scale)};
    }

    private static int[] inset(int[] box, int by) {
        if (box[2] - box[0] <= by * 2 || box[3] - box[1] <= by * 2) {
            return box;
        }
        return new int[]{box[0] + by, box[1] + by, box[2] - by, box[3] - by};
    }

    private static int[] grow(int[] box, int by) {
        return new int[]{box[0] - by, box[1] - by, box[2] + by, box[3] + by};
    }

    private static void fill(GuiGraphics graphics, int[] box, int color) {
        graphics.fill(box[0], box[1], box[2], box[3], color);
    }
}
