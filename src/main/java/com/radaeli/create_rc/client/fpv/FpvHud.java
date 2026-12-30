package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.gps.GpsReadout;
import com.radaeli.create_rc.fpv.gps.GpsTrack;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.radaeli.create_rc.client.RcGuiIcons;
import com.radaeli.create_rc.fpv.EchoLatency;
import com.radaeli.create_rc.fpv.FpvSignal;
import com.radaeli.create_rc.fpv.StreamCoverage;
import com.radaeli.create_rc.fpv.hud.HudElement;
import com.radaeli.create_rc.fpv.hud.HudLayout;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.range.SignalNoise;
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

import java.util.UUID;

/**
 * The FPV HUD (PRD 12) and the signal screen, from what the server says about the session ({@link
 * FpvPayloads.Status}) and what the client itself measures.
 *
 * <p>Default layout, after the concept mockup (plan D10): camera and state top left, latency and link top right,
 * the mode in the middle, speed and altitude in the bottom corners, the camera keys above the hotbar. Each of these
 * blocks ({@link FpvHudElements}) is an element the player can turn off, move and scale ({@link HudEditorScreen},
 * {@link HudLayout}); the frame, the signal screen and the goggles' curtain are not. Every value is
 * real: latency is an echo through the FPV channel ({@link EchoLatency}), the link is the share of the streamed
 * area that arrived ({@link StreamCoverage}), speed is the sublevel's rigid body, altitude is the lens's height.
 *
 * <p>The signal screen is the fixed transition into every view: it covers the player's own view for at least the
 * time the server asks ({@link FpvPayloads.Status#transitionMillis()}), and for longer while the session waits
 * for an image: connecting, loading, or reconnecting. The minimum applies when a session appears only, so a
 * short gap in a view already shown never covers it for that long. Its background is a faint static, constant
 * and unrelated to the connection's quality: an exception to PRD 12.3 approved by the user on 2026-12-06,
 * limited to a screen that shows no image. Out of range ({@link FpvSignal#SIGNAL_LOST}) the screen is full static
 * with a "no signal" plate. The live image is altered only by the interference of the degradation zone
 * ({@link SignalNoise}).
 */
