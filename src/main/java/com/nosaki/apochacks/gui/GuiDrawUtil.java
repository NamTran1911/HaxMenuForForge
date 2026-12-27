package com.nosaki.apochacks.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.nosaki.apochacks.core.Category;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4f;

/**
 * High-precision anti-aliased rounded rectangle, border, circle, pill switch,
 * slider, minimalist monochrome vector icon, and clean font rendering utilities.
 * Uses pure POSITION_COLOR tessellated geometry (zero Oculus shader conflicts).
 */
public final class GuiDrawUtil {
    private static final int CORNER_SEGMENTS = 10;
    private static final Style STYLE_REGULAR = Style.EMPTY.withFont(GuiTheme.FONT_REGULAR);
    private static final Style STYLE_MEDIUM = Style.EMPTY.withFont(GuiTheme.FONT_MEDIUM);

    private GuiDrawUtil() {
    }

    public static float logicalHairline() {
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        if (scale <= 0.0) scale = 1.0;
        return (float) (1.0 / scale);
    }

    public static void fillRoundedRect(GuiGraphics g, float x, float y, float w, float h, float r, int argb) {
        if (w <= 0.0f || h <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        float rad = Math.max(0.0f, Math.min(r, Math.min(w, h) * 0.5f));
        float[] px = new float[(CORNER_SEGMENTS + 1) * 4];
        float[] py = new float[px.length];
        buildRoundedOutlinePoints(x, y, w, h, rad, px, py);

        // Compute soft AA feather width (~0.65 physical pixel)
        float aa = logicalHairline() * 0.65f;
        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // Solid interior fan
        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int n = px.length;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            buf.vertex(pose, cx, cy, 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, px[i], py[i], 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, px[j], py[j], 0.0f).color(red, green, blue, alpha).endVertex();
        }
        tess.end();

        // Anti-aliased 1px feathered skirt around rounded perimeter
        if (rad > 0.5f) {
            float[] opx = new float[n];
            float[] opy = new float[n];
            buildRoundedOutlinePoints(x - aa, y - aa, w + aa * 2.0f, h + aa * 2.0f, rad + aa, opx, opy);
            buf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i <= n; i++) {
                int idx = i % n;
                buf.vertex(pose, px[idx], py[idx], 0.0f).color(red, green, blue, alpha).endVertex();
                buf.vertex(pose, opx[idx], opy[idx], 0.0f).color(red, green, blue, 0).endVertex();
            }
            tess.end();
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /**
     * Draws a crisp rounded panel with fill AND hairline rounded border in one clean sequence.
     */
    public static void drawRoundedCard(GuiGraphics g, float x, float y, float w, float h,
                                       float radius, int fillArgb, int borderArgb) {
        if (((borderArgb >>> 24) & 0xFF) > 0) {
            fillRoundedRect(g, x, y, w, h, radius, fillArgb);
            drawRoundedBorder(g, x, y, w, h, radius, 1.0f, borderArgb);
        } else {
            fillRoundedRect(g, x, y, w, h, radius, fillArgb);
        }
    }

    public static void drawRoundedBorder(GuiGraphics g, float x, float y, float w, float h,
                                         float r, float thickness, int argb) {
        if (w <= 0.0f || h <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        float rad = Math.max(0.0f, Math.min(r, Math.min(w, h) * 0.5f));
        float t = Math.max(0.5f, thickness);
        float innerRad = Math.max(0.0f, rad - t);

        int n = (CORNER_SEGMENTS + 1) * 4;
        float[] ox = new float[n];
        float[] oy = new float[n];
        float[] ix = new float[n];
        float[] iy = new float[n];
        buildRoundedOutlinePoints(x, y, w, h, rad, ox, oy);
        buildRoundedOutlinePoints(x + t, y + t, w - t * 2.0f, h - t * 2.0f, innerRad, ix, iy);

        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        buf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= n; i++) {
            int idx = i % n;
            buf.vertex(pose, ox[idx], oy[idx], 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, ix[idx], iy[idx], 0.0f).color(red, green, blue, alpha).endVertex();
        }
        tess.end();

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /**
     * Left-side rounded panel helper (for the unified window sidebar).
     */
    public static void fillLeftRoundedRect(GuiGraphics g, float x, float y, float w, float h, float r, int argb) {
        if (w <= 0.0f || h <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        float rad = Math.max(0.0f, Math.min(r, Math.min(w, h) * 0.5f));
        int cornerPts = CORNER_SEGMENTS + 1;
        int n = cornerPts * 2 + 2;
        float[] px = new float[n];
        float[] py = new float[n];
        int k = 0;
        // Top-right sharp
        px[k] = x + w; py[k++] = y;
        // Bottom-right sharp
        px[k] = x + w; py[k++] = y + h;
        // Bottom-left arc (90 -> 180 deg)
        for (int i = 0; i <= CORNER_SEGMENTS; i++) {
            double ang = Math.PI * 0.5 + (Math.PI * 0.5) * i / CORNER_SEGMENTS;
            px[k] = x + rad + (float) Math.cos(ang) * rad;
            py[k++] = y + h - rad + (float) Math.sin(ang) * rad;
        }
        // Top-left arc (180 -> 270 deg)
        for (int i = 0; i <= CORNER_SEGMENTS; i++) {
            double ang = Math.PI + (Math.PI * 0.5) * i / CORNER_SEGMENTS;
            px[k] = x + rad + (float) Math.cos(ang) * rad;
            py[k++] = y + rad + (float) Math.sin(ang) * rad;
        }

        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            buf.vertex(pose, cx, cy, 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, px[i], py[i], 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, px[j], py[j], 0.0f).color(red, green, blue, alpha).endVertex();
        }
        tess.end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void fillCircle(GuiGraphics g, float cx, float cy, float radius, int argb) {
        if (radius <= 0.0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        int segs = 20;
        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;
        float aa = logicalHairline() * 0.6f;

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            buf.vertex(pose, cx, cy, 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, cx + (float) Math.cos(a0) * radius, cy + (float) Math.sin(a0) * radius, 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, cx + (float) Math.cos(a1) * radius, cy + (float) Math.sin(a1) * radius, 0.0f).color(red, green, blue, alpha).endVertex();
        }
        tess.end();

        // Outer soft AA ring
        buf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segs; i++) {
            double a = (Math.PI * 2.0 * i) / segs;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            buf.vertex(pose, cx + cos * radius, cy + sin * radius, 0.0f).color(red, green, blue, alpha).endVertex();
            buf.vertex(pose, cx + cos * (radius + aa), cy + sin * (radius + aa), 0.0f).color(red, green, blue, 0).endVertex();
        }
        tess.end();

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void drawLine(GuiGraphics g, float x0, float y0, float x1, float y1, float thickness, int argb) {
        if (((argb >>> 24) & 0xFF) == 0) return;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-4f) return;
        float invLen = (float) (1.0 / Math.sqrt(lenSq));
        float nx = -dy * invLen * thickness * 0.5f;
        float ny = dx * invLen * thickness * 0.5f;

        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.vertex(pose, x0 + nx, y0 + ny, 0.0f).color(red, green, blue, alpha).endVertex();
        buf.vertex(pose, x1 + nx, y1 + ny, 0.0f).color(red, green, blue, alpha).endVertex();
        buf.vertex(pose, x1 - nx, y1 - ny, 0.0f).color(red, green, blue, alpha).endVertex();
        buf.vertex(pose, x0 - nx, y0 - ny, 0.0f).color(red, green, blue, alpha).endVertex();
        tess.end();

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    public static void drawToggleSwitch(GuiGraphics g, float x, float y, float w, float h, float anim, float alphaMult) {
        int track = GuiTheme.withAlpha(GuiTheme.lerpColor(GuiTheme.TOGGLE_OFF_TRACK, GuiTheme.TOGGLE_ON_TRACK, anim), alphaMult);
        int knob = GuiTheme.withAlpha(GuiTheme.lerpColor(GuiTheme.TOGGLE_OFF_KNOB, GuiTheme.TOGGLE_ON_KNOB, anim), alphaMult);
        fillRoundedRect(g, x, y, w, h, h * 0.5f, track);
        float pad = 2.0f;
        float kr = (h - pad * 2.0f) * 0.5f;
        float kcx = x + pad + kr + (w - (pad + kr) * 2.0f) * anim;
        float kcy = y + h * 0.5f;
        fillCircle(g, kcx, kcy, kr, knob);
    }

    public static void drawSlider(GuiGraphics g, float x, float y, float w, float normalized,
                                  float thumbHoverAnim, float alphaMult) {
        float clamped = Math.max(0.0f, Math.min(1.0f, normalized));
        float trackH = 3.0f;
        float ty = y - trackH * 0.5f;
        fillRoundedRect(g, x, ty, w, trackH, trackH * 0.5f, GuiTheme.withAlpha(GuiTheme.SLIDER_TRACK, alphaMult));
        if (clamped > 0.005f) {
            fillRoundedRect(g, x, ty, Math.max(trackH, w * clamped), trackH, trackH * 0.5f,
                    GuiTheme.withAlpha(GuiTheme.SLIDER_FILL, alphaMult));
        }
        float thumbR = 4.0f + thumbHoverAnim * 1.4f;
        float tx = x + w * clamped;
        if (thumbHoverAnim > 0.05f) {
            fillCircle(g, tx, y, thumbR + 2.5f, GuiTheme.withAlpha(0x28FAFAFA, alphaMult * thumbHoverAnim));
        }
        fillCircle(g, tx, y, thumbR, GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alphaMult));
    }

    /**
     * Minimalist crisp monochrome vector icons for sidebar categories (no emojis).
     */
    public static void drawCategoryIcon(GuiGraphics g, Category cat, float cx, float cy, int color) {
        float t = 1.15f;
        switch (cat) {
            case COMBAT -> {
                // Crosshair
                drawLine(g, cx - 4.5f, cy, cx - 1.5f, cy, t, color);
                drawLine(g, cx + 1.5f, cy, cx + 4.5f, cy, t, color);
                drawLine(g, cx, cy - 4.5f, cx, cy - 1.5f, t, color);
                drawLine(g, cx, cy + 1.5f, cx, cy + 4.5f, t, color);
                drawRoundedBorder(g, cx - 3.5f, cy - 3.5f, 7.0f, 7.0f, 3.5f, 1.0f, color);
            }
            case MOVEMENT -> {
                // Forward chevron pair
                drawLine(g, cx - 3.5f, cy - 3.0f, cx - 0.5f, cy, t, color);
                drawLine(g, cx - 0.5f, cy, cx - 3.5f, cy + 3.0f, t, color);
                drawLine(g, cx + 0.5f, cy - 3.0f, cx + 3.5f, cy, t, color);
                drawLine(g, cx + 3.5f, cy, cx + 0.5f, cy + 3.0f, t, color);
            }
            case RENDER -> {
                // Minimal eye diamond
                drawLine(g, cx - 4.5f, cy, cx, cy - 3.0f, t, color);
                drawLine(g, cx, cy - 3.0f, cx + 4.5f, cy, t, color);
                drawLine(g, cx + 4.5f, cy, cx, cy + 3.0f, t, color);
                drawLine(g, cx, cy + 3.0f, cx - 4.5f, cy, t, color);
                fillCircle(g, cx, cy, 1.3f, color);
            }
            case WORLD -> {
                // Isometric cube outline
                drawLine(g, cx, cy - 4.2f, cx + 4.0f, cy - 2.0f, t, color);
                drawLine(g, cx + 4.0f, cy - 2.0f, cx + 4.0f, cy + 2.2f, t, color);
                drawLine(g, cx + 4.0f, cy + 2.2f, cx, cy + 4.4f, t, color);
                drawLine(g, cx, cy + 4.4f, cx - 4.0f, cy + 2.2f, t, color);
                drawLine(g, cx - 4.0f, cy + 2.2f, cx - 4.0f, cy - 2.0f, t, color);
                drawLine(g, cx - 4.0f, cy - 2.0f, cx, cy - 4.2f, t, color);
                drawLine(g, cx, cy, cx, cy + 4.2f, t, color);
                drawLine(g, cx, cy, cx - 3.8f, cy - 1.9f, t, color);
                drawLine(g, cx, cy, cx + 3.8f, cy - 1.9f, t, color);
            }
            case MISC -> {
                // Minimal 3-bar sliders glyph
                drawLine(g, cx - 4.0f, cy - 2.8f, cx + 4.0f, cy - 2.8f, t, color);
                drawLine(g, cx - 4.0f, cy, cx + 4.0f, cy, t, color);
                drawLine(g, cx - 4.0f, cy + 2.8f, cx + 4.0f, cy + 2.8f, t, color);
                fillCircle(g, cx - 1.5f, cy - 2.8f, 1.25f, color);
                fillCircle(g, cx + 1.8f, cy, 1.25f, color);
                fillCircle(g, cx - 0.5f, cy + 2.8f, 1.25f, color);
            }
        }
    }

    public static Component styled(String text, boolean medium) {
        if (!GuiTheme.USE_CUSTOM_TTF) {
            return Component.literal(text);
        }
        return Component.literal(text).withStyle(medium ? STYLE_MEDIUM : STYLE_REGULAR);
    }

    public static int textWidth(Font font, String text, boolean medium) {
        return font.width(styled(text, medium));
    }

    public static void drawText(GuiGraphics g, Font font, String text, float x, float y, int argb, boolean medium) {
        if (((argb >>> 24) & 0xFF) < 4) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.drawString(font, styled(text, medium), 0, 0, argb, false);
        g.pose().popPose();
    }

    public static void drawScaledText(GuiGraphics g, Font font, String text, float x, float y, float scale, int argb, boolean medium) {
        if (((argb >>> 24) & 0xFF) < 4) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, styled(text, medium), 0, 0, argb, false);
        g.pose().popPose();
    }

    public static void drawSpacedText(GuiGraphics g, Font font, String text, float x, float y, float scale, float tracking, int argb, boolean medium) {
        if (((argb >>> 24) & 0xFF) < 4) return;
        float cursor = x;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            drawScaledText(g, font, ch, cursor, y, scale, argb, medium);
            cursor += font.width(styled(ch, medium)) * scale + tracking;
        }
    }

