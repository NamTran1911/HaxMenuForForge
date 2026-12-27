package com.nosaki.apochacks.gui;

import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.Keybind;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.util.AnimUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Elevated monochrome module card for Nosa Panel's 2-column studio grid.
 * Features high-contrast pill toggle switch, clickable [KEY] bind pill with Mouse4/Mouse5 capture,
 * amber (!) conflict badge + tooltip, and smooth accordion expand height for SettingsDrawer.
 */
public class ModuleCard {
    public static final int HEADER_HEIGHT = 54;

    private final Module module;
    private final ClickGuiScreen screen;
    private final SettingsDrawer drawer;

    private boolean expanded = false;
    private boolean listeningBind = false;
    private float expandAnim = 0.0f;
    private float drawerAlpha = 0.0f;
    private float hoverAnim = 0.0f;
    private float toggleVisualAnim = 0.0f;
    private long entranceStartNanos;
    private int entranceOrder;
    private List<String> conflicts;
    private String sourceDescription;
    private String displayedDescription;
    private int descriptionMaxWidth = -1;

    public ModuleCard(Module module, ClickGuiScreen screen) {
        this.module = module;
        this.screen = screen;
        this.drawer = new SettingsDrawer(module, screen);
        refreshKeybindConflicts();
    }

    public Module getModule() {
        return module;
    }

    public boolean isListeningBind() {
        return listeningBind;
    }

    public boolean isEditingText() {
        return drawer.isEditingText();
    }

    public void refreshKeybindConflicts() {
        conflicts = ModuleManager.getInstance().getKeybindConflicts(module);
    }

    public int getHeight(float dt) {
        int drawerTarget = (expanded && !module.getSettings().isEmpty()) ? drawer.getTargetHeight() : 0;
        float target = drawerTarget;
        expandAnim = AnimUtil.expLerp(expandAnim, target, 13.0f, dt);
        if (Math.abs(target - expandAnim) < 0.25f) expandAnim = target;
        return HEADER_HEIGHT + Math.round(expandAnim);
    }

    public void startEntrance(long startNanos, int order) {
        entranceStartNanos = startNanos;
        entranceOrder = Math.min(140, order * 18);
    }

    public void render(GuiGraphics g, Font font, int x, int y, int width, int mouseX, int mouseY, float dt, float alpha) {
        module.stepAnimation(dt);
        int cardH = HEADER_HEIGHT + Math.round(expandAnim);
        float entranceEase = getEntranceEase();
        float entranceOffset = 10.0f * (1.0f - entranceEase);
        mouseY = Math.round(mouseY - entranceOffset);
        boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + cardH;
        hoverAnim = AnimUtil.expLerp(hoverAnim, hovered ? 1.0f : 0.0f, 15.0f, dt);
        toggleVisualAnim = AnimUtil.expLerp(toggleVisualAnim, module.isEnabled() ? 1.0f : 0.0f, 13.0f, dt);
        drawerAlpha = AnimUtil.expLerp(drawerAlpha, expanded ? 1.0f : 0.0f, 13.0f, dt);

        float cardAlpha = alpha * entranceEase;
        g.pose().pushPose();
        g.pose().translate(0.0f, entranceOffset, 0.0f);

        int bg = GuiTheme.lerpColor(GuiTheme.CARD_BG, GuiTheme.CARD_HOVER, hoverAnim);
        float bindPulse = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(System.nanoTime() / 190_000_000.0));
        int brd = listeningBind ? GuiTheme.withAlpha(GuiTheme.BORDER_FOCUS, bindPulse)
                : GuiTheme.lerpColor(GuiTheme.BORDER, GuiTheme.BORDER_HOVER, hoverAnim);
        GuiDrawUtil.drawRoundedCard(g, x, y, width, cardH, GuiTheme.RADIUS_CARD,
                GuiTheme.withAlpha(bg, cardAlpha), GuiTheme.withAlpha(brd, cardAlpha));

        // Title + subtle active dot
        int titleX = x + 10;
        GuiDrawUtil.drawText(g, font, module.getName(), titleX, y + 9,
                GuiTheme.withAlpha(module.isEnabled() ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_SECONDARY, cardAlpha), true);

        // Toggle switch or RUN trigger pill (top-right)
        if (!module.isHoldOnly()) {
            GuiDrawUtil.drawToggleSwitch(g, x + width - 36, y + 8, 26, 13, toggleVisualAnim, cardAlpha);
        } else {
            boolean runHover = mouseX >= x + width - 38 && mouseX <= x + width - 8 && mouseY >= y + 7 && mouseY <= y + 21;
            GuiDrawUtil.drawRoundedCard(g, x + width - 38, y + 7, 30, 14, 4.0f,
                    GuiTheme.withAlpha(runHover ? GuiTheme.TEXT_PRIMARY : GuiTheme.CARD_ACTIVE, cardAlpha),
                    GuiTheme.withAlpha(runHover ? GuiTheme.TEXT_PRIMARY : GuiTheme.BORDER_HOVER, cardAlpha));
            String runLabel = "RUN";
            int rw = GuiDrawUtil.textWidth(font, runLabel, true);
            GuiDrawUtil.drawText(g, font, runLabel, x + width - 38 + (30 - rw) * 0.5f, y + 10,
                    GuiTheme.withAlpha(runHover ? GuiTheme.TOGGLE_ON_KNOB : GuiTheme.TEXT_PRIMARY, cardAlpha), true);
        }

