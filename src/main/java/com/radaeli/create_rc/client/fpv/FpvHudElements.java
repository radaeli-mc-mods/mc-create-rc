package com.radaeli.create_rc.client.fpv;

import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.LinkReading;
import com.radaeli.create_rc.fpv.gps.GpsFix;
import com.radaeli.create_rc.fpv.gps.GpsReadout;
import com.radaeli.create_rc.fpv.gps.GpsTrack;
import com.radaeli.ruilib.ui.UiText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import com.radaeli.create_rc.client.RcGuiIcons;
import com.radaeli.create_rc.fpv.FpvSignal;
import com.radaeli.create_rc.fpv.camera.FovSteps;
import com.radaeli.create_rc.fpv.hud.HudElement;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The contents of the FPV HUD's elements, from one frame's {@link Readout}. Each is a block with its own backing, so
 * it moves and scales whole. The controller in use is drawn by
 * {@link com.radaeli.create_rc.client.transmitter.TransmitterHud}.
 */
final class FpvHudElements {
    /* Aeronautics Warm palette (phase 14 visual direction). */
    static final int TEXT_PRIMARY = 0xFFF4EDE2;
    static final int TEXT_MUTED = 0xFFB5A796;
    static final int GREEN = 0xFF6BE06B;
    static final int AMBER = 0xFFE4B763;
    static final int RED = 0xFFE05252;
    private static final int CTRL_COPPER = 0xFFE0895A;
    private static final int PILL_BG = 0x75161210;
    private static final int RETICLE_DOT = 0x66F4EDE2;
    private static final int ICON_GAP = 3;
    /** The most of an installation's name that is shown, so it stays clear of the mode at the top of a small screen. */
    private static final int NAME_WIDTH = 120;
    private static final int PILL_PAD_X = 4;
    private static final int PILL_PAD_Y = 2;
    private static final int RETICLE_HALF = 7;
    private static final int STALE = 0xFFA39789;
    /** A frozen GPS is read over the static of a lost signal, so its backing is nearly solid. */
    private static final int STALE_BG = 0xE0141110;
    private static final int ROSE_SHADOW = 0xB0120C0A;
    /** The ring's radius; the player's icon goes just outside it. */
    private static final int ROSE_RADIUS = 30;
    private static final int ROSE_HALF = ROSE_RADIUS + 9;
    private static final int LABEL_RADIUS = 21;
    /* The arrow at the centre, in half GUI pixels: its tip above the centre, its base and the notch in it below. */
    private static final float HEADING_TIP = 6F;
    private static final float HEADING_BASE = 5F;
    private static final float HEADING_NOTCH = 2F;
    private static final float HEADING_HALF_WIDTH = 4.5F;
    /** Between the ring and the player's icon. */
    private static final int PLAYER_MARK_GAP = 1;
    /** What the editor shows of the GPS to an installation without one: the player about 120 blocks away. */
    private static final GpsFix SAMPLE_FIX = new GpsFix(128, 96, -256, true);
    private static final Vec3 SAMPLE_BODY = new Vec3(200, 96, -160);

    /**
     * What the HUD shows in one frame.
     *
     * @param unitName the name of the installation, or empty
     * @param shown    the state as written under the camera
     * @param live     whether the camera's image is on screen
     * @param altitude the lens's height, or {@code null} without an image
     * @param fovShown whether the field of view changed a moment ago
     * @param gps      what the GPS shows, or {@code null} without the module
     * @param body     where the player's body stands, or {@code null} without a player
     */
    record Readout(String unitName, @Nullable FpvPayloads.CameraView camera, FpvSignal shown, boolean live, boolean piloting,
                   int latencyMillis, int linkPercent, boolean outOfRange, int antennaQuality,
                   int antennaBars, boolean antennaWarning, float speed, @Nullable Double altitude, boolean fovShown,
                   boolean fovOwn, int fov, long now, @Nullable GpsTrack.View gps, @Nullable Vec3 body) {
    }

    private FpvHudElements() {
    }

