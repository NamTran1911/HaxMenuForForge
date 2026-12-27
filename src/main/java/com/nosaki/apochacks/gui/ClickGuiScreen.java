package com.nosaki.apochacks.gui;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.ColorSetting;
import com.nosaki.apochacks.util.AnimUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Unified centered Studio Shell ClickGUI for Nosa Panel:
 * - Monochrome obsidian aesthetic (Linear / Vercel Geist / Raycast / shadcn Zinc)
 * - Fixed left sidebar with custom PNG logo + "Nosa Panel" brand block
 * - 44px header with live global search across all categories, Pause toggle, and close button
 * - Smooth 2-column (auto 1-column) scrollable module card grid with wheel momentum
 * - FPS-independent open/close fade + 12px slide and subtle scale settle
 */
public class ClickGuiScreen extends Screen {
    private final SidebarWidget sidebar;
    private final Map<Module, ModuleCard> cards = new HashMap<>();
    private final List<ModuleCard> visibleCards = new ArrayList<>();
    private Category selectedCategory;
    private ColorPickerPopup colorPopup = null;

    private String searchQuery = "";
    private String cachedSearchQuery;
    private String searchDisplayText;
    private String emptyResultsLabel;
    private boolean cachedSearchFocused;
    private boolean searchFocused = false;
    private String pendingTooltip = null;
    private boolean visibleCardsDirty = true;

    // Smooth open/close transition
    private float openProgress = 0.0f;
    private boolean closing = false;
    private final AnimUtil.FrameClock animationClock = new AnimUtil.FrameClock();
    private boolean closeFinished;
    private float renderedPanelScale = 1.0f;
    private float renderedSlideY;

    // Smooth scroll inertia
    private float scrollCurrent = 0.0f;
    private float scrollTarget = 0.0f;
    private float maxScroll = 0.0f;

    // Cached layout geometry
    private int winX, winY, winW, winH;
    private int contentX, contentY, contentW, contentH;
    private int searchX, searchY, searchW, searchH;
    private int pauseX, pauseY, pauseW, pauseH;
    private int closeX, closeY;

    public ClickGuiScreen() {
        super(Component.literal(GuiTheme.BRAND_NAME));
        this.sidebar = new SidebarWidget(this);
        this.selectedCategory = ConfigManager.getInstance().getLastCategory();
        for (Module m : ModuleManager.getInstance().getModules()) {
            cards.put(m, new ModuleCard(m, this));
        }
    }

    public Font getUiFont() {
        return this.font;
    }

    public void refreshKeybindConflicts() {
        for (ModuleCard card : cards.values()) {
            card.refreshKeybindConflicts();
        }
    }

    public void selectCategory(Category category) {
        if (category != null && category != selectedCategory) {
            this.selectedCategory = category;
            ConfigManager.getInstance().setLastCategory(category);
            this.scrollTarget = 0.0f;
            this.scrollCurrent = 0.0f;
            updateSearchQuery("");
            this.searchFocused = false;
            visibleCardsDirty = true;
        }
    }

    private void updateSearchQuery(String query) {
        if (!searchQuery.equals(query)) {
            searchQuery = query;
            emptyResultsLabel = null;
            searchDisplayText = null;
            visibleCardsDirty = true;
            scrollTarget = 0.0f;
            scrollCurrent = 0.0f;
        }
    }

    public void setTooltip(String tooltip) {
        if (tooltip != null && !tooltip.isEmpty()) {
            this.pendingTooltip = tooltip;
        }
    }

    public void openColorPicker(ColorSetting setting, int anchorX, int anchorY) {
        this.colorPopup = new ColorPickerPopup(setting, anchorX, anchorY, this.width, this.height);
    }

    @Override
    public boolean isPauseScreen() {
        return ConfigManager.getInstance().isPauseOnGui();
    }

