package com.radaeli.create_rc.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Monochrome 7x7 icons in {@code textures/gui/rc_icons.png} (64x16 atlas on an 8x8 grid), tinted at draw
 * time so status tokens drive colour without duplicating PNG sprites.
 */
public final class RcGuiIcons {
    public static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "textures/gui/rc_icons.png");
    public static final int ATLAS_WIDTH = 64;
    public static final int ATLAS_HEIGHT = 16;
    public static final int ICON_SIZE = 7;

    public static final int CAMERA_U = 0;
    public static final int CAMERA_V = 0;
    public static final int CONTROLLER_U = 8;
    public static final int CONTROLLER_V = 0;
    public static final int LOCK_PRIVATE_U = 16;
    public static final int LOCK_PRIVATE_V = 0;
    public static final int GLOBE_PUBLIC_U = 24;
    public static final int GLOBE_PUBLIC_V = 0;
    public static final int USERS_SHARED_U = 32;
    public static final int USERS_SHARED_V = 0;
    public static final int SIGNAL_1_U = 40;
    public static final int SIGNAL_1_V = 0;
    public static final int SIGNAL_2_U = 48;
    public static final int SIGNAL_2_V = 0;
    public static final int SIGNAL_3_U = 56;
    public static final int SIGNAL_3_V = 0;
    public static final int SIGNAL_4_U = 0;
    public static final int SIGNAL_4_V = 8;
    public static final int PLAYER_U = 8;
    public static final int PLAYER_V = 8;

    private RcGuiIcons() {
    }

    public static void blit(GuiGraphics graphics, int u, int v, int x, int y, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0F;
        float r = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(r, g, b, a);
        graphics.blit(ATLAS, x, y, u, v, ICON_SIZE, ICON_SIZE, ATLAS_WIDTH, ATLAS_HEIGHT);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws a 1px outline rectangle using {@link GuiGraphics#fill}. */
    public static void drawBorder(GuiGraphics graphics, int left, int top, int right, int bottom, int colour) {
        graphics.fill(left, top, right, top + 1, colour);
        graphics.fill(left, bottom - 1, right, bottom, colour);
        graphics.fill(left, top, left + 1, bottom, colour);
        graphics.fill(right - 1, top, right, bottom, colour);
    }
}
