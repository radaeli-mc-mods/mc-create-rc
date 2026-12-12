package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.hud.Anchor;
import com.radaeli.create_rc.fpv.hud.HudBox;
import com.radaeli.create_rc.fpv.hud.HudElement;
import com.radaeli.create_rc.fpv.hud.HudLayout;
import com.radaeli.create_rc.fpv.hud.HudPlacement;
import net.minecraft.client.gui.GuiGraphics;

/**
 * What one element of the FPV HUD shows this frame: the size of its drawing at scale 1, and the drawing itself, made
 * from (0, 0). The layout decides where it goes and how large ({@link #draw}); the drawing only gets the anchor it
 * hangs from, to align its lines.
 */
public record HudContent(int width, int height, Painter painter) {
    @FunctionalInterface
    public interface Painter {
        void paint(GuiGraphics graphics, Anchor anchor);
    }

    /** Draws this content where {@code layout} puts {@code element}, on or off. */
    public HudBox draw(GuiGraphics graphics, HudLayout layout, HudElement element) {
        HudPlacement placement = layout.placement(element);
        HudBox box = layout.resolve(element, width, height, graphics.guiWidth(), graphics.guiHeight());
        graphics.pose().pushPose();
        graphics.pose().translate(box.x(), box.y(), 0F);
        graphics.pose().scale(placement.scale(), placement.scale(), 1F);
        painter.paint(graphics, placement.anchor());
        graphics.pose().popPose();
        return box;
    }
}