    @Override
    public void onClose() {
        if (closing) {
            finishClose();
            return;
        }
        if (!closing) {
            closing = true;
            ConfigManager.getInstance().flushImmediate();
        }
    }

    private void finishClose() {
        if (closeFinished) {
            return;
        }
        closeFinished = true;
        ConfigManager.getInstance().flushImmediate();
        super.onClose();
    }

    private void computeLayout() {
        winW = Math.min(GuiTheme.WINDOW_MAX_WIDTH, Math.max(GuiTheme.WINDOW_MIN_WIDTH,
                Math.round(this.width * GuiTheme.WINDOW_WIDTH_RATIO)));
        winH = Math.min(GuiTheme.WINDOW_MAX_HEIGHT, Math.max(GuiTheme.WINDOW_MIN_HEIGHT,
                Math.round(this.height * GuiTheme.WINDOW_HEIGHT_RATIO)));
        winW = Math.min(winW, Math.max(260, this.width - 16));
        winH = Math.min(winH, Math.max(200, this.height - 16));
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;

        int sideW = Math.min(GuiTheme.SIDEBAR_WIDTH, Math.max(128, winW / 3));
        contentX = winX + sideW;
        contentY = winY + GuiTheme.HEADER_HEIGHT;
        contentW = winW - sideW;
        contentH = winH - GuiTheme.HEADER_HEIGHT;

        // Header widget boxes
        closeX = winX + winW - 26;
        closeY = winY + 12;

        String pauseText = ConfigManager.getInstance().isPauseOnGui() ? "Pause: On" : "Pause: Off";
        pauseW = GuiDrawUtil.textWidth(this.font, pauseText, false) + 14;
        pauseH = 20;
        pauseX = closeX - pauseW - 8;
        pauseY = winY + 12;

        searchH = 22;
        searchW = Math.max(96, Math.min(188, contentW - 180));
        searchX = pauseX - searchW - 8;
        searchY = winY + 11;
    }

    private double toPanelX(double screenX) {
        return this.width * 0.5 + (screenX - this.width * 0.5) / renderedPanelScale;
    }

    private double toPanelY(double screenY) {
        return this.height * 0.5
                + (screenY - renderedSlideY - this.height * 0.5) / renderedPanelScale;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = animationClock.tick();

        // A 160ms cubic settle feels consistent across high and low refresh rates.
        float step = dt / 0.16f;
        if (closing) {
            openProgress = Math.max(0.0f, openProgress - step);
            if (openProgress <= 0.001f) {
                finishClose();
                return;
            }
        } else {
            openProgress = Math.min(1.0f, openProgress + step);
        }

        float eased = AnimUtil.easeOutCubic(openProgress);
        float alpha = eased;
        float slideY = (1.0f - eased) * 12.0f;
        float panelScale = 0.95f + 0.05f * eased;
        renderedPanelScale = panelScale;
        renderedSlideY = slideY;

        computeLayout();
        pendingTooltip = null;

        // Cinematic backdrop dimmer (#000000 @ 48%)
        g.fill(0, 0, this.width, this.height, GuiTheme.withAlpha(0xFF000000, alpha * 0.48f));

        int yOff = Math.round(slideY);
        g.pose().pushPose();
        g.pose().translate(this.width * 0.5f, this.height * 0.5f, 0.0f);
        g.pose().scale(panelScale, panelScale, 1.0f);
        g.pose().translate(-this.width * 0.5f, -this.height * 0.5f, 0.0f);
        g.pose().translate(0.0f, yOff, 0.0f);

        // Main unified window surface + subtle hairline border
        GuiDrawUtil.fillRoundedRect(g, winX, winY, winW, winH, GuiTheme.RADIUS_WINDOW,
                GuiTheme.withAlpha(GuiTheme.WINDOW_BG, alpha));

        int sideW = contentX - winX;
        int effMouseX = Math.round(this.width * 0.5f + (mouseX - this.width * 0.5f) / panelScale);
        int effMouseY = Math.round(this.height * 0.5f
                + (mouseY - yOff - this.height * 0.5f) / panelScale);

        // Left Sidebar
        sidebar.render(g, this.font, winX, winY, sideW, winH, selectedCategory, effMouseX, effMouseY, dt, alpha);

        // Header bar inside right content area
        renderHeader(g, effMouseX, effMouseY, alpha);

        // Smooth scroll inertia update
        if (scrollTarget < 0.0f) scrollTarget = 0.0f;
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;
        scrollCurrent += (scrollTarget - scrollCurrent) * Math.min(1.0f, dt * GuiTheme.SCROLL_DAMPING);
        if (Math.abs(scrollTarget - scrollCurrent) < 0.25f) scrollCurrent = scrollTarget;

        // Scrollable 2-column (auto 1-column) Module Card Grid
        renderModuleGrid(g, effMouseX, effMouseY, dt, alpha);

        // Outer crisp 1px rounded window border drawn last so edges are razor sharp
        GuiDrawUtil.drawRoundedBorder(g, winX, winY, winW, winH, GuiTheme.RADIUS_WINDOW, 1.0f,
                GuiTheme.withAlpha(GuiTheme.BORDER, alpha));

        g.pose().popPose();

        // Popover & tooltip rendered unshifted above window
        if (colorPopup != null && colorPopup.isOpen()) {
            colorPopup.render(g, this.font, mouseX, mouseY, alpha);
        }
        if (pendingTooltip != null && !pendingTooltip.isEmpty() && !closing) {
            renderTooltip(g, pendingTooltip, mouseX, mouseY, alpha);
        }
    }