    /**
     * The content of {@code element} for this frame, or {@code null} while it has nothing to show. In the editor
     * ({@code preview}) every element has content, a sample when there is nothing real, so it can be placed.
     */
    @Nullable
    static HudContent of(HudElement element, Readout readout, boolean preview, int screenWidth) {
        Font font = Minecraft.getInstance().font;
        return switch (element) {
            case RETICLE -> readout.live() || preview ? reticle() : null;
            case CAMERA_STATUS -> cameraStatus(font, readout, preview);
            case LINK -> link(font, readout);
            case SIGNAL_WARNING -> signalWarning(font, readout, preview);
            case MODE -> mode(font, readout, preview, screenWidth);
            case SPEED -> speed(font, readout);
            case ALTITUDE -> altitude(font, readout);
            case GPS_DISTANCE -> gpsDistance(font, readout, preview);
            case GPS_COORDINATES -> gpsCoordinates(font, readout, preview);
            case GPS_COMPASS -> gpsCompass(font, readout, preview);
            case CAMERA_HINT -> cameraHint(font, readout, preview);
            case CONTROLLER -> null;
        };
    }

    /** A static corner-dot optical reticle (no artificial horizon or roll indication). */
    private static HudContent reticle() {
        int size = RETICLE_HALF * 2;
        return new HudContent(size, size, (graphics, anchor) -> {
            int c = RETICLE_HALF;
            graphics.fill(c, c, c + 1, c + 1, RETICLE_DOT);
            graphics.fill(c - 7, c - 7, c - 6, c - 6, RETICLE_DOT);
            graphics.fill(c + 6, c - 7, c + 7, c - 6, RETICLE_DOT);
            graphics.fill(c - 7, c + 6, c - 6, c + 7, RETICLE_DOT);
            graphics.fill(c + 6, c + 6, c + 7, c + 7, RETICLE_DOT);
        });
    }

    /**
     * The installation's name when it has one, camera icon + CAM, status square + state, then controller icon + CTRL while
     * piloting.
     */
    private static HudContent cameraStatus(Font font, Readout readout, boolean preview) {
        FpvPayloads.CameraView camera = readout.camera();
        Component cameraLine = camera == null
                ? Component.translatable("hud.create_rc.fpv.camera.none")
                : Component.translatable("hud.create_rc.fpv.camera", two(camera.index() + 1), two(camera.count()));
        Component state = Component.translatable(stateKey(readout.shown()));
        Component ctrl = Component.translatable("hud.create_rc.fpv.controller");
        // The editor always makes room for the CTRL line, so the block is placed at its full size.
        boolean piloting = readout.piloting() || preview;
        int line = font.lineHeight + 2;
        int prefix = RcGuiIcons.ICON_SIZE + ICON_GAP;
        int textW = Math.max(prefix + font.width(cameraLine), prefix + font.width(state));
        if (piloting) {
            textW = Math.max(textW, prefix + font.width(ctrl));
        }
        FormattedCharSequence name = UiText.ellipsize(font, Component.literal(readout.unitName()), NAME_WIDTH);
        int top = readout.unitName().isEmpty() ? 0 : line;
        textW = Math.max(textW, font.width(name));
        int textH = top + (piloting ? 3 : 2) * line - 2;
        int stateColour = colourOf(readout.shown());
        return pill(textW, textH, (graphics, anchor) -> {
            if (top > 0) {
                graphics.drawString(font, name, 0, 0, CTRL_COPPER, true);
            }
            RcGuiIcons.blit(graphics, RcGuiIcons.CAMERA_U, RcGuiIcons.CAMERA_V, 0, top + 1, TEXT_PRIMARY);
            graphics.drawString(font, cameraLine, prefix, top, TEXT_PRIMARY, true);
            graphics.fill(1, top + line + 2, 6, top + line + 7, stateColour);
            graphics.drawString(font, state, prefix, top + line, stateColour, true);
            if (piloting) {
                RcGuiIcons.blit(graphics, RcGuiIcons.CONTROLLER_U, RcGuiIcons.CONTROLLER_V, 0, top + line * 2 + 1,
                        CTRL_COPPER);
                graphics.drawString(font, ctrl, prefix, top + line * 2, CTRL_COPPER, true);
            }
        });
    }

