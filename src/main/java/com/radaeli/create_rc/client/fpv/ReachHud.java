package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.range.LinkRange;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Temporary goggles readout of the remote link: distance to the installation, the range the setup gives, and
 * whether the pilot's inputs are carried by it. A debug aid for the range work, to be replaced by the real HUD.
 *
 * <p>Shown while the remote view is open or bound goggles are worn, from the last status the server sent.
 */
public final class ReachHud {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "reach_debug");
    /** A status older than this is not shown: the server stopped sending it. */
    private static final int STALE_TICKS = 40;
    private static final int MARGIN = 4;
    private static final int PADDING = 3;

    @Nullable
    private static FpvPayloads.ReachStatus status;
    private static long receivedAt;

    private ReachHud() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(LAYER, ReachHud::render);
    }

    static void update(FpvPayloads.ReachStatus payload) {
        status = payload.visible() ? payload : null;
        receivedAt = gameTime();
    }

    static void clear() {
        status = null;
    }

    private static long gameTime() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? 0 : minecraft.player.tickCount;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        FpvPayloads.ReachStatus shown = status;
        if (shown == null || minecraft.player == null || minecraft.options.hideGui
                || Math.abs(gameTime() - receivedAt) > STALE_TICKS) {
            return;
        }
        if (!RemoteView.isOpen() && FpvGoggles.worn(minecraft.player).isEmpty()) {
            return;
        }
        List<Component> lines = List.of(distanceLine(shown), rangeLine(shown), linkLine(shown),
                Component.translatable("hud.create_rc.reach.receivers", shown.receivers(), shown.elsewhere()));
        Font font = minecraft.font;
        int width = 0;
        for (Component line : lines) {
            width = Math.max(width, font.width(line));
        }
        int height = lines.size() * (font.lineHeight + 1) - 1;
        graphics.fill(MARGIN, MARGIN, MARGIN + width + PADDING * 2, MARGIN + height + PADDING * 2, 0x90000000);
        int y = MARGIN + PADDING;
        for (Component line : lines) {
            graphics.drawString(font, line, MARGIN + PADDING, y, 0xFFFFFF, false);
            y += font.lineHeight + 1;
        }
    }

    private static Component distanceLine(FpvPayloads.ReachStatus shown) {
        if (!shown.sameDimension()) {
            return Component.translatable("hud.create_rc.reach.distance.elsewhere");
        }
        if (shown.distance() < 0) {
            return Component.translatable("hud.create_rc.reach.distance.unknown");
        }
        return Component.translatable("hud.create_rc.reach.distance",
                String.format(Locale.ROOT, "%.1f", shown.distance()));
    }

    private static Component rangeLine(FpvPayloads.ReachStatus shown) {
        LinkRange range = LinkRange.decode(shown.extension());
        return switch (range.kind()) {
            case NONE -> Component.translatable("hud.create_rc.reach.range.native", shown.nativeRange());
            case UNLIMITED -> Component.translatable("hud.create_rc.reach.range.unlimited");
            case BLOCKS -> Component.translatable("hud.create_rc.reach.range.blocks", range.blocks());
        };
    }

    private static Component linkLine(FpvPayloads.ReachStatus shown) {
        return Component.translatable(shown.routed()
                ? "hud.create_rc.reach.link.extended"
                : "hud.create_rc.reach.link.native");
    }
}
