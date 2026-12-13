package com.radaeli.create_rc.client.fpv;

import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.gps.GpsFix;
import com.radaeli.create_rc.fpv.gps.GpsReadout;
import com.radaeli.create_rc.fpv.gps.GpsTrack;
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
    private static final float LABEL_SCALE = 0.75F;
    /* The arrow at the centre, in half GUI pixels: its tip above the centre, its base and the notch in it below. */
    private static final int HEADING_TIP = 14;
    private static final int HEADING_BASE = 10;
    private static final int HEADING_NOTCH = 4;
    private static final double HEADING_HALF_WIDTH = 10;
    /** Between the ring and the player's icon. */
    private static final int PLAYER_MARK_GAP = 1;
    /** What the editor shows of the GPS to an installation without one: the player about 120 blocks away. */
    private static final GpsFix SAMPLE_FIX = new GpsFix(128, 96, -256, true);
    private static final Vec3 SAMPLE_BODY = new Vec3(200, 96, -160);

    /**
     * What the HUD shows in one frame.
     *
     * @param shown    the state as written under the camera
     * @param live     whether the camera's image is on screen
     * @param altitude the lens's height, or {@code null} without an image
     * @param fovShown whether the field of view changed a moment ago
     * @param gps      what the GPS shows, or {@code null} without the module
     * @param body     where the player's body stands, or {@code null} without a player
     */
    record Readout(@Nullable FpvPayloads.CameraView camera, FpvSignal shown, boolean live, boolean piloting,
                   int latencyMillis, int linkPercent, boolean noAntenna, boolean outOfRange, int antennaQuality,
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

    /** Camera icon + CAM, status square + state, then controller icon + CTRL while piloting. */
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
        int textH = (piloting ? 3 : 2) * line - 2;
        int stateColour = colourOf(readout.shown());
        return pill(textW, textH, (graphics, anchor) -> {
            RcGuiIcons.blit(graphics, RcGuiIcons.CAMERA_U, RcGuiIcons.CAMERA_V, 0, 1, TEXT_PRIMARY);
            graphics.drawString(font, cameraLine, prefix, 0, TEXT_PRIMARY, true);
            graphics.fill(1, line + 2, 6, line + 7, stateColour);
            graphics.drawString(font, state, prefix, line, stateColour, true);
            if (piloting) {
                RcGuiIcons.blit(graphics, RcGuiIcons.CONTROLLER_U, RcGuiIcons.CONTROLLER_V, 0, line * 2 + 1,
                        CTRL_COPPER);
                graphics.drawString(font, ctrl, prefix, line * 2, CTRL_COPPER, true);
            }
        });
    }

    /** Latency, link with its 1-4 bar signal icon, and the antenna's reach, right aligned. */
    private static HudContent link(Font font, Readout readout) {
        int millis = readout.latencyMillis();
        Component latency = millis < 0 ? Component.translatable("hud.create_rc.fpv.latency.unknown")
                : Component.translatable("hud.create_rc.fpv.latency", millis);
        int percent = readout.linkPercent();
        Component link = percent < 0 ? Component.translatable("hud.create_rc.fpv.link.unknown")
                : Component.translatable("hud.create_rc.fpv.link", percent);
        int linkColour = percent >= 100 ? TEXT_PRIMARY : percent < 0 ? TEXT_MUTED : AMBER;
        // The antenna's reach (phase 10): its own bars, amber inside the degradation zone, red on the last bar.
        Component antenna = readout.noAntenna() ? Component.translatable("hud.create_rc.fpv.antenna.none")
                : readout.outOfRange() ? Component.translatable("hud.create_rc.fpv.antenna.lost")
                : Component.translatable("hud.create_rc.fpv.antenna", readout.antennaQuality());
        int antennaColour = readout.outOfRange() || readout.antennaBars() <= 1 ? RED
                : readout.antennaBars() < 4 ? AMBER : readout.noAntenna() ? TEXT_MUTED : TEXT_PRIMARY;
        int prefix = RcGuiIcons.ICON_SIZE + ICON_GAP;
        int linkRowW = prefix + font.width(link);
        int antennaRowW = prefix + font.width(antenna);
        int line = font.lineHeight + 2;
        int textW = Math.max(font.width(latency), Math.max(linkRowW, antennaRowW));
        int bars = readout.outOfRange() ? 0 : readout.antennaBars();
        boolean flicker = readout.antennaWarning() && readout.now() / 250L % 2L == 0L;
        return pill(textW, line * 3 - 2, (graphics, anchor) -> {
            drawRight(graphics, font, latency, textW, 0, TEXT_PRIMARY);
            blitSignalIcon(graphics, percent, textW - linkRowW, line + 1, linkColour);
            drawRight(graphics, font, link, textW, line, linkColour);
            blitBars(graphics, bars, textW - antennaRowW, line * 2 + 1, antennaColour, flicker);
            drawRight(graphics, font, antenna, textW, line * 2, antennaColour);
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

    /** Speed, with no margin beyond the text's shadow. */
    private static HudContent speed(Font font, Readout readout) {
        Component speed = readout.live() && readout.speed() >= 0
                ? Component.translatable("hud.create_rc.fpv.speed",
                String.format(Locale.ROOT, "%.1f", readout.speed()))
                : Component.translatable("hud.create_rc.fpv.speed.unknown");
        int width = font.width(speed) + 2;
        int height = font.lineHeight + 1;
        return new HudContent(width, height, (graphics, anchor) -> {
            graphics.fill(0, 0, width, height, PILL_BG);
            graphics.drawString(font, speed, 0, 1, TEXT_PRIMARY, true);
        });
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

    /** The installation's coordinates, with room for far ones so the box does not grow as the numbers do. */
    @Nullable
    private static HudContent gpsCoordinates(Font font, Readout readout, boolean preview) {
        GpsFrame frame = gpsFrame(readout, preview);
        if (frame == null) {
            return null;
        }
        GpsFix fix = frame.fix();
        Component text = fix == null ? Component.translatable("hud.create_rc.fpv.gps.coordinates.unknown")
                : coordinates(Mth.floor(fix.x()), Mth.floor(fix.y()), Mth.floor(fix.z()));
        int width = Math.max(font.width(coordinates(-30000, 320, -30000)), font.width(text));
        int tint = frame.tint();
        return pill(width, font.lineHeight, frame.backing(), (graphics, anchor) -> graphics.drawString(font, text,
                aligned(anchor.column(), width, font.width(text)), 0, tint, true));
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
        int contentW = prefix + font.width(text);
        int width = Math.max(contentW,
                prefix + font.width(Component.translatable("hud.create_rc.fpv.gps.player", "999 bl")));
        int tint = frame.tint();
        int icon = frame.current() ? GREEN : STALE;
        return pill(width, font.lineHeight, frame.backing(), (graphics, anchor) -> {
            int x = aligned(anchor.column(), width, contentW);
            RcGuiIcons.blit(graphics, RcGuiIcons.PLAYER_U, RcGuiIcons.PLAYER_V, x, 1, icon);
            graphics.drawString(font, text, x + prefix, 0, tint, true);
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
     * The rose centred on ({@code x}, {@code y}). Its geometry is drawn in half GUI pixels, so it scales without
     * stair steps: a ring with a mark every 5 degrees (longer every 10 and 30) and the cardinal points, turned with
     * the card so that the camera's heading is at the top, where the fixed arrow at the centre points.
     */
    private static void drawRose(GuiGraphics graphics, Font font, int x, int y, GpsFrame frame,
                                 @Nullable Double bearing) {
        double heading = frame.heading();
        boolean current = frame.current();
        int tint = frame.tint();
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);

        pose.pushPose();
        pose.scale(0.5F, 0.5F, 1F);
        int radius = ROSE_RADIUS * 2;
        disc(graphics, radius + 2, frame.backing());
        // The shadow of every line, then the lines.
        for (int pass = 0; pass < 2; pass++) {
            int offset = 1 - pass;
            int colour = pass == 0 ? ROSE_SHADOW : tint;
            pose.pushPose();
            pose.translate(offset, offset, 0F);
            circle(graphics, radius, colour);
            for (int degrees = 0; degrees < 360; degrees += 5) {
                int length = degrees % 30 == 0 ? 10 : degrees % 10 == 0 ? 6 : 3;
                ray(graphics, GpsReadout.relative(degrees, heading), radius - length, radius, colour);
            }
            pose.popPose();
        }
        heading(graphics, 1, ROSE_SHADOW);
        heading(graphics, 0, tint);
        pose.popPose();

        for (int quarter = 0; quarter < 4; quarter++) {
            Component letter = Component.translatable(GpsReadout.Cardinal.values()[quarter * 2].translationKey());
            int colour = !current ? STALE : quarter == 0 ? CTRL_COPPER : TEXT_PRIMARY;
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees((float) GpsReadout.relative(quarter * 90, heading)));
            pose.translate(0F, -LABEL_RADIUS, 0F);
            pose.scale(LABEL_SCALE, LABEL_SCALE, 1F);
            graphics.drawString(font, letter, -font.width(letter) / 2, -font.lineHeight / 2, colour, true);
            pose.popPose();
        }

        if (bearing != null) {
            // The player's icon upright, its centre just outside the ring where the player is.
            double angle = Math.toRadians(GpsReadout.relative(bearing, heading));
            double reach = ROSE_RADIUS + PLAYER_MARK_GAP + RcGuiIcons.ICON_SIZE / 2.0;
            pose.pushPose();
            // Whole pixels, so the icon's texels stay sharp at scale 1.
            pose.translate(Math.round(Math.sin(angle) * reach - RcGuiIcons.ICON_SIZE / 2.0),
                    Math.round(-Math.cos(angle) * reach - RcGuiIcons.ICON_SIZE / 2.0), 0F);
            RcGuiIcons.blit(graphics, RcGuiIcons.PLAYER_U, RcGuiIcons.PLAYER_V, 1, 1, ROSE_SHADOW);
            RcGuiIcons.blit(graphics, RcGuiIcons.PLAYER_U, RcGuiIcons.PLAYER_V, 0, 0, current ? GREEN : STALE);
            pose.popPose();
        }
        pose.popPose();
    }

    /**
     * The fixed arrow at the centre, pointing up the camera's way, in half GUI pixels: a navigation arrowhead with a
     * notch in its base.
     */
    private static void heading(GuiGraphics graphics, int offset, int colour) {
        for (int row = -HEADING_TIP; row < HEADING_BASE; row++) {
            double middle = row + 0.5;
            int half = (int) Math.round(HEADING_HALF_WIDTH * (middle + HEADING_TIP) / (HEADING_TIP + HEADING_BASE));
            int notch = middle > HEADING_NOTCH ? (int) Math.round(
                    HEADING_HALF_WIDTH * (middle - HEADING_NOTCH) / (HEADING_BASE - HEADING_NOTCH)) : 0;
            if (half > notch) {
                graphics.fill(offset - half, row + offset, offset - notch, row + offset + 1, colour);
                graphics.fill(offset + notch, row + offset, offset + half, row + offset + 1, colour);
            }
        }
    }

    /** A filled disc of {@code radius} around the origin. */
    private static void disc(GuiGraphics graphics, int radius, int colour) {
        for (int row = -radius; row < radius; row++) {
            double middle = row + 0.5;
            int half = (int) Math.round(Math.sqrt(radius * radius - middle * middle));
            graphics.fill(-half, row, half, row + 1, colour);
        }
    }

    private static void circle(GuiGraphics graphics, int radius, int colour) {
        int steps = (int) Math.ceil(2 * Math.PI * radius);
        for (int step = 0; step < steps; step++) {
            double angle = 2 * Math.PI * step / steps;
            int x = (int) Math.round(Math.sin(angle) * radius);
            int y = (int) Math.round(-Math.cos(angle) * radius);
            graphics.fill(x, y, x + 1, y + 1, colour);
        }
    }

    /** A line out from the centre at {@code degrees} clockwise from the top. */
    private static void ray(GuiGraphics graphics, double degrees, int from, int to, int colour) {
        double sin = Math.sin(Math.toRadians(degrees));
        double cos = Math.cos(Math.toRadians(degrees));
        for (int at = from; at <= to; at++) {
            int x = (int) Math.round(sin * at);
            int y = (int) Math.round(-cos * at);
            graphics.fill(x, y, x + 1, y + 1, colour);
        }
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

    private static void blitSignalIcon(GuiGraphics graphics, int percent, int x, int y, int colour) {
        int u;
        int v;
        if (percent >= 95) {
            u = RcGuiIcons.SIGNAL_4_U;
            v = RcGuiIcons.SIGNAL_4_V;
        } else if (percent >= 70) {
            u = RcGuiIcons.SIGNAL_3_U;
            v = RcGuiIcons.SIGNAL_3_V;
        } else if (percent >= 40) {
            u = RcGuiIcons.SIGNAL_2_U;
            v = RcGuiIcons.SIGNAL_2_V;
        } else {
            u = RcGuiIcons.SIGNAL_1_U;
            v = RcGuiIcons.SIGNAL_1_V;
        }
        RcGuiIcons.blit(graphics, u, v, x, y, colour);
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