    public static float measureSpacedText(Font font, String text, float scale, float tracking, boolean medium) {
        if (text == null || text.isEmpty()) return 0.0f;
        float w = 0.0f;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            w += font.width(styled(ch, medium)) * scale;
            if (i < text.length() - 1) w += tracking;
        }
        return w;
    }

    private static void buildRoundedOutlinePoints(float x, float y, float w, float h, float r,
                                                  float[] outX, float[] outY) {
        int k = 0;
        // Top-right (-90 -> 0)
        k = addArc(outX, outY, k, x + w - r, y + r, r, -Math.PI * 0.5, 0.0);
        // Bottom-right (0 -> 90)
        k = addArc(outX, outY, k, x + w - r, y + h - r, r, 0.0, Math.PI * 0.5);
        // Bottom-left (90 -> 180)
        k = addArc(outX, outY, k, x + r, y + h - r, r, Math.PI * 0.5, Math.PI);
        // Top-left (180 -> 270)
        addArc(outX, outY, k, x + r, y + r, r, Math.PI, Math.PI * 1.5);
    }

    private static int addArc(float[] outX, float[] outY, int k, float cx, float cy, float r,
                              double startRad, double endRad) {
        for (int i = 0; i <= CORNER_SEGMENTS; i++) {
            double a = startRad + (endRad - startRad) * i / CORNER_SEGMENTS;
            outX[k] = cx + (float) Math.cos(a) * r;
            outY[k] = cy + (float) Math.sin(a) * r;
            k++;
        }
        return k;
    }
}