    private void renderHeader(GuiGraphics g, int mouseX, int mouseY, float alpha) {
        // Bottom 1px hairline divider for header
        g.fill(contentX, contentY - 1, winX + winW - 1, contentY, GuiTheme.withAlpha(GuiTheme.DIVIDER, alpha));

        // Selected category title (or Search Results)
        boolean searching = !searchQuery.isBlank();
        String title = searching ? "Search Results" : selectedCategory.getDisplayName();
        GuiDrawUtil.drawScaledText(g, this.font, title, contentX + 16, winY + 16, 1.15f,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), true);

        // Search input field
        boolean sHover = mouseX >= searchX && mouseX <= searchX + searchW && mouseY >= searchY && mouseY <= searchY + searchH;
        int sBorder = searchFocused ? GuiTheme.BORDER_FOCUS : (sHover ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER);
        GuiDrawUtil.drawRoundedCard(g, searchX, searchY, searchW, searchH, GuiTheme.RADIUS_CONTROL,
                GuiTheme.withAlpha(GuiTheme.INPUT_BG, alpha), GuiTheme.withAlpha(sBorder, alpha));
        if (searchDisplayText == null || !searchQuery.equals(cachedSearchQuery) || cachedSearchFocused != searchFocused) {
            cachedSearchQuery = searchQuery;
            cachedSearchFocused = searchFocused;
            searchDisplayText = searchQuery.isEmpty() && !searchFocused
                    ? "Search modules..." : searchQuery + (searchFocused ? "|" : "");
        }
        String sText = searchDisplayText;
        int sCol = searchQuery.isEmpty() && !searchFocused ? GuiTheme.TEXT_MUTED : GuiTheme.TEXT_PRIMARY;
        GuiDrawUtil.drawText(g, this.font, sText, searchX + 8, searchY + 7, GuiTheme.withAlpha(sCol, alpha), false);

        if (!searchQuery.isEmpty()) {
            boolean clrHover = mouseX >= searchX + searchW - 16 && mouseX <= searchX + searchW && mouseY >= searchY && mouseY <= searchY + searchH;
            GuiDrawUtil.drawText(g, this.font, "x", searchX + searchW - 11, searchY + 6.5f,
                    GuiTheme.withAlpha(clrHover ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_MUTED, alpha), false);
        }