public final class FpvHud {
    private static final ResourceLocation HUD_LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_hud");
    private static final ResourceLocation SIGNAL_LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "fpv_signal");
    private static final ResourceLocation SPECKLE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "dynamic/fpv_interference");
    private static final ResourceLocation STATIC_TEXTURE = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "dynamic/fpv_static");

    /** Without a status for this long, the server stopped talking about the session: it is dropped. */
    private static final long STALE_MILLIS = 3_000;
    private static final long LOST_MESSAGE_MILLIS = 3_000;
    private static final long FOV_MESSAGE_MILLIS = 2_000;
    private static final int COVERAGE_INTERVAL_TICKS = 10;

    private static final int TEXT_PRIMARY = FpvHudElements.TEXT_PRIMARY;
    private static final int TEXT_MUTED = FpvHudElements.TEXT_MUTED;
    private static final int AMBER = FpvHudElements.AMBER;
    private static final int RED = FpvHudElements.RED;
    private static final int FRAME = 0xB3D68A62;
    private static final int FRAME_SHADOW = 0x7A120C0A;
    private static final int SIGNAL_PLATE_BG = 0xDC141110;
    private static final int SIGNAL_PLATE_BORDER = 0xFF362C27;
    /* The goggles coming down in first person. */
    private static final int RIM_DARK = 0xFF1C1714;
    private static final int RIM_EDGE = 0xFF8A5A40;
    private static final int CURTAIN_RIM = 5;
    private static final int CURTAIN_SHADOW = 16;
    private static final int MARGIN = 6;
    /** Where the lost-connection message sits below the top edge. */
    private static final int INSET = 10;

    private static final int NOISE_WIDTH = 192;
    private static final int NOISE_HEIGHT = 108;
    /** Grey levels of the static: dark and close together, so it reads as a faint background. */
    private static final int NOISE_BASE = 14;
    private static final int NOISE_SPREAD = 26;
    /** Grey levels of the full static of a lost signal: the whole range, as on a receiver with no carrier. */
    private static final int LOST_NOISE_BASE = 20;
    private static final int LOST_NOISE_SPREAD = 200;

    @Nullable
    private static UUID session;
    private static FpvSignal signal = FpvSignal.ENDED;
    private static float speed = -1F;
    private static boolean piloting;
    private static long statusAt;
    /** Until then the transition into the current session stays up, even with the image ready. */
    private static long transitionUntil;
    /** The player turned FPV off: what the server still says about that session is not shown. */
    private static boolean dismissed;
    private static long lostUntil;
    private static long fovMessageUntil;
    private static int linkPercent = -1;
    /** The antenna link (phase 10): quality 0..100, bars 0..4, inside the degradation zone, out of range. */
    private static int antennaQuality = 100;
    private static int antennaBars = 4;
    private static boolean antennaWarning;
    private static boolean outOfRange;
    private static String unitName = "";
    /** The interference drawn over the live image, eased so it swells and fades instead of jumping. */
    private static float interference;
    private static int coverageCountdown;
    private static final EchoLatency LATENCY = new EchoLatency();
    private static final GpsTrack GPS = new GpsTrack();

    @Nullable
    private static DynamicTexture noise;
    @Nullable
    private static DynamicTexture speckle;
    private static int speckleFrame;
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
                FovOverrides.clear();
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
            GPS.reset();
            FovOverrides.clear();
            linkPercent = -1;
            transitionUntil = Util.getMillis() + payload.transitionMillis();
        }
        session = payload.session();
        signal = next;
        speed = payload.speed();
        piloting = payload.piloting();
        antennaQuality = payload.linkQuality();
        antennaBars = payload.linkBars();
        antennaWarning = payload.linkWarning();
        outOfRange = payload.outOfRange();
        GPS.update(payload.gps());
        unitName = payload.unitName();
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
        FovOverrides.clear();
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
        FovOverrides.clear();
    }

    /**
     * The antenna link's bars (0..4) of the player's FPV session, for the screen on the transmitter's lid; -1
     * without a session. Without an antenna the link is Create's native range, shown as full while it holds.
     */
    public static int antennaBars() {
        if (session == null) {
            return -1;
        }
        return outOfRange ? 0 : antennaBars;
    }

    /** Whether the server reports an FPV session of this player that is not over. */
    public static boolean hasSession() {
        return session != null;
    }

    /** Whether the signal screen replaces the player's own view now. */
    public static boolean coversView() {
        // A missing camera gives the player's own view back at once (PRD 15.3), in the transition too.
        if (session == null || signal == FpvSignal.CAMERA_UNAVAILABLE) {
            return false;
        }
        return signal.coversView() || Util.getMillis() < transitionUntil
                || signal == FpvSignal.CONNECTED && !RemoteView.isReady();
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

    /**
     * The signal screen, or, while the local player's goggles move, the part of it the goggles cover: the screen
     * comes down from the top with them and goes back up with them (first-person half of the goggles motion).
     */
    private static void renderSignal(GuiGraphics graphics, DeltaTracker delta) {
        float curtain = GogglesPoses.ownCurtain();
        boolean covers = coversView();
        if (curtain < 0F || curtain >= 1F && covers) {
            if (covers) {
                drawSignal(graphics);
            } else if (session != null) {
                drawInterference(graphics);
            }
            return;
        }
        if (curtain >= 1F && session != null) {
            // The goggles are over the eyes and the live image is behind them; near the range limit it breaks up.
            drawInterference(graphics);
            return;
        }
        if (curtain > 0F) {
            drawCurtain(graphics, curtain);
        }
    }

    /** The goggles' screen down to {@code curtain} of the height, moving with them, and their lower rim. */
    private static void drawCurtain(GuiGraphics graphics, float curtain) {
        Minecraft minecraft = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int edge = Math.round(height * curtain);
        graphics.enableScissor(0, 0, width, edge);
        graphics.fill(0, 0, width, edge, 0xFF000000);
        if (updateNoise(minecraft, signal == FpvSignal.SIGNAL_LOST)) {
            graphics.blit(STATIC_TEXTURE, 0, edge - height, width, height, 0F, 0F, NOISE_WIDTH, NOISE_HEIGHT,
                    NOISE_WIDTH, NOISE_HEIGHT);
        }
        graphics.disableScissor();
        // The rim, with the nose bridge in the middle, and its shadow on the world below.
        int bridge = Math.max(8, width / 24);
        graphics.fillGradient(0, edge, width, edge + CURTAIN_SHADOW, 0x70000000, 0x00000000);
        graphics.fill(0, edge - CURTAIN_RIM, width, edge, RIM_DARK);
        graphics.fill(width / 2 - bridge, edge - CURTAIN_RIM, width / 2 + bridge, edge + CURTAIN_RIM / 2, RIM_DARK);
        graphics.fill(0, edge - CURTAIN_RIM, width, edge - CURTAIN_RIM + 1, RIM_EDGE);
    }

    private static void drawSignal(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        boolean lost = signal == FpvSignal.SIGNAL_LOST;
        graphics.fill(0, 0, width, height, 0xFF000000);
        if (updateNoise(minecraft, lost)) {
            graphics.blit(STATIC_TEXTURE, 0, 0, width, height, 0F, 0F, NOISE_WIDTH, NOISE_HEIGHT, NOISE_WIDTH,
                    NOISE_HEIGHT);
        }
        Font font = minecraft.font;
        int accent = lost ? RED : AMBER;
        // A lost signal is not progressing: its title has no moving dots, and says why under it.
        Component title = lost ? Component.translatable(FpvHudElements.stateKey(signal))
                : Component.translatable(FpvHudElements.stateKey(
                        signal == FpvSignal.CONNECTED ? FpvSignal.CONNECTING : signal))
                        .append(".".repeat((int) (Util.getMillis() / 400L % 4L)));
        Component reason = lost ? Component.translatable("hud.create_rc.fpv.out_of_range") : null;
        Component exit = Component.translatable("hud.create_rc.fpv.exit", FpvKeys.TOGGLE.getTranslatedKeyMessage());
        int textW = Math.max(font.width(title), font.width(exit));
        if (reason != null) {
            textW = Math.max(textW, font.width(reason));
        }
        int lines = reason == null ? 2 : 3;
        int plateW = Math.max(180, textW + 28);
        int plateH = font.lineHeight * lines + 14 + (lines - 1) * 4;
        int left = (width - plateW) / 2;
        int top = (height - plateH) / 2;
        graphics.fill(left, top, left + plateW, top + plateH, SIGNAL_PLATE_BG);
        RcGuiIcons.drawBorder(graphics, left, top, left + plateW, top + plateH, SIGNAL_PLATE_BORDER);
        graphics.fill(left, top, left + 2, top + plateH, accent);
        int textY = top + 7;
        graphics.drawString(font, title, (width - font.width(title)) / 2, textY, accent, true);
        if (reason != null) {
            textY += font.lineHeight + 4;
            graphics.drawString(font, reason, (width - font.width(reason)) / 2, textY, TEXT_PRIMARY, true);
        }
        graphics.drawString(font, exit, (width - font.width(exit)) / 2, textY + font.lineHeight + 4, TEXT_MUTED, true);
    }

    /**
     * Interference over the live image inside the antenna's degradation zone: white speckles and torn lines whose
     * amount follows the link quality ({@link SignalNoise}). Real signal, not decoration: nothing is drawn while
     * the link is clear.
     */
    private static void drawInterference(GuiGraphics graphics) {
        float target = signal == FpvSignal.CONNECTED && !outOfRange ? SignalNoise.amount(antennaQuality / 100F) : 0F;
        interference += (target - interference) * 0.15F;
        if (interference < 0.02F) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!updateSpeckle(minecraft, interference)) {
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        RenderSystem.enableBlend();
        graphics.setColor(1F, 1F, 1F, Math.min(1F, 0.2F + interference * 0.8F));
        graphics.blit(SPECKLE_TEXTURE, 0, 0, width, height, 0F, 0F, NOISE_WIDTH, NOISE_HEIGHT, NOISE_WIDTH,
                NOISE_HEIGHT);
        graphics.setColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }

    /**
     * Speckles for {@link #drawInterference}: transparent everywhere but a share of pixels that grows with
     * {@code amount}, plus a few torn horizontal lines. A new frame every other frame.
     */
    private static boolean updateSpeckle(Minecraft minecraft, float amount) {
        DynamicTexture texture = speckle;
        if (texture == null) {
            texture = new DynamicTexture(NOISE_WIDTH, NOISE_HEIGHT, false);
            minecraft.getTextureManager().register(SPECKLE_TEXTURE, texture);
            speckle = texture;
        }
        NativeImage pixels = texture.getPixels();
        if (pixels == null) {
            return false;
        }
        if ((speckleFrame++ & 1) == 0) {
            float density = amount * 0.9F;
            int tears = Math.round(amount * 8F);
            int[] tearRows = new int[tears];
            for (int i = 0; i < tears; i++) {
                tearRows[i] = NOISE_RANDOM.nextInt(NOISE_HEIGHT);
            }
            for (int y = 0; y < NOISE_HEIGHT; y++) {
                boolean torn = false;
                for (int row : tearRows) {
                    torn |= row == y;
                }
                for (int x = 0; x < NOISE_WIDTH; x++) {
                    int pixel = 0;
                    if (torn ? NOISE_RANDOM.nextFloat() < 0.7F : NOISE_RANDOM.nextFloat() < density) {
                        int grey = 150 + NOISE_RANDOM.nextInt(106);
                        int alpha = torn ? 140 + NOISE_RANDOM.nextInt(80) : 90 + NOISE_RANDOM.nextInt(166);
                        // NativeImage is ABGR.
                        pixel = alpha << 24 | grey << 16 | grey << 8 | grey;
                    }
                    pixels.setPixelRGBA(x, y, pixel);
                }
            }
            texture.upload();
        }
        return true;
    }

    /**
     * Draws a new frame of static every other frame, faint behind the transition or {@code full} for a lost signal.
     * Returns whether the texture is usable.
     */
    private static boolean updateNoise(Minecraft minecraft, boolean full) {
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
                    int grey = lift + (full ? LOST_NOISE_BASE + NOISE_RANDOM.nextInt(LOST_NOISE_SPREAD)
                            : NOISE_BASE + NOISE_RANDOM.nextInt(NOISE_SPREAD));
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
        // The HUD is inside the goggles: it shows once they are over the eyes.
        if (minecraft.options.hideGui || minecraft.player == null || GogglesPoses.holdsOwnView()) {
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (session == null) {
            if (Util.getMillis() < lostUntil) {
                Font font = minecraft.font;
                Component lost = Component.translatable(FpvHudElements.stateKey(FpvSignal.CONNECTION_LOST));
                graphics.drawString(font, lost, (width - font.width(lost)) / 2, INSET, RED, true);
            }
            return;
        }
        frame(graphics, width, height);
        // The editor draws the elements itself, over the same view.
        if (minecraft.screen instanceof HudEditorScreen) {
            return;
        }
        HudLayout layout = HudLayoutStore.get();
        FpvHudElements.Readout readout = readout(delta.getGameTimeDeltaPartialTick(false));
        for (HudElement element : HudElement.values()) {
            if (!layout.enabled(element)) {
                continue;
            }
            HudContent content = FpvHudElements.of(element, readout, false, width);
            if (content != null) {
                content.draw(graphics, layout, element);
            }
        }
    }

    /** The values the HUD's elements show this frame; only while there is a session. */
    static FpvHudElements.Readout readout(float partialTick) {
        long now = Util.getMillis();
        FpvPayloads.CameraView camera = RemoteView.camera();
        boolean live = signal == FpvSignal.CONNECTED && !coversView();
        FpvSignal shown = signal == FpvSignal.CONNECTED && !live ? FpvSignal.CONNECTING : signal;
        RemoteView.Pose pose = live ? RemoteView.pose(partialTick) : null;
        boolean fovOwn = camera != null && FovOverrides.get(camera.cameraId()) != null;
        if (pose != null) {
            Vector3f forward = pose.rotation().transform(new Vector3f(0F, 0F, -1F));
            Vector3f up = pose.rotation().transform(new Vector3f(0F, 1F, 0F));
            GPS.heading(GpsReadout.heading(forward.x, forward.y, forward.z, up.x, up.y, up.z));
        }
        Player player = Minecraft.getInstance().player;
        return new FpvHudElements.Readout(unitName, camera, shown, live, piloting, LATENCY.millis(now), linkPercent,
                outOfRange, antennaQuality, antennaBars, antennaWarning, speed, pose == null ? null : pose.position().y,
                now < fovMessageUntil, fovOwn, Math.round(RemoteView.fov()), now, GPS.view(),
                player == null ? null : player.getPosition(partialTick));
    }

    /** Thin copper corner brackets with a subtle 1px shadow, as on an FPV monitor. */
    private static void frame(GuiGraphics graphics, int width, int height) {
        int length = 12;
        int left = MARGIN;
        int top = MARGIN;
        int right = width - MARGIN;
        int bottom = height - MARGIN;
        drawBrackets(graphics, left + 1, top + 1, right + 1, bottom + 1, length, FRAME_SHADOW);
        drawBrackets(graphics, left, top, right, bottom, length, FRAME);
    }

    private static void drawBrackets(GuiGraphics graphics, int left, int top, int right, int bottom, int length,
                                     int colour) {
        graphics.fill(left, top, left + length, top + 1, colour);
        graphics.fill(left, top, left + 1, top + length, colour);
        graphics.fill(right - length, top, right, top + 1, colour);
        graphics.fill(right - 1, top, right, top + length, colour);
        graphics.fill(left, bottom - 1, left + length, bottom, colour);
        graphics.fill(left, bottom - length, left + 1, bottom, colour);
        graphics.fill(right - length, bottom - 1, right, bottom, colour);
        graphics.fill(right - 1, bottom - length, right, bottom, colour);
    }
}
