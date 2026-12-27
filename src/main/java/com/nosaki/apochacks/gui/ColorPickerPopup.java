package com.nosaki.apochacks.gui;

import com.nosaki.apochacks.core.settings.ColorSetting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.Locale;

/**
 * Monochrome-framed HSB + Hex color picker popover for OreESP / HostileESP color overrides.
 */
public class ColorPickerPopup {
    public static final int WIDTH = 158;
    public static final int HEIGHT = 156;

    private final ColorSetting target;
    private final int x;
    private final int y;
    private float hue;
    private float sat;
    private float bri;
    private boolean draggingSV = false;
    private boolean draggingHue = false;
    private boolean editingHex = false;
    private String hexBuffer;
    private boolean open = true;

    public ColorPickerPopup(ColorSetting target, int anchorX, int anchorY, int screenW, int screenH) {
        this.target = target;
        this.x = Math.max(8, Math.min(screenW - WIDTH - 8, anchorX));
        this.y = Math.max(8, Math.min(screenH - HEIGHT - 8, anchorY));

        int argb = target.get();
        float[] hsb = Color.RGBtoHSB((argb >>> 16) & 0xFF, (argb >>> 8) & 0xFF, argb & 0xFF, null);
        this.hue = hsb[0];
        this.sat = hsb[1];
        this.bri = hsb[2];
        this.hexBuffer = String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
    }

    public void render(GuiGraphics g, Font font, int mouseX, int mouseY, float alpha) {
        if (!open) return;
        GuiDrawUtil.drawRoundedCard(g, x, y, WIDTH, HEIGHT, GuiTheme.RADIUS_CARD,
                GuiTheme.withAlpha(GuiTheme.POPUP_BG, alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER_HOVER, alpha));

        // Header
        GuiDrawUtil.drawText(g, font, target.getName(), x + 8, y + 7, GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), true);
        boolean closeHover = mouseX >= x + WIDTH - 18 && mouseX <= x + WIDTH - 4 && mouseY >= y + 4 && mouseY <= y + 18;
        GuiDrawUtil.drawText(g, font, "x", x + WIDTH - 13, y + 7,
                GuiTheme.withAlpha(closeHover ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_MUTED, alpha), false);

        // SV area
        int svX = x + 8;
        int svY = y + 22;
        int svW = WIDTH - 16;
        int svH = 82;
        int step = 4;
        for (int py = 0; py < svH; py += step) {
            float b = 1.0f - (float) py / svH;
            for (int px = 0; px < svW; px += step) {
                float s = (float) px / svW;
                int col = GuiTheme.withAlpha(0xFF000000 | (Color.HSBtoRGB(hue, s, b) & 0xFFFFFF), alpha);
                g.fill(svX + px, svY + py, Math.min(svX + svW, svX + px + step), Math.min(svY + svH, svY + py + step), col);
            }
        }
        GuiDrawUtil.drawRoundedBorder(g, svX, svY, svW, svH, 3.0f, 1.0f, GuiTheme.withAlpha(GuiTheme.BORDER, alpha));

        float selX = svX + sat * svW;
        float selY = svY + (1.0f - bri) * svH;
        GuiDrawUtil.fillCircle(g, selX, selY, 4.0f, GuiTheme.withAlpha(0xFF0A0A0B, alpha));
        GuiDrawUtil.fillCircle(g, selX, selY, 2.8f, GuiTheme.withAlpha(0xFFFAFAFA, alpha));