    /** Latency and the link with its signal bars, right aligned. */
    private static HudContent link(Font font, Readout readout) {
        int millis = readout.latencyMillis();
        Component latency = millis < 0 ? Component.translatable("hud.create_rc.fpv.latency.unknown")
                : Component.translatable("hud.create_rc.fpv.latency", millis);
        LinkReading reading = LinkReading.of(readout.linkPercent(), readout.antennaQuality(), readout.antennaBars(),
                readout.outOfRange());
        Component link = reading.percent() < 0 || readout.outOfRange()
                ? Component.translatable("hud.create_rc.fpv.link.unknown")
                : Component.translatable("hud.create_rc.fpv.link", reading.percent());
        int colour = switch (reading.level()) {
            case UNKNOWN -> TEXT_MUTED;
            case CLEAR -> TEXT_PRIMARY;
            case WEAKENED -> AMBER;
            case CRITICAL -> RED;
        };
        int linkRowW = RcGuiIcons.ICON_SIZE + ICON_GAP + font.width(link);
        int line = font.lineHeight + 2;
        int textW = Math.max(font.width(latency), linkRowW);
        boolean flicker = readout.antennaWarning() && readout.now() / 250L % 2L == 0L;
        return pill(textW, line * 2 - 2, (graphics, anchor) -> {
            drawRight(graphics, font, latency, textW, 0, TEXT_PRIMARY);
            blitBars(graphics, reading.bars(), textW - linkRowW, line + 1, colour, flicker);
            drawRight(graphics, font, link, textW, line, colour);
        });
    }

    /** A weak link, halfway into the degradation zone: a blinking warning, steady in the editor. */
    @Nullable
    private static HudContent signalWarning(Font font, Readout readout, boolean preview) {
        if (!preview && !(readout.antennaWarning() && readout.live())) {
            return null;
        }
        Component warning = Component.translatable("hud.create_rc.fpv.antenna.warning");
        int colour = readout.antennaBars() <= 1 ? RED : AMBER;
        boolean shown = preview || readout.now() / 500L % 2L == 0L;
        int textW = font.width(warning);
        HudContent steady = pill(textW, font.lineHeight,
                (graphics, anchor) -> graphics.drawString(font, warning, 0, 0, colour, true));
        return shown ? steady : new HudContent(steady.width(), steady.height(), (graphics, anchor) -> {
        });
    }

    /** The mode, and under it the field of view for a moment after it changed. */
    private static HudContent mode(Font font, Readout readout, boolean preview, int screenWidth) {
        Component mode = Component.translatable("hud.create_rc.fpv.mode");
        FpvPayloads.CameraView camera = readout.camera();
        Component fov = preview || readout.fovShown() && camera != null
                ? Component.translatable(readout.fovOwn() ? "hud.create_rc.fpv.fov.own" : "hud.create_rc.fpv.fov",
                readout.fov())
                : null;
        // The box keeps room for the longest field of view, so the mode does not move when it comes and goes.
        int width = Math.max(font.width(mode),
                font.width(Component.translatable("hud.create_rc.fpv.fov.own", FovSteps.MAX)));
        // Same parity as the screen, so text centred in a centred box lands on the pixel it did on the screen.
        int boxW = width + (screenWidth - width & 1);
        int line = font.lineHeight + 2;
        return new HudContent(boxW, line + font.lineHeight, (graphics, anchor) -> {
            graphics.drawString(font, mode, aligned(anchor.column(), boxW, font.width(mode)), 0, TEXT_PRIMARY, true);
            if (fov != null) {
                graphics.drawString(font, fov, aligned(anchor.column(), boxW, font.width(fov)), line, TEXT_MUTED, true);
            }
        });
    }

    private static int aligned(int column, int box, int text) {
        return switch (column) {
            case 0 -> 0;
            case 1 -> Math.floorDiv(box - text, 2);
            default -> box - text;
        };
    }

