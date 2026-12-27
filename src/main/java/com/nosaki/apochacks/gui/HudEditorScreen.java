package com.nosaki.apochacks.gui;

import com.nosaki.apochacks.core.ConfigManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Monochrome drag-and-drop HUD layout editor with subtle 8px snap grid
 * and crisp white center alignment hairlines.
 */
public class HudEditorScreen extends Screen {
    private static final int GRID_STEP = 8;

    private record DraggableElement(String id, String label, int w, int h, boolean centerAnchored, boolean rightAnchored) {
    }

    private static final List<DraggableElement> ELEMENTS = List.of(
            new DraggableElement("watermark", "Nosa Panel", 98, 20, false, false),
            new DraggableElement("arraylist", "ArrayList", 112, 46, false, true),
            new DraggableElement("horde", "Hostiles: 14  ·  Nearest: 6m", 148, 18, true, false),
            new DraggableElement("targethud", "Target HUD", 162, 40, true, false)
    );

    private final Screen parent;
    private DraggableElement dragging = null;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return ConfigManager.getInstance().isPauseOnGui();
    }

    @Override
    public void onClose() {
        ConfigManager.getInstance().flushImmediate();
        this.minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x80000000);

        // Subtle gray 8px snap grid + crisp white center hairlines
        int gridColor = 0x18FFFFFF;
        for (int gx = 0; gx < this.width; gx += GRID_STEP) {
            g.fill(gx, 0, gx + 1, this.height, gridColor);
        }
        for (int gy = 0; gy < this.height; gy += GRID_STEP) {
            g.fill(0, gy, this.width, gy + 1, gridColor);
        }
        g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x55FAFAFA);
        g.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0x55FAFAFA);

        String hint = "Drag HUD elements (8px snap)  ·  ESC to save";
        int hw = GuiDrawUtil.textWidth(this.font, hint, false) + 20;
        int hx = (this.width - hw) / 2;
        int hy = this.height - 28;
        GuiDrawUtil.drawRoundedCard(g, hx, hy, hw, 18, GuiTheme.RADIUS_PILL,
                GuiTheme.WINDOW_BG, GuiTheme.BORDER);
        GuiDrawUtil.drawText(g, this.font, hint, hx + 10, hy + 5, GuiTheme.TEXT_SECONDARY, false);

        for (DraggableElement el : ELEMENTS) {
            int[] box = getElementBox(el);
            boolean active = dragging == el;
            boolean hovered = mouseX >= box[0] && mouseX <= box[0] + el.w && mouseY >= box[1] && mouseY <= box[1] + el.h;
            int bg = active ? GuiTheme.CARD_ACTIVE : GuiTheme.HUD_TARGET_BG;
            int brd = active ? GuiTheme.BORDER_FOCUS : (hovered ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER);
            GuiDrawUtil.drawRoundedCard(g, box[0], box[1], el.w, el.h, GuiTheme.RADIUS_HUD, bg, brd);

            if (el.id.equals("watermark")) {
                LogoRenderer.drawAspectFit(g, box[0] + 6, box[1] + 3, 14, 14, 1.0f);
                GuiDrawUtil.drawText(g, this.font, GuiTheme.BRAND_NAME, box[0] + 24, box[1] + 6, GuiTheme.TEXT_PRIMARY, true);
            } else {
                GuiDrawUtil.drawText(g, this.font, el.label, box[0] + 8, box[1] + 5, GuiTheme.TEXT_PRIMARY, false);
            }
        }
    }

    private int[] getElementBox(DraggableElement el) {
        ConfigManager.HudAnchor anchor = ConfigManager.getInstance().getHudAnchor(el.id);
        int x;
        if (el.centerAnchored) {
            x = Math.round(anchor.relX * this.width) - el.w / 2;
        } else if (el.rightAnchored && anchor.relX >= 0.5f) {
            x = Math.round(anchor.relX * this.width) - el.w;
        } else {
            x = Math.round(anchor.relX * this.width);
        }
        int y = Math.round(anchor.relY * this.height);
        x = Math.max(0, Math.min(this.width - el.w, x));
        y = Math.max(0, Math.min(this.height - el.h, y));
        return new int[]{x, y};
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        for (int i = ELEMENTS.size() - 1; i >= 0; i--) {
            DraggableElement el = ELEMENTS.get(i);
            int[] box = getElementBox(el);
            if (mx >= box[0] && mx <= box[0] + el.w && my >= box[1] && my <= box[1] + el.h) {
                dragging = el;
                dragOffsetX = (int) mx - box[0];
                dragOffsetY = (int) my - box[1];
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging == null) return false;
        int snappedX = Math.round((float) ((int) mx - dragOffsetX) / GRID_STEP) * GRID_STEP;
        int snappedY = Math.round((float) ((int) my - dragOffsetY) / GRID_STEP) * GRID_STEP;
        snappedX = Math.max(0, Math.min(this.width - dragging.w, snappedX));
        snappedY = Math.max(0, Math.min(this.height - dragging.h, snappedY));

        int centerX = this.width / 2 - dragging.w / 2;
        if (Math.abs(snappedX - centerX) <= 6) {
            snappedX = centerX;
        }

        float relX;
        if (dragging.centerAnchored) {
            relX = (snappedX + dragging.w * 0.5f) / Math.max(1, this.width);
        } else if (dragging.rightAnchored && snappedX + dragging.w * 0.5f >= this.width * 0.5f) {
            relX = (snappedX + dragging.w) / Math.max(1, this.width);
        } else {
            relX = (float) snappedX / Math.max(1, this.width);
        }
        float relY = (float) snappedY / Math.max(1, this.height);
        ConfigManager.getInstance().setHudAnchor(dragging.id, relX, relY);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = null;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
