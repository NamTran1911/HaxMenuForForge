package com.nosaki.apochacks.gui;

import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ColorSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.core.settings.Setting;
import com.nosaki.apochacks.util.AnimUtil;
import com.nosaki.apochacks.core.settings.StringListSetting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Expandable monochrome settings drawer rendered inside each ModuleCard.
 * Supports smooth pill toggles, sliders with hover/drag thumb scale,
 * segmented mode selectors, color swatches, and inline string-list editing.
 */
public class SettingsDrawer {
    public static final int ROW_BOOL = 20;
    public static final int ROW_SLIDER = 28;
    public static final int ROW_MODE = 34;
    public static final int ROW_COLOR = 22;
    public static final int ROW_LIST = 34;
    public static final int PAD_TOP = 6;
    public static final int PAD_BOTTOM = 6;

    private final Module module;
    private final ClickGuiScreen screen;
    private final Map<BoolSetting, BoolAnimState> boolAnims = new HashMap<>();
    private final Map<NumberSetting, SliderAnimState> sliderAnims = new HashMap<>();
    private final Map<ModeSetting, ModeAnimState> modeAnims = new HashMap<>();
    private final Map<StringListSetting, StringListAnimState> listAnims = new HashMap<>();
    private final Map<ColorSetting, ColorTextState> colorTextStates = new HashMap<>();
    private NumberSetting draggingSlider = null;
    private StringListSetting editingList = null;
    private String listBuffer = "";
    private String editingPreview = "";
    private int editingPreviewMaxWidth = -1;

    public SettingsDrawer(Module module, ClickGuiScreen screen) {
        this.module = module;
        this.screen = screen;
    }

    public boolean isEditingText() {
        return editingList != null;
    }

    public int getTargetHeight() {
        int h = 0;
        for (Setting<?> s : module.getSettings()) {
            if (!s.isVisible()) continue;
            h += rowHeight(s);
        }
        return h == 0 ? 0 : h + PAD_TOP + PAD_BOTTOM;
    }

    private int rowHeight(Setting<?> s) {
        if (s instanceof BoolSetting) return ROW_BOOL;
        if (s instanceof NumberSetting) return ROW_SLIDER;
        if (s instanceof ModeSetting) return ROW_MODE;
        if (s instanceof ColorSetting) return ROW_COLOR;
        if (s instanceof StringListSetting) return ROW_LIST;
        return ROW_BOOL;
    }