    private static HudContent speed(Font font, Readout readout) {
        Component speed = readout.live() && readout.speed() >= 0
                ? Component.translatable("hud.create_rc.fpv.speed",
                String.format(Locale.ROOT, "%.1f", readout.speed()))
                : Component.translatable("hud.create_rc.fpv.speed.unknown");
        return pill(font.width(speed), font.lineHeight,
                (graphics, anchor) -> graphics.drawString(font, speed, 0, 0, TEXT_PRIMARY, true));
    }

    private static HudContent altitude(Font font, Readout readout) {
        Double height = readout.altitude();
        Component altitude = height == null ? Component.translatable("hud.create_rc.fpv.altitude.unknown")
                : Component.translatable("hud.create_rc.fpv.altitude", Math.round(height));
        return pill(font.width(altitude), font.lineHeight,
                (graphics, anchor) -> graphics.drawString(font, altitude, 0, 0, TEXT_PRIMARY, true));
    }

    /**
     * What the GPS elements read this frame, or {@code null} without the module. Without signal it keeps the last
     * position, dimmed; the editor shows a marked sample to an installation without the module.
     */
    @Nullable
    private static GpsFrame gpsFrame(Readout readout, boolean preview) {
        GpsTrack.View view = readout.gps();
        if (view == null) {
            return preview ? new GpsFrame(SAMPLE_FIX, true, true, 0, SAMPLE_BODY) : null;
        }
        return new GpsFrame(view.fix(), view.current(), false, view.heading(), readout.body());
    }

    private record GpsFrame(@Nullable GpsFix fix, boolean current, boolean sample, double heading,
                            @Nullable Vec3 body) {
        /** From the installation to the player, or {@code null} without a position or in another dimension. */
        @Nullable
        Vec3 toPlayer() {
            return fix == null || !fix.sameDimension() || body == null ? null
                    : new Vec3(body.x - fix.x(), body.y - fix.y(), body.z - fix.z());
        }

        int tint() {
            return current ? TEXT_PRIMARY : STALE;
        }

        int backing() {
            return current ? PILL_BG : STALE_BG;
        }
    }

    /** The installation's coordinates, in a box as wide as they are. */
    @Nullable
    private static HudContent gpsCoordinates(Font font, Readout readout, boolean preview) {
        GpsFrame frame = gpsFrame(readout, preview);
        if (frame == null) {
            return null;
        }
        GpsFix fix = frame.fix();
        Component text = fix == null ? Component.translatable("hud.create_rc.fpv.gps.coordinates.unknown")
                : coordinates(Mth.floor(fix.x()), Mth.floor(fix.y()), Mth.floor(fix.z()));
        int tint = frame.tint();
        return pill(font.width(text), font.lineHeight, frame.backing(),
                (graphics, anchor) -> graphics.drawString(font, text, 0, 0, tint, true));
    }

    /** The player icon and how far the player is from the installation. */
    @Nullable
    private static HudContent gpsDistance(Font font, Readout readout, boolean preview) {
        GpsFrame frame = gpsFrame(readout, preview);
        if (frame == null) {
            return null;
        }
        Vec3 offset = frame.toPlayer();
        Component text = offset == null ? Component.translatable("hud.create_rc.fpv.gps.player.unknown")
                : Component.translatable("hud.create_rc.fpv.gps.player", GpsReadout.format(offset.length()));
        int prefix = RcGuiIcons.ICON_SIZE + ICON_GAP;
        int tint = frame.tint();
        int icon = frame.current() ? GREEN : STALE;
        return pill(prefix + font.width(text), font.lineHeight, frame.backing(), (graphics, anchor) -> {
            RcGuiIcons.blit(graphics, RcGuiIcons.PLAYER_U, RcGuiIcons.PLAYER_V, 0, 1, icon);
            graphics.drawString(font, text, prefix, 0, tint, true);
        });
    }

