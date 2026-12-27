package com.nosaki.apochacks.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import org.joml.Matrix4f;

/**
 * Aspect-ratio-preserving linear-filtered renderer for assets/apochacks/textures/gui/nosa_logo.png
 * (native optimized dimensions: 227x256 RGBA). Falls back cleanly to a monochrome "NP" monogram
 * if the texture fails to load so the missing checkerboard can never appear on video.
 */
public final class LogoRenderer {
    public static final int NATIVE_WIDTH = 227;
    public static final int NATIVE_HEIGHT = 256;
    private static final float ASPECT = (float) NATIVE_WIDTH / (float) NATIVE_HEIGHT;

    private static boolean filterApplied = false;
    private static boolean textureAvailable = true;

    private LogoRenderer() {
    }

    public static void drawAspectFit(GuiGraphics g, float boxX, float boxY, float boxW, float boxH, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        TextureManager tm = mc.getTextureManager();
        AbstractTexture tex = tm.getTexture(GuiTheme.LOGO_TEXTURE);

        if (tex == null || tex == MissingTextureAtlasSprite.getTexture()) {
            textureAvailable = false;
        } else {
            textureAvailable = true;
            if (!filterApplied) {
                tex.setFilter(true, false); // linear blur, no mipmaps for razor-sharp small GUI sizes
                filterApplied = true;
            }
        }

        if (!textureAvailable) {
            drawFallbackMonogram(g, boxX, boxY, boxW, boxH, alpha);
            return;
        }

        float drawW = boxW;
        float drawH = drawW / ASPECT;
        if (drawH > boxH) {
            drawH = boxH;
            drawW = drawH * ASPECT;
        }
        float dx = boxX + (boxW - drawW) * 0.5f;
        float dy = boxY + (boxH - drawH) * 0.5f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GuiTheme.LOGO_TEXTURE);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.vertex(pose, dx, dy + drawH, 0.0f).uv(0.0f, 1.0f).color(255, 255, 255, 255).endVertex();
        buf.vertex(pose, dx + drawW, dy + drawH, 0.0f).uv(1.0f, 1.0f).color(255, 255, 255, 255).endVertex();
        buf.vertex(pose, dx + drawW, dy, 0.0f).uv(1.0f, 0.0f).color(255, 255, 255, 255).endVertex();
        buf.vertex(pose, dx, dy, 0.0f).uv(0.0f, 0.0f).color(255, 255, 255, 255).endVertex();
        tess.end();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private static void drawFallbackMonogram(GuiGraphics g, float x, float y, float w, float h, float alpha) {
        float size = Math.min(w, h);
        float dx = x + (w - size) * 0.5f;
        float dy = y + (h - size) * 0.5f;
        GuiDrawUtil.drawRoundedCard(g, dx, dy, size, size, 6.0f,
                GuiTheme.withAlpha(GuiTheme.CARD_BG, alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER, alpha));
        Font font = Minecraft.getInstance().font;
        String text = "NP";
        float scale = Math.max(0.55f, size / 24.0f);
        float tw = font.width(text) * scale;
        float th = font.lineHeight * scale;
        GuiDrawUtil.drawScaledText(g, font, text,
                dx + (size - tw) * 0.5f,
                dy + (size - th) * 0.5f + 0.5f,
                scale,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha),
                true);
    }

    public static void resetFilterCache() {
        filterApplied = false;
    }
}
