package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.platform.NativeImage;
import com.radaeli.create_rc.fpv.EchoLatency;
import com.radaeli.create_rc.fpv.FpvSignal;
import com.radaeli.create_rc.fpv.StreamCoverage;
import com.radaeli.create_rc.fpv.camera.FovSteps;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * The FPV HUD (PRD 12) and the signal screen, from what the server says about the session ({@link
 * FpvPayloads.Status}) and what the client itself measures.
 *
 * <p>Layout, after the concept mockup (plan D10): camera and state top left, latency and link top right, the
 * mode in the middle, speed and altitude in the bottom corners, the camera keys above the hotbar. Every value is
 * real: latency is an echo through the FPV channel ({@link EchoLatency}), the link is the share of the streamed
 * area that arrived ({@link StreamCoverage}), speed is the sublevel's rigid body, altitude is the lens's height.
 *
 * <p>The signal screen covers the player's own view while the session waits for an image: connecting, loading,
 * or reconnecting. Its background is a faint static, constant and unrelated to the connection's quality: an
 * exception to PRD 12.3 approved by the user on 2026-12-06, limited to a screen that has no image to degrade.
 * The live image is never altered.
 */
public final class FpvHud {
    private static final ResourceLocation HUD_LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_hud");
    private static final ResourceLocation SIGNAL_LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_signal");
    private static final ResourceLocation STATIC_TEXTURE = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "dynamic/fpv_static");

    /** Without a status for this long, the server stopped talking about the session: it is dropped. */
    private static final long STALE_MILLIS = 3_000;
    private static final long LOST_MESSAGE_MILLIS = 3_000;
    private static final long FOV_MESSAGE_MILLIS = 2_000;
    private static final int COVERAGE_INTERVAL_TICKS = 10;

    private static final int WHITE = 0xFFEDEDED;
    private static final int DIM = 0xA0EDEDED;
    private static final int FRAME = 0x70EDEDED;
    private static final int GREEN = 0xFF6BE06B;
    private static final int AMBER = 0xFFFFC447;
    private static final int RED = 0xFFFF6060;
    private static final int MARGIN = 6;
    private static final int INSET = 10;

    private static final int NOISE_WIDTH = 192;
    private static final int NOISE_HEIGHT = 108;
    /** Grey levels of the static: dark and close together, so it reads as a faint background. */
    private static final int NOISE_BASE = 14;
    private static final int NOISE_SPREAD = 26;

    @Nullable
    private static UUID session;
    private static FpvSignal signal = FpvSignal.ENDED;
    private static float speed = -1F;
    private static boolean piloting;
    private static long statusAt;
    /** The player turned FPV off: what the server still says about that session is not shown. */
    private static boolean dismissed;
    private static long lostUntil;
    private static long fovMessageUntil;
    private static int linkPercent = -1;
    private static int coverageCountdown;
    private static final EchoLatency LATENCY = new EchoLatency();

    @Nullable
    private static DynamicTexture noise;
    private static final RandomSource NOISE_RANDOM = RandomSource.create();
    private static int noiseFrame;

    private FpvHud() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerBelowAll(SIGNAL_LAYER, FpvHud::renderSignal);
        event.registerAboveAll(HUD_LAYER, FpvHud::renderHud);
    }

    /* State. */

    static void status(FpvPayloads.Status payload) {
        FpvSignal next = FpvSignal.byId(payload.signal());
        if (next.terminal()) {
            dismissed = false;
            if (session == null || session.equals(payload.session())) {
                session = null;
                if (next == FpvSignal.CONNECTION_LOST) {
                    lostUntil = Util.getMillis() + LOST_MESSAGE_MILLIS;
                }
            }
            return;
        }
        if (dismissed) {
            return;
        }
        if (!payload.session().equals(session)) {
            LATENCY.reset();
            linkPercent = -1;
        }
        session = payload.session();
        signal = next;
        speed = payload.speed();
        piloting = payload.piloting();
        statusAt = Util.getMillis();
        lostUntil = 0;
    }

    static void echo(FpvPayloads.Echo payload) {
        LATENCY.reply(payload.sentAt(), Util.getMillis());
    }

    /** The player turned FPV off: the HUD and the signal screen go now, without waiting for the server. */
    static void dismiss() {
        dismissed = true;
        session = null;
    }

    /** The player asked for a view: what the server says about it is shown. */
    static void expect() {
        dismissed = false;
    }

    static void clear() {
        session = null;
        dismissed = false;
        lostUntil = 0;
        LATENCY.reset();
    }

    /** Whether the server reports an FPV session of this player that is not over. */
    public static boolean hasSession() {
        return session != null;
    }

    /** Whether the signal screen replaces the player's own view now. */
    public static boolean coversView() {
        return session != null && (signal.coversView() || signal == FpvSignal.CONNECTED && !RemoteView.isReady());
    }

    /**
     * Whether the player's own view is replaced, by the camera or by the signal screen. While it is, the sounds of
     * the player's own surroundings are not heard (FpvAudio).
     */
    public static boolean replacesView() {
        return session != null && signal != FpvSignal.CAMERA_UNAVAILABLE;
    }

    static void fovChanged() {
        fovMessageUntil = Util.getMillis() + FOV_MESSAGE_MILLIS;
    }

    static void tick() {
        if (session != null && Util.getMillis() - statusAt > STALE_MILLIS && !RemoteView.isOpen()) {
            session = null;
        }
        if (--coverageCountdown <= 0) {
            coverageCountdown = COVERAGE_INTERVAL_TICKS;
            float coverage = RemoteView.coverage();
            linkPercent = coverage < 0 ? -1 : StreamCoverage.percent(coverage);
        }
    }

    /* The signal screen. */

    private static void renderSignal(GuiGraphics graphics, DeltaTracker delta) {
        if (!coversView()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        graphics.fill(0, 0, width, height, 0xFF000000);
        if (updateNoise(minecraft)) {
            graphics.blit(STATIC_TEXTURE, 0, 0, width, height, 0F, 0F, NOISE_WIDTH, NOISE_HEIGHT, NOISE_WIDTH,
                    NOISE_HEIGHT);
        }
        Font font = minecraft.font;
        int dots = (int) (Util.getMillis() / 400L % 4L);
        Component title = Component.translatable(stateKey(signal == FpvSignal.CONNECTED ? FpvSignal.CONNECTING : signal))
                .append(".".repeat(dots));
        int y = height / 2 - font.lineHeight;
        graphics.drawString(font, title, (width - font.width(title)) / 2, y, AMBER, true);
        Component exit = Component.translatable("hud.create_rc.fpv.exit", FpvKeys.TOGGLE.getTranslatedKeyMessage());
        graphics.drawString(font, exit, (width - font.width(exit)) / 2, y + font.lineHeight + 4, DIM, true);
    }

    /** Draws a new frame of static every other frame. Returns whether the texture is usable. */
    private static boolean updateNoise(Minecraft minecraft) {
        DynamicTexture texture = noise;
        if (texture == null) {
            texture = new DynamicTexture(NOISE_WIDTH, NOISE_HEIGHT, false);
            minecraft.getTextureManager().register(STATIC_TEXTURE, texture);
            noise = texture;
        }
        NativeImage pixels = texture.getPixels();
        if (pixels == null) {
            return false;
        }
        if ((noiseFrame++ & 1) == 0) {
            // A slow, slightly brighter band rolls down the screen, as on an analogue receiver with no signal.
            int band = (int) (Util.getMillis() / 30L % (NOISE_HEIGHT + 24)) - 12;
            for (int y = 0; y < NOISE_HEIGHT; y++) {
                int lift = Math.abs(y - band) < 6 ? 8 : 0;
                for (int x = 0; x < NOISE_WIDTH; x++) {
                    int grey = NOISE_BASE + lift + NOISE_RANDOM.nextInt(NOISE_SPREAD);
                    pixels.setPixelRGBA(x, y, 0xFF000000 | grey << 16 | grey << 8 | grey);
                }
            }
            texture.upload();
        }
        return true;
    }

    /* The HUD. */

    private static void renderHud(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null) {
            return;
        }
        Font font = minecraft.font;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        long now = Util.getMillis();
        if (session == null) {
            if (now < lostUntil) {
                Component lost = Component.translatable(stateKey(FpvSignal.CONNECTION_LOST));
                graphics.drawString(font, lost, (width - font.width(lost)) / 2, INSET, RED, true);
            }
            return;
        }
        frame(graphics, width, height);
        FpvPayloads.CameraView camera = RemoteView.camera();
        boolean live = signal == FpvSignal.CONNECTED && RemoteView.isReady();
        int line = font.lineHeight + 2;

        // Top left: camera and state, then the controller when this player pilots the installation.
        Component cameraLine = camera == null
                ? Component.translatable("hud.create_rc.fpv.camera.none")
                : Component.translatable("hud.create_rc.fpv.camera", two(camera.index() + 1), two(camera.count()));
        graphics.drawString(font, cameraLine, INSET, INSET, WHITE, true);
        FpvSignal shown = signal == FpvSignal.CONNECTED && !live ? FpvSignal.CONNECTING : signal;
        Component state = Component.literal("● ").append(Component.translatable(stateKey(shown)));
        graphics.drawString(font, state, INSET, INSET + line, colourOf(shown), true);
        if (piloting) {
            graphics.drawString(font, Component.translatable("hud.create_rc.fpv.controller"), INSET, INSET + line * 2,
                    GREEN, true);
        }

        // Top right: latency and link.
        int millis = LATENCY.millis(now);
        Component latency = millis < 0 ? Component.translatable("hud.create_rc.fpv.latency.unknown")
                : Component.translatable("hud.create_rc.fpv.latency", millis);
        drawRight(graphics, font, latency, width - INSET, INSET, WHITE);
        Component link = linkPercent < 0 ? Component.translatable("hud.create_rc.fpv.link.unknown")
                : Component.translatable("hud.create_rc.fpv.link", linkPercent);
        drawRight(graphics, font, link, width - INSET, INSET + line,
                linkPercent >= 100 ? WHITE : linkPercent < 0 ? DIM : AMBER);

        // Top centre: the mode, and the field of view for a moment after it changed.
        Component mode = Component.translatable("hud.create_rc.fpv.mode");
        graphics.drawString(font, mode, (width - font.width(mode)) / 2, INSET, WHITE, true);
        if (now < fovMessageUntil && camera != null) {
            boolean own = FovOverrides.get(camera.cameraId()) != null;
            Component fov = Component.translatable(own ? "hud.create_rc.fpv.fov.own" : "hud.create_rc.fpv.fov",
                    Math.round(RemoteView.fov()));
            graphics.drawString(font, fov, (width - font.width(fov)) / 2, INSET + line, WHITE, true);
        }

        // Bottom corners: speed and altitude, clear of the hotbar and the off-hand slot.
        int bottom = height - 40;
        Component speedLine = live && speed >= 0
                ? Component.translatable("hud.create_rc.fpv.speed", String.format(Locale.ROOT, "%.1f", speed))
                : Component.translatable("hud.create_rc.fpv.speed.unknown");
        graphics.drawString(font, speedLine, INSET, bottom, WHITE, true);
        RemoteView.Pose pose = live ? RemoteView.pose(delta.getGameTimeDeltaPartialTick(false)) : null;
        Component altitude = pose == null ? Component.translatable("hud.create_rc.fpv.altitude.unknown")
                : Component.translatable("hud.create_rc.fpv.altitude", Math.round(pose.position().y));
        drawRight(graphics, font, altitude, width - INSET, bottom, WHITE);

        // Above the hotbar: the camera keys, when there is another camera to switch to.
        if (live && camera != null && camera.count() > 1) {
            Component hint = Component.translatable("hud.create_rc.fpv.switch",
                    FpvKeys.CAMERA_PREVIOUS.getTranslatedKeyMessage(), FpvKeys.CAMERA_NEXT.getTranslatedKeyMessage());
            graphics.drawString(font, hint, (width - font.width(hint)) / 2, height - 80, DIM, true);
        }
    }

    /** Thin corner brackets, as on an FPV monitor. */
    private static void frame(GuiGraphics graphics, int width, int height) {
        int length = 12;
        int left = MARGIN;
        int top = MARGIN;
        int right = width - MARGIN;
        int bottom = height - MARGIN;
        graphics.fill(left, top, left + length, top + 1, FRAME);
        graphics.fill(left, top, left + 1, top + length, FRAME);
        graphics.fill(right - length, top, right, top + 1, FRAME);
        graphics.fill(right - 1, top, right, top + length, FRAME);
        graphics.fill(left, bottom - 1, left + length, bottom, FRAME);
        graphics.fill(left, bottom - length, left + 1, bottom, FRAME);
        graphics.fill(right - length, bottom - 1, right, bottom, FRAME);
        graphics.fill(right - 1, bottom - length, right, bottom, FRAME);
    }

    private static void drawRight(GuiGraphics graphics, Font font, Component text, int right, int y, int colour) {
        graphics.drawString(font, text, right - font.width(text), y, colour, true);
    }

    private static String two(int value) {
        return String.format(Locale.ROOT, "%02d", value);
    }

    private static String stateKey(FpvSignal value) {
        return "hud.create_rc.fpv.state." + value.name().toLowerCase(Locale.ROOT);
    }

    private static int colourOf(FpvSignal value) {
        return switch (value) {
            case CONNECTED -> GREEN;
            case CONNECTING, LOADING, RECONNECTING -> AMBER;
            case CAMERA_UNAVAILABLE, CONNECTION_LOST, ENDED -> RED;
        };
    }
}