    /**
     * The compass rose on a round backing: the card turns with the camera under a fixed arrow at its centre, and the
     * player's icon, in green, sits on its rim. Over it, why it is a sample or frozen.
     */
    @Nullable
    private static HudContent gpsCompass(Font font, Readout readout, boolean preview) {
        GpsFrame frame = gpsFrame(readout, preview);
        if (frame == null) {
            return null;
        }
        Vec3 offset = frame.toPlayer();
        Double bearing = offset != null && GpsReadout.horizontalDistance(offset.x, offset.z) >= GpsReadout.OVERHEAD
                ? GpsReadout.bearing(offset.x, offset.z) : null;
        Component mark = frame.sample() ? Component.translatable("hud.create_rc.fpv.gps.requires")
                : frame.current() ? null : Component.translatable("hud.create_rc.fpv.gps.no_fix");
        int line = font.lineHeight + 2;
        int markHeight = mark == null ? 0 : line + 2;
        int width = Math.max(ROSE_HALF * 2, mark == null ? 0 : font.width(mark) + PILL_PAD_X * 2);
        return new HudContent(width, markHeight + ROSE_HALF * 2, (graphics, anchor) -> {
            if (mark != null) {
                int markW = font.width(mark) + PILL_PAD_X * 2;
                int left = (width - markW) / 2;
                graphics.fill(left, 0, left + markW, line, frame.backing());
                graphics.drawString(font, mark, left + PILL_PAD_X, 1, AMBER, true);
            }
            drawRose(graphics, font, width / 2, markHeight + ROSE_HALF, frame, bearing);
        });
    }

    private static Component coordinates(int x, int y, int z) {
        return Component.translatable("hud.create_rc.fpv.gps.coordinates", x, y, z);
    }

    /**
     * The rose centred on ({@code x}, {@code y}): a ring with the eight points of the compass inside it, which go round
     * with the camera's heading at the top and stay upright, and a fixed arrow at the centre pointing the camera's way.
     * The ring and the arrow have smooth edges, and the letters and the icon land on whole pixels of the screen.
     */
    private static void drawRose(GuiGraphics graphics, Font font, int x, int y, GpsFrame frame,
                                 @Nullable Double bearing) {
        double heading = frame.heading();
        boolean current = frame.current();
        int tint = frame.tint();
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        SmoothShapes.disc(graphics, 0F, 0F, ROSE_RADIUS + 1F, frame.backing());
        SmoothShapes.ring(graphics, 1F, 1F, ROSE_RADIUS, 1F, ROSE_SHADOW);
        SmoothShapes.ring(graphics, 0F, 0F, ROSE_RADIUS, 1F, tint);
        heading(graphics, 1F, ROSE_SHADOW);
        heading(graphics, 0F, tint);

        float pixel = SmoothShapes.pixel(graphics);
        for (GpsReadout.Cardinal point : GpsReadout.Cardinal.values()) {
            Component letter = Component.translatable(point.translationKey());
            boolean between = point.ordinal() % 2 == 1;
            int colour = !current ? STALE : point == GpsReadout.Cardinal.N ? CTRL_COPPER
                    : between ? TEXT_MUTED : TEXT_PRIMARY;
            double angle = Math.toRadians(GpsReadout.relative(point.ordinal() * 45, heading));
            pose.pushPose();
            // The glyphs are 7 high, and the last pixel of a string's width is the gap after it.
            pose.translate(SmoothShapes.snap(Math.sin(angle) * LABEL_RADIUS - (font.width(letter) - 1) / 2.0, pixel),
                    SmoothShapes.snap(-Math.cos(angle) * LABEL_RADIUS - 3.5, pixel), 0F);
            graphics.drawString(font, letter, 0, 0, colour, true);
            pose.popPose();
        }

        if (bearing != null) {
            // The player's icon upright, its centre just outside the ring where the player is.
            double angle = Math.toRadians(GpsReadout.relative(bearing, heading));
            double reach = ROSE_RADIUS + PLAYER_MARK_GAP + RcGuiIcons.ICON_SIZE / 2.0;
            pose.pushPose();
            pose.translate(SmoothShapes.snap(Math.sin(angle) * reach - RcGuiIcons.ICON_SIZE / 2.0, pixel),
                    SmoothShapes.snap(-Math.cos(angle) * reach - RcGuiIcons.ICON_SIZE / 2.0, pixel), 0F);
            RcGuiIcons.blit(graphics, RcGuiIcons.PLAYER_U, RcGuiIcons.PLAYER_V, 1, 1, ROSE_SHADOW);
            RcGuiIcons.blit(graphics, RcGuiIcons.PLAYER_U, RcGuiIcons.PLAYER_V, 0, 0, current ? GREEN : STALE);
            pose.popPose();
        }
        pose.popPose();
    }

