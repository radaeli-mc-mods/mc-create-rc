package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Round and slanted shapes for the HUD with clean edges: drawn as geometry at the screen's own resolution, their edge
 * fading over one pixel of the screen, instead of being made of squares. Coordinates are GUI pixels under the
 * current pose, which may be moved and scaled but not turned.
 */
final class SmoothShapes {
    private static final int SEGMENTS = 96;
    private static final float[] SIN = new float[SEGMENTS + 1];
    private static final float[] COS = new float[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = 2 * Math.PI * i / SEGMENTS;
            SIN[i] = (float) Math.sin(angle);
            COS[i] = (float) Math.cos(angle);
        }
    }

    private SmoothShapes() {
    }

    /** The size of one pixel of the screen under the current pose. */
    static float pixel(GuiGraphics graphics) {
        double scale = Minecraft.getInstance().getWindow().getGuiScale() * graphics.pose().last().pose().m00();
        return scale <= 0 ? 1F : (float) (1 / scale);
    }

    /** {@code at} moved to the nearest whole pixel of the screen, so that text and icons drawn there stay sharp. */
    static float snap(double at, float pixel) {
        return Math.round(at / pixel) * pixel;
    }

    static void disc(GuiGraphics graphics, float x, float y, float radius, int colour) {
        float half = pixel(graphics) / 2;
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        band(buffer, pose, x, y, 0, radius - half, colour, colour);
        band(buffer, pose, x, y, radius - half, radius + half, colour, clear(colour));
        graphics.flush();
    }

    /** A circle of {@code radius} to the middle of its line. */
    static void ring(GuiGraphics graphics, float x, float y, float radius, float thickness, int colour) {
        float half = pixel(graphics) / 2;
        float inner = radius - thickness / 2;
        float outer = radius + thickness / 2;
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        band(buffer, pose, x, y, inner - half, inner + half, clear(colour), colour);
        band(buffer, pose, x, y, inner + half, outer - half, colour, colour);
        band(buffer, pose, x, y, outer - half, outer + half, colour, clear(colour));
        graphics.flush();
    }

    /** A triangle, its corners counterclockwise as seen on the screen. */
    static void triangle(GuiGraphics graphics, float x1, float y1, float x2, float y2, float x3, float y3, int colour) {
        float fade = pixel(graphics);
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        buffer.addVertex(pose, x1, y1, 0).setColor(colour);
        buffer.addVertex(pose, x2, y2, 0).setColor(colour);
        buffer.addVertex(pose, x3, y3, 0).setColor(colour);
        buffer.addVertex(pose, x3, y3, 0).setColor(colour);
        edge(buffer, pose, x1, y1, x2, y2, fade, colour);
        edge(buffer, pose, x2, y2, x3, y3, fade, colour);
        edge(buffer, pose, x3, y3, x1, y1, fade, colour);
        graphics.flush();
    }

    /** The fading rim outside one side of a counterclockwise shape. */
    private static void edge(VertexConsumer buffer, Matrix4f pose, float x1, float y1, float x2, float y2, float fade,
                             int colour) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1e-4F) {
            return;
        }
        float nx = -dy / length * fade;
        float ny = dx / length * fade;
        buffer.addVertex(pose, x1, y1, 0).setColor(colour);
        buffer.addVertex(pose, x1 + nx, y1 + ny, 0).setColor(clear(colour));
        buffer.addVertex(pose, x2 + nx, y2 + ny, 0).setColor(clear(colour));
        buffer.addVertex(pose, x2, y2, 0).setColor(colour);
    }

    /** What lies between two radii, from one colour to the other. */
    private static void band(VertexConsumer buffer, Matrix4f pose, float x, float y, float inner, float outer,
                             int innerColour, int outerColour) {
        if (outer <= inner) {
            return;
        }
        for (int i = 0; i < SEGMENTS; i++) {
            buffer.addVertex(pose, x + SIN[i] * outer, y - COS[i] * outer, 0).setColor(outerColour);
            buffer.addVertex(pose, x + SIN[i] * inner, y - COS[i] * inner, 0).setColor(innerColour);
            buffer.addVertex(pose, x + SIN[i + 1] * inner, y - COS[i + 1] * inner, 0).setColor(innerColour);
            buffer.addVertex(pose, x + SIN[i + 1] * outer, y - COS[i + 1] * outer, 0).setColor(outerColour);
        }
    }

    private static int clear(int colour) {
        return colour & 0xFFFFFF;
    }
}