        // Single-line trimmed description
        int maxDescW = width - 20;
        String description = module.getDescription();
        if (displayedDescription == null || descriptionMaxWidth != maxDescW || !description.equals(sourceDescription)) {
            sourceDescription = description;
            descriptionMaxWidth = maxDescW;
            displayedDescription = description;
            if (GuiDrawUtil.textWidth(font, displayedDescription, false) > maxDescW) {
                while (displayedDescription.length() > 4
                        && GuiDrawUtil.textWidth(font, displayedDescription + "..", false) > maxDescW) {
                    displayedDescription = displayedDescription.substring(0, displayedDescription.length() - 1);
                }
                displayedDescription += "..";
            }
        }
        GuiDrawUtil.drawText(g, font, displayedDescription, x + 10, y + 23,
                GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, cardAlpha * 0.85f), false);

        // Bottom row: [KEY] bind pill + conflict badge + settings chevron
        String bindLabel = listeningBind ? "Press key..." : module.getKeyBind().getDisplayName();
        int bw = Math.max(30, GuiDrawUtil.textWidth(font, bindLabel, false) + 12);
        int bx = x + 10;
        int by = y + 35;
        int bh = 13;
        boolean bindHover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
        int bindBg = listeningBind ? GuiTheme.CARD_ACTIVE : GuiTheme.INPUT_BG;
        int bindBrd = listeningBind ? GuiTheme.withAlpha(GuiTheme.BORDER_FOCUS, bindPulse)
                : GuiTheme.lerpColor(GuiTheme.BORDER, bindHover ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER, hoverAnim);
        int bindTxt = listeningBind
                ? GuiTheme.TEXT_PRIMARY
                : (!conflicts.isEmpty() ? GuiTheme.SEMANTIC_WARN : (module.getKeyBind().isBound() ? GuiTheme.TEXT_SECONDARY : GuiTheme.TEXT_MUTED));
        GuiDrawUtil.drawRoundedCard(g, bx, by, bw, bh, 3.5f,
                GuiTheme.withAlpha(bindBg, cardAlpha), GuiTheme.withAlpha(bindBrd, cardAlpha));
        GuiDrawUtil.drawText(g, font, bindLabel, bx + 6, by + 2.5f, GuiTheme.withAlpha(bindTxt, cardAlpha), false);

        if (bindHover) {
            if (!conflicts.isEmpty()) {
                screen.setTooltip("Conflict: " + String.join(", ", conflicts) + " (Right-click to clear)");
            } else {
                screen.setTooltip("Bind key / Mouse4 / Mouse5 (Right-click to clear)");
            }
        }

        // Semantic amber conflict badge (!)
        if (!conflicts.isEmpty()) {
            int cx = bx + bw + 4;
            GuiDrawUtil.drawRoundedCard(g, cx, by, 14, bh, 3.5f,
                    GuiTheme.withAlpha(GuiTheme.SEMANTIC_WARN_BG, cardAlpha),
                    GuiTheme.withAlpha(GuiTheme.SEMANTIC_WARN, cardAlpha * 0.7f));
            GuiDrawUtil.drawText(g, font, "!", cx + 5.5f, by + 2.5f,
                    GuiTheme.withAlpha(GuiTheme.SEMANTIC_WARN, cardAlpha), true);
            if (mouseX >= cx && mouseX <= cx + 14 && mouseY >= by && mouseY <= by + bh) {
                screen.setTooltip("Keybind conflict with: " + String.join(", ", conflicts));
            }
        }

        // Settings expand chevron on right
        if (!module.getSettings().isEmpty()) {
            String hint = expanded ? "Hide" : "Options";
            int hw = GuiDrawUtil.textWidth(font, hint, false);
            int hx = x + width - hw - 18;
            boolean optHover = mouseX >= hx - 4 && mouseX <= x + width - 6 && mouseY >= by - 1 && mouseY <= by + bh + 1;
            int hcol = optHover || expanded ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_MUTED;
            GuiDrawUtil.drawText(g, font, hint, hx, by + 2.5f, GuiTheme.withAlpha(hcol, cardAlpha), false);
            // Tiny vector chevron
            float chx = x + width - 12;
            float chy = by + 6.5f;
            if (expanded) {
                GuiDrawUtil.drawLine(g, chx - 3, chy + 1.2f, chx, chy - 1.5f, 1.0f, GuiTheme.withAlpha(hcol, cardAlpha));
                GuiDrawUtil.drawLine(g, chx, chy - 1.5f, chx + 3, chy + 1.2f, 1.0f, GuiTheme.withAlpha(hcol, cardAlpha));
            } else {
                GuiDrawUtil.drawLine(g, chx - 3, chy - 1.2f, chx, chy + 1.5f, 1.0f, GuiTheme.withAlpha(hcol, cardAlpha));
                GuiDrawUtil.drawLine(g, chx, chy + 1.5f, chx + 3, chy - 1.2f, 1.0f, GuiTheme.withAlpha(hcol, cardAlpha));
            }
        }

        // Expandable inline Settings Drawer
        if (expandAnim > 1.0f && !module.getSettings().isEmpty()) {
            g.fill(x + 10, y + HEADER_HEIGHT, x + width - 10, y + HEADER_HEIGHT + 1,
                    GuiTheme.withAlpha(GuiTheme.DIVIDER, cardAlpha * drawerAlpha));
            g.enableScissor(x, y + HEADER_HEIGHT, x + width, y + cardH);
            drawer.render(g, font, x, y + HEADER_HEIGHT, width, mouseX, mouseY, dt, cardAlpha * drawerAlpha);
            g.disableScissor();
        }
        g.pose().popPose();
    }

    public boolean mouseClicked(int x, int y, int width, double mx, double my, int button) {
        my -= 10.0f * (1.0f - getEntranceEase());
        // Capture Mouse4/Mouse5 even if clicked outside the pill
        if (listeningBind && button >= 2) {
            module.getKeyBind().set(Keybind.Type.MOUSE, button);
            listeningBind = false;
            ConfigManager.getInstance().markDirty();
            screen.refreshKeybindConflicts();
            return true;
        }

        int cardH = HEADER_HEIGHT + Math.round(expandAnim);
        if (mx < x || mx > x + width || my < y || my > y + cardH) {
            return false;
        }

        // Inside settings drawer
        if (expanded && my > y + HEADER_HEIGHT && !module.getSettings().isEmpty()) {
            return drawer.mouseClicked(x, y + HEADER_HEIGHT, width, mx, my, button);
        }

        // [KEY] bind pill
        String bindLabel = listeningBind ? "Press key..." : module.getKeyBind().getDisplayName();
        int bw = Math.max(30, GuiDrawUtil.textWidth(screen.getUiFont(), bindLabel, false) + 12);
        int bx = x + 10;
        int by = y + 35;
        int bh = 13;
        if (mx >= bx && mx <= bx + bw && my >= by && my <= by + bh) {
            if (button == 0) {
                listeningBind = !listeningBind;
            } else if (button == 1) {
                module.getKeyBind().unbind();
                listeningBind = false;
                ConfigManager.getInstance().markDirty();
                screen.refreshKeybindConflicts();
            }
            return true;
        }

        // Toggle switch area (top-right)
        if (mx >= x + width - 42 && mx <= x + width - 6 && my >= y + 4 && my <= y + 24 && button == 0) {
            listeningBind = false;
            module.toggle();
            return true;
        }

        // Clicking body or right-click toggles Settings drawer (or toggles module if no settings)
        listeningBind = false;
        if (button == 0 || button == 1) {
            if (!module.getSettings().isEmpty() && (button == 1 || my >= y + 28 || mx < x + width - 42)) {
                if (button == 1 || my >= y + 30) {
                    expanded = !expanded;
                } else {
                    module.toggle();
                }
            } else if (button == 0) {
                module.toggle();
            }
            return true;
        }
        return false;
    }

    public void mouseDragged(int x, int width, double mx) {
        if (expanded) {
            drawer.mouseDragged(x, width, mx);
        }
    }

    private float getEntranceEase() {
        if (entranceStartNanos == 0L) return 1.0f;
        float elapsed = Math.max(0.0f, (System.nanoTime() - entranceStartNanos) / 1_000_000.0f);
        return AnimUtil.easeOutCubic(AnimUtil.clamp01((elapsed - entranceOrder) / 160.0f));
    }

    public void mouseReleased() {
        drawer.mouseReleased();
    }

    public boolean keyPressed(int keyCode) {
        if (listeningBind) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                module.getKeyBind().unbind();
            } else if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
                module.getKeyBind().set(Keybind.Type.KEYBOARD, keyCode);
            }
            listeningBind = false;
            ConfigManager.getInstance().markDirty();
            screen.refreshKeybindConflicts();
            return true;
        }
        return drawer.keyPressed(keyCode);
    }

    public boolean charTyped(char codePoint) {
        return drawer.charTyped(codePoint);
    }
}