        // Pause-on-Open tiny toggle
        boolean pauses = ConfigManager.getInstance().isPauseOnGui();
        boolean pHover = mouseX >= pauseX && mouseX <= pauseX + pauseW && mouseY >= pauseY && mouseY <= pauseY + pauseH;
        GuiDrawUtil.drawRoundedCard(g, pauseX, pauseY, pauseW, pauseH, GuiTheme.RADIUS_CONTROL,
                GuiTheme.withAlpha(pauses ? GuiTheme.CARD_ACTIVE : GuiTheme.CARD_BG, alpha),
                GuiTheme.withAlpha(pHover ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER, alpha));
        String pLabel = pauses ? "Pause: On" : "Pause: Off";
        int pw = GuiDrawUtil.textWidth(this.font, pLabel, false);
        GuiDrawUtil.drawText(g, this.font, pLabel, pauseX + (pauseW - pw) * 0.5f, pauseY + 6,
                GuiTheme.withAlpha(pauses ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_MUTED, alpha), false);

        // Close button (x)
        boolean cHover = mouseX >= closeX && mouseX <= closeX + 20 && mouseY >= closeY && mouseY <= closeY + 20;
        if (cHover) {
            GuiDrawUtil.fillRoundedRect(g, closeX, closeY, 20, 20, 5.0f, GuiTheme.withAlpha(GuiTheme.CARD_HOVER, alpha));
        }
        int xCol = GuiTheme.withAlpha(cHover ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_MUTED, alpha);
        GuiDrawUtil.drawLine(g, closeX + 6.5f, closeY + 6.5f, closeX + 13.5f, closeY + 13.5f, 1.2f, xCol);
        GuiDrawUtil.drawLine(g, closeX + 13.5f, closeY + 6.5f, closeX + 6.5f, closeY + 13.5f, 1.2f, xCol);
    }

    private void renderModuleGrid(GuiGraphics g, int mouseX, int mouseY, float dt, float alpha) {
        List<ModuleCard> list = getVisibleCards();
        int pad = 14;
        int gap = 10;
        int availW = contentW - pad * 2;
        int cols = availW >= GuiTheme.TWO_COL_MIN_CONTENT_WIDTH ? 2 : 1;
        int colW = (availW - gap * (cols - 1)) / cols;
        int colY0 = contentY + pad - Math.round(scrollCurrent);
        int colY1 = colY0;

        g.enableScissor(contentX + 1, contentY, winX + winW - 1, contentY + contentH - 2);

        if (list.isEmpty()) {
            if (emptyResultsLabel == null) {
                emptyResultsLabel = "No modules match \"" + searchQuery + "\"";
            }
            int ew = GuiDrawUtil.textWidth(this.font, emptyResultsLabel, false);
            GuiDrawUtil.drawText(g, this.font, emptyResultsLabel, contentX + (contentW - ew) * 0.5f, contentY + 42,
                    GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, alpha), false);
            maxScroll = 0.0f;
        } else {
            for (ModuleCard card : list) {
                // Place card in shortest column (clean masonry balance for expanded cards)
                int col = cols == 2 && colY1 < colY0 ? 1 : 0;
                int cx = contentX + pad + col * (colW + gap);
                int cy = col == 0 ? colY0 : colY1;
                int ch = card.getHeight(dt);
                if (cy + ch >= contentY && cy <= contentY + contentH) {
                    boolean insideViewport = mouseY >= contentY && mouseY <= contentY + contentH;
                    card.render(g, this.font, cx, cy, colW, insideViewport ? mouseX : -999, insideViewport ? mouseY : -999, dt, alpha);
                }
                if (col == 0) {
                    colY0 += ch + gap;
                } else {
                    colY1 += ch + gap;
                }
            }
            int tallest = Math.max(colY0, colY1) + Math.round(scrollCurrent) - contentY;
            maxScroll = Math.max(0.0f, tallest + pad - contentH);
        }

        g.disableScissor();

        // Ultra-subtle scrollbar thumb on right edge
        if (maxScroll > 1.0f) {
            float trackH = contentH - 12.0f;
            float visibleRatio = contentH / (contentH + maxScroll);
            float thumbH = Math.max(20.0f, trackH * visibleRatio);
            float thumbY = contentY + 6.0f + (trackH - thumbH) * (scrollCurrent / maxScroll);
            GuiDrawUtil.fillRoundedRect(g, winX + winW - 5, thumbY, 2.5f, thumbH, 1.25f,
                    GuiTheme.withAlpha(GuiTheme.BORDER_HOVER, alpha));
        }
    }

    private void renderTooltip(GuiGraphics g, String text, int mx, int my, float alpha) {
        int tw = GuiDrawUtil.textWidth(this.font, text, false);
        int bx = mx + 12;
        int by = my + 12;
        if (bx + tw + 14 > this.width) bx = this.width - tw - 16;
        if (by + 20 > this.height) by = my - 22;
        GuiDrawUtil.drawRoundedCard(g, bx, by, tw + 14, 18, 5.0f,
                GuiTheme.withAlpha(GuiTheme.POPUP_BG, alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER_HOVER, alpha));
        GuiDrawUtil.drawText(g, this.font, text, bx + 7, by + 5,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), false);
    }

    private List<ModuleCard> getVisibleCards() {
        if (visibleCardsDirty) {
            visibleCards.clear();
            if (!searchQuery.isBlank()) {
                String q = searchQuery.trim().toLowerCase(Locale.ROOT);
                for (Module m : ModuleManager.getInstance().getModules()) {
                    if (m.getName().toLowerCase(Locale.ROOT).contains(q)
                            || m.getDescription().toLowerCase(Locale.ROOT).contains(q)
                            || m.getCategory().getDisplayName().toLowerCase(Locale.ROOT).contains(q)) {
                        visibleCards.add(cards.get(m));
                    }
                }
            } else {
                for (Module m : ModuleManager.getInstance().getModules(selectedCategory)) {
                    visibleCards.add(cards.get(m));
                }
            }
            long transitionStart = System.nanoTime();
            for (int i = 0; i < visibleCards.size(); i++) {
                visibleCards.get(i).startEntrance(transitionStart, i);
            }
            visibleCardsDirty = false;
        }
        return visibleCards;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        computeLayout();

        // Color picker takes priority
        if (colorPopup != null && colorPopup.isOpen()) {
            if (colorPopup.mouseClicked(mx, my, button)) {
                return true;
            }
            if (!colorPopup.isOpen()) {
                colorPopup = null;
            }
        }
        mx = toPanelX(mx);
        my = toPanelY(my);

        // Allow Mouse4/Mouse5 capture while a module card is listening
        for (ModuleCard card : cards.values()) {
            if (card.isListeningBind() && button >= 2) {
                return card.mouseClicked(0, 0, 100, 10, 10, button);
            }
        }

        // Clicking outside window closes cleanly
        if (mx < winX || mx > winX + winW || my < winY || my > winY + winH) {
            onClose();
            return true;
        }

        // Sidebar clicks
        int sideW = contentX - winX;
        if (mx < contentX) {
            searchFocused = false;
            return sidebar.mouseClicked(winX, winY, sideW, winH, mx, my, button);
        }

        // Header clicks
        if (my < contentY) {
            if (mx >= closeX && mx <= closeX + 20 && my >= closeY && my <= closeY + 20 && button == 0) {
                onClose();
                return true;
            }
            if (mx >= pauseX && mx <= pauseX + pauseW && my >= pauseY && my <= pauseY + pauseH && button == 0) {
                ConfigManager.getInstance().setPauseOnGui(!ConfigManager.getInstance().isPauseOnGui());
                return true;
            }
            if (mx >= searchX && mx <= searchX + searchW && my >= searchY && my <= searchY + searchH) {
                if (!searchQuery.isEmpty() && mx >= searchX + searchW - 16) {
                    updateSearchQuery("");
                } else {
                    searchFocused = true;
                }
                return true;
            }
            searchFocused = false;
            return true;
        }
        searchFocused = false;

        // Module grid clicks
        List<ModuleCard> list = getVisibleCards();
        int pad = 14;
        int gap = 10;
        int availW = contentW - pad * 2;
        int cols = availW >= GuiTheme.TWO_COL_MIN_CONTENT_WIDTH ? 2 : 1;
        int colW = (availW - gap * (cols - 1)) / cols;
        int[] colY = new int[cols];
        for (int i = 0; i < cols; i++) {
            colY[i] = contentY + pad - Math.round(scrollCurrent);
        }
        for (ModuleCard card : list) {
            int col = 0;
            for (int i = 1; i < cols; i++) {
                if (colY[i] < colY[col]) col = i;
            }
            int cx = contentX + pad + col * (colW + gap);
            int cy = colY[col];
            int ch = card.getHeight(0.0f);
            if (card.mouseClicked(cx, cy, colW, mx, my, button)) {
                return true;
            }
            colY[col] += ch + gap;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (colorPopup != null && colorPopup.isOpen() && colorPopup.mouseDragged(mx, my)) {
            return true;
        }
        double screenMx = mx;
        double screenMy = my;
        mx = toPanelX(mx);
        my = toPanelY(my);
        int pad = 14;
        int gap = 10;
        int availW = contentW - pad * 2;
        int cols = availW >= GuiTheme.TWO_COL_MIN_CONTENT_WIDTH ? 2 : 1;
        int colW = (availW - gap * (cols - 1)) / cols;
        int[] colY = new int[cols];
        for (int i = 0; i < cols; i++) colY[i] = contentY + pad - Math.round(scrollCurrent);
        for (ModuleCard card : getVisibleCards()) {
            int col = 0;
            for (int i = 1; i < cols; i++) {
                if (colY[i] < colY[col]) col = i;
            }
            int cx = contentX + pad + col * (colW + gap);
            card.mouseDragged(cx, colW, mx);
            colY[col] += card.getHeight(0.0f) + gap;
        }
        return super.mouseDragged(screenMx, screenMy, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (colorPopup != null) {
            colorPopup.mouseReleased();
        }
        for (ModuleCard card : cards.values()) {
            card.mouseReleased();
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        double screenMx = mx;
        double screenMy = my;
        mx = toPanelX(mx);
        my = toPanelY(my);
        if (mx >= contentX && mx <= winX + winW && my >= contentY && my <= winY + winH) {
            scrollTarget = Math.max(0.0f, Math.min(maxScroll, scrollTarget - (float) (delta * 34.0)));
            return true;
        }
        return super.mouseScrolled(screenMx, screenMy, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (closing && (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT || keyCode == GLFW.GLFW_KEY_ESCAPE)) {
            finishClose();
            return true;
        }
        if (colorPopup != null && colorPopup.isOpen() && colorPopup.keyPressed(keyCode)) {
            return true;
        }
        for (ModuleCard card : cards.values()) {
            if (card.keyPressed(keyCode)) {
                return true;
            }
        }
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
                updateSearchQuery(searchQuery.substring(0, searchQuery.length() - 1));
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT || keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (searchFocused) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (colorPopup != null && colorPopup.isOpen() && colorPopup.charTyped(codePoint)) {
            return true;
        }
        for (ModuleCard card : cards.values()) {
            if (card.charTyped(codePoint)) {
                return true;
            }
        }
        if (searchFocused && codePoint >= 32 && codePoint != 127) {
            updateSearchQuery(searchQuery + codePoint);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }
}