    /** The fixed arrow at the centre, pointing up the camera's way: a navigation arrowhead with a notch in its base. */
    private static void heading(GuiGraphics graphics, float offset, int colour) {
        SmoothShapes.triangle(graphics, offset, offset - HEADING_TIP, offset - HEADING_HALF_WIDTH,
                offset + HEADING_BASE, offset, offset + HEADING_NOTCH, colour);
        SmoothShapes.triangle(graphics, offset, offset - HEADING_TIP, offset, offset + HEADING_NOTCH,
                offset + HEADING_HALF_WIDTH, offset + HEADING_BASE, colour);
    }

    /** The camera keys, when there is another camera to switch to. */
    @Nullable
    private static HudContent cameraHint(Font font, Readout readout, boolean preview) {
        FpvPayloads.CameraView camera = readout.camera();
        if (!preview && !(readout.live() && camera != null && camera.count() > 1)) {
            return null;
        }
        Component hint = Component.translatable("hud.create_rc.fpv.switch",
                FpvKeys.CAMERA_PREVIOUS.getTranslatedKeyMessage(), FpvKeys.CAMERA_NEXT.getTranslatedKeyMessage());
        return new HudContent(font.width(hint), font.lineHeight,
                (graphics, anchor) -> graphics.drawString(font, hint, 0, 0, TEXT_MUTED, true));
    }

    /** A block on a dim backing that reaches a little past its text; the painter draws from the text's corner. */
    private static HudContent pill(int textWidth, int textHeight, HudContent.Painter painter) {
        return pill(textWidth, textHeight, PILL_BG, painter);
    }

    private static HudContent pill(int textWidth, int textHeight, int backing, HudContent.Painter painter) {
        int width = textWidth + PILL_PAD_X * 2;
        int height = textHeight + PILL_PAD_Y * 2;
        return new HudContent(width, height, (graphics, anchor) -> {
            graphics.fill(0, 0, width, height, backing);
            graphics.pose().pushPose();
            graphics.pose().translate(PILL_PAD_X, PILL_PAD_Y, 0F);
            painter.paint(graphics, anchor);
            graphics.pose().popPose();
        });
    }

    /**
     * Four signal bars of rising height drawn with fills, {@code bars} of them lit. {@code flicker} dims the highest
     * lit bar, so a weakening link visibly wavers.
     */
    private static void blitBars(GuiGraphics graphics, int bars, int x, int y, int colour, boolean flicker) {
        int dim = 0x55000000 | colour & 0xFFFFFF;
        for (int i = 0; i < 4; i++) {
            int h = 2 + i * 2;
            int left = x + i * 2;
            boolean lit = i < bars && !(flicker && i == bars - 1);
            graphics.fill(left, y + 7 - h, left + 1, y + 7, lit ? colour : dim);
        }
    }

    private static void drawRight(GuiGraphics graphics, Font font, Component text, int right, int y, int colour) {
        graphics.drawString(font, text, right - font.width(text), y, colour, true);
    }

    private static String two(int value) {
        return String.format(Locale.ROOT, "%02d", value);
    }

    static String stateKey(FpvSignal value) {
        return "hud.create_rc.fpv.state." + value.name().toLowerCase(Locale.ROOT);
    }

    private static int colourOf(FpvSignal value) {
        return switch (value) {
            case CONNECTED -> GREEN;
            case CONNECTING, LOADING, RECONNECTING -> AMBER;
            case SIGNAL_LOST, CAMERA_UNAVAILABLE, CONNECTION_LOST, ENDED -> RED;
        };
    }
}