    public void render(GuiGraphics g, Font font, int x, int y, int width, int mouseX, int mouseY, float dt, float alpha) {
        int ry = y + PAD_TOP;
        int innerX = x + 10;
        int innerW = width - 20;

        for (Setting<?> setting : module.getSettings()) {
            if (!setting.isVisible()) continue;
            int rh = rowHeight(setting);
            boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= ry && mouseY <= ry + rh;

            if (setting instanceof BoolSetting b) {
                BoolAnimState state = boolAnims.get(b);
                if (state == null) {
                    state = new BoolAnimState(b.get() ? 1.0f : 0.0f);
                    boolAnims.put(b, state);
                }
                state.value = AnimUtil.expLerp(state.value, b.get() ? 1.0f : 0.0f, 13.0f, dt);

                GuiDrawUtil.drawText(g, font, b.getName(), innerX, ry + 6,
                        GuiTheme.withAlpha(b.get() ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_SECONDARY, alpha), false);
                GuiDrawUtil.drawToggleSwitch(g, innerX + innerW - 24, ry + 4, 24, 12, state.value, alpha);
            } else if (setting instanceof NumberSetting n) {
                SliderAnimState state = sliderAnims.get(n);
                if (state == null) {
                    state = new SliderAnimState((float) n.getNormalized());
                    sliderAnims.put(n, state);
                }
                float targetValue = (float) n.getNormalized();
                state.value = AnimUtil.expLerp(state.value, targetValue, 18.0f, dt);
                state.hover = AnimUtil.expLerp(state.hover,
                        (hovered || draggingSlider == n) ? 1.0f : 0.0f, 18.0f, dt);
                double currentValue = n.get();
                if (Double.compare(currentValue, state.lastFormattedValue) != 0) {
                    state.formattedValue = n.formatValue();
                    state.lastFormattedValue = currentValue;
                }

                GuiDrawUtil.drawText(g, font, n.getName(), innerX, ry + 2,
                        GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, alpha), false);
                String val = state.formattedValue;
                int vw = GuiDrawUtil.textWidth(font, val, true);
                GuiDrawUtil.drawText(g, font, val, innerX + innerW - vw, ry + 2,
                        GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), true);
                drawAnimatedSlider(g, innerX + 2, ry + 18, innerW - 4, state.value, state.hover, alpha);
            } else if (setting instanceof ModeSetting m) {
                GuiDrawUtil.drawText(g, font, m.getName(), innerX, ry + 2,
                        GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, alpha), false);
                List<String> modes = m.getModes();
                int count = modes.size();
                if (count == 0) {
                    ry += rh;
                    continue;
                }
                int gap = 3;
                float segW = (innerW - gap * (count - 1)) / (float) count;
                float segY = ry + 14;
                float segH = 16;
                ModeAnimState state = modeAnims.get(m);
                if (state == null) {
                    state = new ModeAnimState();
                    modeAnims.put(m, state);
                }
                float targetIndex = 0.0f;
                for (int i = 0; i < modes.size(); i++) {
                    if (m.is(modes.get(i))) {
                        targetIndex = i;
                        break;
                    }
                }
                if (!state.initialized) {
                    state.selectedIndex = targetIndex;
                    state.initialized = true;
                } else {
                    state.selectedIndex = AnimUtil.expLerp(state.selectedIndex, targetIndex, 14.0f, dt);
                }
                for (int i = 0; i < modes.size(); i++) {
                    String mode = modes.get(i);
                    float sx = innerX + i * (segW + gap);
                    boolean sh = mouseX >= sx && mouseX <= sx + segW && mouseY >= segY && mouseY <= segY + segH;
                    int bg = sh ? GuiTheme.CARD_ACTIVE : GuiTheme.INPUT_BG;
                    GuiDrawUtil.drawRoundedCard(g, sx, segY, segW, segH, 4.0f,
                            GuiTheme.withAlpha(bg, alpha), GuiTheme.withAlpha(GuiTheme.BORDER, alpha));
                }
                float highlightX = innerX + state.selectedIndex * (segW + gap);
                GuiDrawUtil.fillRoundedRect(g, highlightX, segY, segW, segH, 4.0f,
                        GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha));
                for (int i = 0; i < modes.size(); i++) {
                    String mode = modes.get(i);
                    float sx = innerX + i * (segW + gap);
                    float activeMix = AnimUtil.clamp01(1.0f - Math.abs(state.selectedIndex - i));
                    int txt = GuiTheme.lerpColor(GuiTheme.TEXT_SECONDARY, GuiTheme.TOGGLE_ON_KNOB, activeMix);
                    int mw = GuiDrawUtil.textWidth(font, mode, activeMix > 0.5f);
                    GuiDrawUtil.drawText(g, font, mode, sx + (segW - mw) * 0.5f, segY + 4,
                            GuiTheme.withAlpha(txt, alpha), activeMix > 0.5f);
                }
            } else if (setting instanceof ColorSetting c) {
                GuiDrawUtil.drawText(g, font, c.getName(), innerX, ry + 7,
                        GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, alpha), false);
                ColorTextState state = colorTextStates.get(c);
                if (state == null) {
                    state = new ColorTextState(c.getRgb(), c.toHexRgb());
                    colorTextStates.put(c, state);
                } else if (state.rgb != c.getRgb()) {
                    state.rgb = c.getRgb();
                    state.hex = c.toHexRgb();
                }
                String hex = state.hex;
                int hw = GuiDrawUtil.textWidth(font, hex, false);
                GuiDrawUtil.drawText(g, font, hex, innerX + innerW - 26 - hw, ry + 7,
                        GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, alpha), false);
                GuiDrawUtil.drawRoundedCard(g, innerX + innerW - 20, ry + 4, 20, 14, 3.5f,
                        GuiTheme.withAlpha(0xFF000000 | c.getRgb(), alpha),
                        GuiTheme.withAlpha(GuiTheme.BORDER_HOVER, alpha));
            } else if (setting instanceof StringListSetting sl) {
                GuiDrawUtil.drawText(g, font, sl.getName(), innerX, ry + 2,
                        GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, alpha), false);
                boolean editing = editingList == sl;
                StringListAnimState state = listAnims.get(sl);
                if (state == null) {
                    state = new StringListAnimState(sl.toCsv());
                    listAnims.put(sl, state);
                }
                int brd = editing ? GuiTheme.BORDER_FOCUS : (hovered ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER);
                GuiDrawUtil.drawRoundedCard(g, innerX, ry + 13, innerW, 17, 4.0f,
                        GuiTheme.withAlpha(GuiTheme.INPUT_BG, alpha), GuiTheme.withAlpha(brd, alpha));
                int maxW = innerW - 10;
                if (editing && editingPreviewMaxWidth != maxW) {
                    updateEditingPreview(font, maxW);
                }
                if (!editing && state.displayWidth != maxW) {
                    state.displayText = state.csv.isEmpty() ? "Click to edit (comma-separated)"
                            : fitListText(state.csv, maxW, font, false);
                    state.displayWidth = maxW;
                }
                String text = editing ? editingPreview : state.displayText;
                int tcol = editing ? GuiTheme.TEXT_PRIMARY
                        : (state.csv.isEmpty() ? GuiTheme.TEXT_MUTED : GuiTheme.TEXT_SECONDARY);
                GuiDrawUtil.drawText(g, font, text, innerX + 5, ry + 17, GuiTheme.withAlpha(tcol, alpha), false);
                if (editing) {
                    int cursorX = innerX + 5 + GuiDrawUtil.textWidth(font, editingPreview, false);
                    GuiDrawUtil.drawText(g, font, "|", cursorX, ry + 17, GuiTheme.withAlpha(tcol, alpha), false);
                }
            }

            if (hovered) {
                screen.setTooltip(setting.getDescription());
            }
            ry += rh;
        }
    }

    public boolean mouseClicked(int x, int y, int width, double mx, double my, int button) {
        int ry = y + PAD_TOP;
        int innerX = x + 10;
        int innerW = width - 20;

        for (Setting<?> setting : module.getSettings()) {
            if (!setting.isVisible()) continue;
            int rh = rowHeight(setting);
            if (my >= ry && my <= ry + rh && mx >= x && mx <= x + width) {
                if (setting instanceof BoolSetting b && button == 0) {
                    b.toggle();
                    editingList = null;
                    return true;
                } else if (setting instanceof NumberSetting n && button == 0) {
                    draggingSlider = n;
                    editingList = null;
                    updateSlider(innerX + 2, innerW - 4, mx, n);
                    return true;
                } else if (setting instanceof ModeSetting m && button == 0) {
                    editingList = null;
                    List<String> modes = m.getModes();
                    int gap = 3;
                    float segW = (innerW - gap * (modes.size() - 1)) / (float) Math.max(1, modes.size());
                    for (int i = 0; i < modes.size(); i++) {
                        float sx = innerX + i * (segW + gap);
                        if (mx >= sx && mx <= sx + segW) {
                            m.setValue(modes.get(i));
                            return true;
                        }
                    }
                    m.cycle(1);
                    return true;
                } else if (setting instanceof ColorSetting c && button == 0) {
                    editingList = null;
                    screen.openColorPicker(c, (int) mx + 6, ry);
                    return true;
                } else if (setting instanceof StringListSetting sl && button == 0) {
                    editingList = sl;
                    listBuffer = sl.toCsv();
                    editingPreviewMaxWidth = -1;
                    return true;
                }
            }
            ry += rh;
        }
        return false;
    }

    public void mouseDragged(int x, int width, double mx) {
        if (draggingSlider != null) {
            updateSlider(x + 12, width - 24, mx, draggingSlider);
        }
    }

    public void mouseReleased() {
        draggingSlider = null;
    }

    private void updateSlider(int trackX, int trackW, double mx, NumberSetting n) {
        n.setNormalized((mx - trackX) / Math.max(10.0, trackW));
    }

    private void drawAnimatedSlider(GuiGraphics g, float x, float y, float width,
                                    float value, float hover, float alpha) {
        float clamped = AnimUtil.clamp01(value);
        float trackHeight = 3.0f;
        float trackY = y - trackHeight * 0.5f;
        GuiDrawUtil.fillRoundedRect(g, x, trackY, width, trackHeight, trackHeight * 0.5f,
                GuiTheme.withAlpha(GuiTheme.SLIDER_TRACK, alpha));
        if (clamped > 0.005f) {
            GuiDrawUtil.fillRoundedRect(g, x, trackY, Math.max(trackHeight, width * clamped),
                    trackHeight, trackHeight * 0.5f, GuiTheme.withAlpha(GuiTheme.SLIDER_FILL, alpha));
        }
        float thumbRadius = 4.0f * (1.0f + 0.35f * AnimUtil.clamp01(hover));
        float thumbX = x + width * clamped;
        if (hover > 0.05f) {
            GuiDrawUtil.fillCircle(g, thumbX, y, thumbRadius + 2.5f,
                    GuiTheme.withAlpha(0x28FAFAFA, alpha * hover));
        }
        GuiDrawUtil.fillCircle(g, thumbX, y, thumbRadius, GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha));
    }

    private static final class BoolAnimState {
        private float value;

        private BoolAnimState(float value) {
            this.value = value;
        }
    }

    private static final class SliderAnimState {
        private float value;
        private float hover;
        private double lastFormattedValue = Double.NaN;
        private String formattedValue = "";

        private SliderAnimState(float value) {
            this.value = value;
        }
    }

    private static final class ModeAnimState {
        private float selectedIndex;
        private boolean initialized;
    }

    private static final class StringListAnimState {
        private String csv;
        private String displayText;
        private int displayWidth = -1;

        private StringListAnimState(String csv) {
            this.csv = csv;
        }
    }

    private static final class ColorTextState {
        private int rgb;
        private String hex;

        private ColorTextState(int rgb, String hex) {
            this.rgb = rgb;
            this.hex = hex;
        }
    }

    public boolean keyPressed(int keyCode) {
        if (editingList == null) return false;
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !listBuffer.isEmpty()) {
            listBuffer = listBuffer.substring(0, listBuffer.length() - 1);
            updateEditingPreview(screen.getUiFont(), editingPreviewMaxWidth);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            editingList.setFromCsv(listBuffer);
            StringListAnimState state = listAnims.get(editingList);
            if (state != null) {
                state.csv = editingList.toCsv();
                state.displayWidth = -1;
            }
            editingList = null;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            editingList = null;
            return true;
        }
        return true;
    }

    public boolean charTyped(char codePoint) {
        if (editingList == null) return false;
        if (codePoint >= 32 && codePoint != 127) {
            listBuffer += codePoint;
            updateEditingPreview(screen.getUiFont(), editingPreviewMaxWidth);
            return true;
        }
        return false;
    }

    private void updateEditingPreview(Font font, int maxWidth) {
        if (maxWidth < 0) return;
        editingPreview = fitListText(listBuffer, maxWidth, font, true);
        editingPreviewMaxWidth = maxWidth;
    }

    private String fitListText(String source, int maxWidth, Font font, boolean trimFromStart) {
        String text = source;
        while (text.length() > 3 && GuiDrawUtil.textWidth(font, text, false) > maxWidth) {
            text = trimFromStart ? text.substring(1) : text.substring(0, text.length() - 2) + "..";
        }
        return text;
    }
}