        // Hue bar
        int hX = x + 8;
        int hY = y + 111;
        int hW = WIDTH - 16;
        int hH = 10;
        for (int px = 0; px < hW; px += 2) {
            float h = (float) px / hW;
            int col = GuiTheme.withAlpha(0xFF000000 | (Color.HSBtoRGB(h, 1.0f, 1.0f) & 0xFFFFFF), alpha);
            g.fill(hX + px, hY, Math.min(hX + hW, hX + px + 2), hY + hH, col);
        }
        GuiDrawUtil.drawRoundedBorder(g, hX, hY, hW, hH, 3.0f, 1.0f, GuiTheme.withAlpha(GuiTheme.BORDER, alpha));
        float hx = hX + hue * hW;
        GuiDrawUtil.drawRoundedCard(g, hx - 2.0f, hY - 1.5f, 4.0f, hH + 3.0f, 2.0f,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha),
                GuiTheme.withAlpha(0xFF0A0A0B, alpha));

        // Preview + Hex input
        GuiDrawUtil.drawRoundedCard(g, x + 8, y + 129, 24, 18, 4.0f,
                GuiTheme.withAlpha(0xFF000000 | target.getRgb(), alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER, alpha));
        int hexBorder = editingHex ? GuiTheme.BORDER_FOCUS : GuiTheme.BORDER;
        GuiDrawUtil.drawRoundedCard(g, x + 38, y + 129, WIDTH - 46, 18, 4.0f,
                GuiTheme.withAlpha(GuiTheme.INPUT_BG, alpha),
                GuiTheme.withAlpha(hexBorder, alpha));
        String disp = editingHex ? hexBuffer + "|" : hexBuffer;
        GuiDrawUtil.drawText(g, font, disp, x + 44, y + 134, GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), false);
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (!open) return false;
        if (mx < x || mx > x + WIDTH || my < y || my > y + HEIGHT) {
            open = false;
            return false;
        }
        if (mx >= x + WIDTH - 18 && my <= y + 18) {
            open = false;
            return true;
        }
        editingHex = false;
        int svX = x + 8, svY = y + 22, svW = WIDTH - 16, svH = 82;
        if (mx >= svX && mx <= svX + svW && my >= svY && my <= svY + svH) {
            draggingSV = true;
            updateSV(mx, my, svX, svY, svW, svH);
            return true;
        }
        int hX = x + 8, hY = y + 111, hW = WIDTH - 16, hH = 10;
        if (mx >= hX && mx <= hX + hW && my >= hY && my <= hY + hH) {
            draggingHue = true;
            updateHue(mx, hX, hW);
            return true;
        }
        if (mx >= x + 38 && mx <= x + WIDTH - 8 && my >= y + 129 && my <= y + 147) {
            editingHex = true;
            return true;
        }
        return true;
    }

    public boolean mouseDragged(double mx, double my) {
        if (!open) return false;
        if (draggingSV) {
            updateSV(mx, my, x + 8, y + 22, WIDTH - 16, 82);
            return true;
        }
        if (draggingHue) {
            updateHue(mx, x + 8, WIDTH - 16);
            return true;
        }
        return false;
    }

    public void mouseReleased() {
        draggingSV = false;
        draggingHue = false;
    }

    public boolean charTyped(char codePoint) {
        if (!open || !editingHex) return false;
        if ((codePoint >= '0' && codePoint <= '9')
                || (codePoint >= 'a' && codePoint <= 'f')
                || (codePoint >= 'A' && codePoint <= 'F')
                || (codePoint == '#' && hexBuffer.isEmpty())) {
            if (hexBuffer.length() < 7) {
                hexBuffer += Character.toUpperCase(codePoint);
            }
            return true;
        }
        return false;
    }

    public boolean keyPressed(int keyCode) {
        if (!open || !editingHex) return false;
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !hexBuffer.isEmpty()) {
            hexBuffer = hexBuffer.substring(0, hexBuffer.length() - 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (target.setFromHex(hexBuffer)) {
                int rgb = target.getRgb();
                float[] hsb = Color.RGBtoHSB((rgb >>> 16) & 0xFF, (rgb >>> 8) & 0xFF, rgb & 0xFF, null);
                hue = hsb[0];
                sat = hsb[1];
                bri = hsb[2];
                hexBuffer = target.toHexRgb();
            }
            editingHex = false;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            editingHex = false;
            hexBuffer = target.toHexRgb();
            return true;
        }
        return true;
    }

    private void updateSV(double mx, double my, int svX, int svY, int svW, int svH) {
        sat = clamp01((float) ((mx - svX) / svW));
        bri = 1.0f - clamp01((float) ((my - svY) / svH));
        applyHsb();
    }

    private void updateHue(double mx, int hX, int hW) {
        hue = clamp01((float) ((mx - hX) / hW));
        applyHsb();
    }

    private void applyHsb() {
        int rgb = Color.HSBtoRGB(hue, sat, bri) & 0xFFFFFF;
        int alpha = target.getAlpha();
        if (alpha == 0) alpha = 0xFF;
        target.setValue((alpha << 24) | rgb);
        hexBuffer = String.format(Locale.ROOT, "#%06X", rgb);
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }
}
