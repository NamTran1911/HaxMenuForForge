package com.nosaki.apochacks.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Shared HUD / ClickGUI drawing helpers for crisp outlined labels,
 * slate frosted cards, pills, and HudEditor alignment snap guides.
 */
public final class HudRenderer {
    public static final int SLATE_BG = 0xE60B0F17;      // #0B0F17 @ 90%
    public static final int SLATE_ELEVATED = 0xF0121824;
    public static final int SLATE_BORDER = 0xFF232C3D;  // #232C3D
    public static final int TEXT_PRIMARY = 0xFFF1F5F9;
    public static final int TEXT_MUTED = 0xFF94A3B8;
    public static final int AMBER_WARN = 0xFFF59E0B;

    private HudRenderer() {
    }

    public static void drawCard(GuiGraphics g, int x, int y, int w, int h, int bgArgb, int borderArgb) {
        g.fill(x, y, x + w, y + h, bgArgb);
        g.fill(x, y, x + w, y + 1, borderArgb);
        g.fill(x, y + h - 1, x + w, y + h, borderArgb);
        g.fill(x, y + 1, x + 1, y + h - 1, borderArgb);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, borderArgb);
    }

    public static void drawOutlinedText(GuiGraphics g, Font font, String text, int x, int y, int color) {
        int outline = 0xCC06090F;
        g.drawString(font, text, x - 1, y, outline, false);
        g.drawString(font, text, x + 1, y, outline, false);
        g.drawString(font, text, x, y - 1, outline, false);
        g.drawString(font, text, x, y + 1, outline, false);
        g.drawString(font, text, x, y, color, false);
    }

    public static void drawScaledOutlinedText(GuiGraphics g, Font font, String text, float x, float y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        drawOutlinedText(g, font, text, 0, 0, color);
        g.pose().popPose();
    }

    public static void drawPill(GuiGraphics g, int x, int y, int w, int h, float anim, int accentArgb) {
        int offBg = 0xFF1E293B;
        int bg = RenderBatch2D.lerpColor(offBg, accentArgb, anim);
        g.fill(x, y, x + w, y + h, bg);
        int knobSize = Math.max(2, h - 4);
        int travel = w - knobSize - 4;
        int kx = x + 2 + Math.round(travel * anim);
        g.fill(kx, y + 2, kx + knobSize, y + 2 + knobSize, 0xFFF8FAFC);
    }

    public static void drawSnapGrid(GuiGraphics g, int screenW, int screenH, int stepPx) {
        int gridColor = 0x2238BDF8;
        for (int x = 0; x < screenW; x += stepPx) {
            g.fill(x, 0, x + 1, screenH, gridColor);
        }
        for (int y = 0; y < screenH; y += stepPx) {
            g.fill(0, y, screenW, y + 1, gridColor);
        }
        int cx = screenW / 2;
        int cy = screenH / 2;
        g.fill(cx, 0, cx + 1, screenH, 0x5538BDF8);
        g.fill(0, cy, screenW, cy + 1, 0x5538BDF8);
    }

    public static int snapToGrid(int val, int stepPx) {
        return Math.round((float) val / stepPx) * stepPx;
    }

    public static void drawToast(GuiGraphics g, int screenW, int screenH, String text, float alpha) {
        if (text == null || text.isEmpty() || alpha <= 0.01f) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        int tw = com.nosaki.apochacks.gui.GuiDrawUtil.textWidth(font, text, false);
        int px = (screenW - tw) / 2 - 10;
        int py = screenH - 58;
        int bg = com.nosaki.apochacks.gui.GuiTheme.withAlpha(com.nosaki.apochacks.gui.GuiTheme.HUD_TARGET_BG, alpha);
        int brd = com.nosaki.apochacks.gui.GuiTheme.withAlpha(com.nosaki.apochacks.gui.GuiTheme.BORDER, alpha);
        int txt = com.nosaki.apochacks.gui.GuiTheme.withAlpha(com.nosaki.apochacks.gui.GuiTheme.TEXT_PRIMARY, alpha);
        com.nosaki.apochacks.gui.GuiDrawUtil.drawRoundedCard(g, px, py, tw + 20, 18,
                com.nosaki.apochacks.gui.GuiTheme.RADIUS_PILL, bg, brd);
        com.nosaki.apochacks.gui.GuiDrawUtil.drawText(g, font, text, px + 10, py + 5, txt, false);
    }
}
