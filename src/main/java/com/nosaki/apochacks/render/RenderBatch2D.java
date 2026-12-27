package com.nosaki.apochacks.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * Single-batch 2D geometry renderer using QUADS + POSITION_COLOR.
 * Renders all ESP wireframes, rotated thick lines, corner boxes, health bars,
 * filled rects, and threat arrows in one GPU draw call for crisp 2K/H.264 readability.
 */
public final class RenderBatch2D {
    private static final RenderBatch2D INSTANCE = new RenderBatch2D();

    private BufferBuilder buffer;
    private Matrix4f pose;
    private boolean building = false;
    private int quadCount = 0;

    private RenderBatch2D() {
    }

    public static RenderBatch2D getInstance() {
        return INSTANCE;
    }

    /**
     * Returns GUI-scale-aware line thickness in logical pixels corresponding to target physical pixels.
     */
    public static float logicalThickness(float targetPhysicalPx) {
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        if (guiScale <= 0.0) guiScale = 1.0;
        return (float) Math.max(0.5, targetPhysicalPx / guiScale);
    }

    public void begin(Matrix4f pose) {
        if (buffer != null && building) {
            BufferBuilder.RenderedBuffer pending = buffer.endOrDiscardIfEmpty();
            if (pending != null) {
                pending.release();
            }
        }
        this.pose = pose;
        this.buffer = Tesselator.getInstance().getBuilder();
        this.buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        this.building = true;
        this.quadCount = 0;
    }

    public void end() {
        if (!building) {
            return;
        }
        building = false;
        if (quadCount == 0) {
            buffer.end();
            return;
        }
        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            Tesselator.getInstance().end();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }

    public int getLastQuadCount() {
        return quadCount;
    }

    public void rect(float x, float y, float w, float h, int argb) {
        if (!building || w <= 0.0f || h <= 0.0f) return;
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) return;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        float x2 = x + w;
        float y2 = y + h;
        buffer.vertex(pose, x, y2, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, x2, y2, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, x2, y, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, x, y, 0.0f).color(r, g, b, a).endVertex();
        quadCount++;
    }

    public void rectOutline(float x, float y, float w, float h, float t, int argb) {
        rect(x, y, w, t, argb);
        rect(x, y + h - t, w, t, argb);
        rect(x, y + t, t, Math.max(0.0f, h - 2 * t), argb);
        rect(x + w - t, y + t, t, Math.max(0.0f, h - 2 * t), argb);
    }

    public void cornerBox(float x0, float y0, float x1, float y1, float t, float cornerRatio, int argb) {
        float w = x1 - x0;
        float h = y1 - y0;
        if (w <= 1.0f || h <= 1.0f) return;
        float cw = Math.max(2.0f, w * cornerRatio);
        float ch = Math.max(2.0f, h * cornerRatio);

        // Top-left
        rect(x0, y0, cw, t, argb);
        rect(x0, y0, t, ch, argb);
        // Top-right
        rect(x1 - cw, y0, cw, t, argb);
        rect(x1 - t, y0, t, ch, argb);
        // Bottom-left
        rect(x0, y1 - t, cw, t, argb);
        rect(x0, y1 - ch, t, ch, argb);
        // Bottom-right
        rect(x1 - cw, y1 - t, cw, t, argb);
        rect(x1 - t, y1 - ch, t, ch, argb);
    }

    public void line(float x0, float y0, float x1, float y1, float thickness, int argb) {
        if (!building) return;
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) return;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-4f) return;
        float invLen = (float) (1.0 / Math.sqrt(lenSq));
        float half = thickness * 0.5f;
        float nx = -dy * invLen * half;
        float ny = dx * invLen * half;

        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        buffer.vertex(pose, x0 + nx, y0 + ny, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, x1 + nx, y1 + ny, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, x1 - nx, y1 - ny, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, x0 - nx, y0 - ny, 0.0f).color(r, g, b, a).endVertex();
        quadCount++;
    }

    /**
     * Draws a crisp directional triangle arrow as a degenerate quad (zero extra draw call).
     */
    public void arrow(float cx, float cy, float angleRad, float size, int argb) {
        if (!building) return;
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) return;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        float cos = (float) Math.cos(angleRad);
        float sin = (float) Math.sin(angleRad);

        float tipX = cx + cos * size;
        float tipY = cy + sin * size;
        float baseX = cx - cos * (size * 0.65f);
        float baseY = cy - sin * (size * 0.65f);
        float sideX = -sin * (size * 0.62f);
        float sideY = cos * (size * 0.62f);

        float lx = baseX + sideX;
        float ly = baseY + sideY;
        float rx = baseX - sideX;
        float ry = baseY - sideY;

        buffer.vertex(pose, tipX, tipY, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, lx, ly, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, rx, ry, 0.0f).color(r, g, b, a).endVertex();
        buffer.vertex(pose, tipX, tipY, 0.0f).color(r, g, b, a).endVertex();
        quadCount++;
    }

    public void healthBarVertical(float x, float y0, float y1, float width, float ratio, int colorArgb) {
        float h = y1 - y0;
        if (h <= 1.0f) return;
        float clamped = Math.max(0.0f, Math.min(1.0f, ratio));
        float fillH = h * clamped;
        rect(x - 1.0f, y0 - 1.0f, width + 2.0f, h + 2.0f, 0xCC0B0F17);
        rect(x, y1 - fillH, width, fillH, colorArgb);
    }

    public static int lerpColor(int argbA, int argbB, float t) {
        float c = Math.max(0.0f, Math.min(1.0f, t));
        int a = (int) (((argbA >>> 24) & 0xFF) + (((argbB >>> 24) & 0xFF) - ((argbA >>> 24) & 0xFF)) * c);
        int r = (int) (((argbA >>> 16) & 0xFF) + (((argbB >>> 16) & 0xFF) - ((argbA >>> 16) & 0xFF)) * c);
        int g = (int) (((argbA >>> 8) & 0xFF) + (((argbB >>> 8) & 0xFF) - ((argbA >>> 8) & 0xFF)) * c);
        int b = (int) ((argbA & 0xFF) + ((argbB & 0xFF) - (argbA & 0xFF)) * c);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int healthColor(float ratio) {
        if (ratio >= 0.5f) {
            return lerpColor(0xFFFACC15, 0xFF22C55E, (ratio - 0.5f) * 2.0f);
        }
        return lerpColor(0xFFEF4444, 0xFFFACC15, ratio * 2.0f);
    }
}
