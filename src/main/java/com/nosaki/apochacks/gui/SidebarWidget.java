package com.nosaki.apochacks.gui;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.util.AnimUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Locale;

/**
 * Fixed-width monochrome left sidebar for Nosa Panel:
 * - Top-left Brand Block: Logo PNG (aspect-fit, linear filter) + "Nosa Panel" + "1.0" pill
 * - Middle: Category tabs with vector icons, active count badges, and sliding 2px white indicator
 * - Bottom pinned footer: Profile Switcher, Edit HUD, Panic button, and compact keybind legend
 */
public class SidebarWidget {
    private static final int TAB_HEIGHT = 28;
    private static final int TAB_GAP = 3;
    private static final Category[] CATEGORIES = Category.values();

    private final ClickGuiScreen screen;
    private final float[] tabHoverAnims = new float[CATEGORIES.length];
    private final int[] lastEnabledCounts = new int[CATEGORIES.length];
    private final String[] enabledCountLabels = new String[CATEGORIES.length];
    private float indicatorY = -1.0f;
    private float indicatorHeight = TAB_HEIGHT - 12.0f;
    private long panicArmUntilMs = 0L;
    private String lastProfile;
    private String cachedProfileTitle;

    public SidebarWidget(ClickGuiScreen screen) {
        this.screen = screen;
        java.util.Arrays.fill(lastEnabledCounts, -1);
    }

    public void render(GuiGraphics g, Font font, int x, int y, int width, int height,
                       Category activeCategory, int mouseX, int mouseY, float dt, float alpha) {
        // Sidebar surface + 1px right border
        GuiDrawUtil.fillLeftRoundedRect(g, x, y, width, height, GuiTheme.RADIUS_WINDOW,
                GuiTheme.withAlpha(GuiTheme.SIDEBAR_BG, alpha));
        g.fill(x + width - 1, y + 1, x + width, y + height - 1, GuiTheme.withAlpha(GuiTheme.BORDER, alpha));

        // ---- Top-Left Brand Block (Logo + "Nosa Panel" underneath + "1.0" pill) ----
        int brandPad = 16;
        float logoBoxSize = 38.0f;
        float logoX = x + (width - logoBoxSize) * 0.5f;
        float logoY = y + brandPad;
        LogoRenderer.drawAspectFit(g, logoX, logoY, logoBoxSize, logoBoxSize, alpha);

        float textY = logoY + logoBoxSize + 6.0f;
        float brandScale = 1.05f;
        float tracking = 0.35f;
        float brandW = GuiDrawUtil.measureSpacedText(font, GuiTheme.BRAND_NAME, brandScale, tracking, true);
        GuiDrawUtil.drawSpacedText(g, font, GuiTheme.BRAND_NAME,
                x + (width - brandW) * 0.5f, textY, brandScale, tracking,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), true);

        // Minimal monochrome version pill
        float verY = textY + 13.0f;
        String ver = GuiTheme.BRAND_VERSION;
        int vw = GuiDrawUtil.textWidth(font, ver, false);
        float pillW = vw + 10.0f;
        float pillX = x + (width - pillW) * 0.5f;
        GuiDrawUtil.drawRoundedCard(g, pillX, verY, pillW, 12.0f, GuiTheme.RADIUS_PILL,
                GuiTheme.withAlpha(GuiTheme.CARD_BG, alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER, alpha));
        GuiDrawUtil.drawText(g, font, ver, pillX + 5.0f, verY + 2.0f,
                GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, alpha), false);

        // 1px #1A1A1E horizontal hairline divider
        int divY = (int) (verY + 22.0f);
        g.fill(x + 14, divY, x + width - 14, divY + 1, GuiTheme.withAlpha(GuiTheme.DIVIDER, alpha));

        // ---- Category Tabs ----
        int tabStartY = divY + 10;
        int tabX = x + 10;
        int tabW = width - 20;

        int activeIdx = 0;
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (CATEGORIES[i] == activeCategory) activeIdx = i;
        }
        float targetIndY = tabStartY + activeIdx * (TAB_HEIGHT + TAB_GAP) + TAB_HEIGHT * 0.5f;
        if (indicatorY < 0.0f) {
            indicatorY = targetIndY;
        } else {
            indicatorY = AnimUtil.expLerp(indicatorY, targetIndY, 13.0f, dt);
        }
        float targetIndicatorHeight = TAB_HEIGHT - 12.0f
                + Math.min(4.0f, Math.abs(targetIndY - indicatorY) * 0.08f);
        indicatorHeight = AnimUtil.expLerp(indicatorHeight, targetIndicatorHeight, 13.0f, dt);

        for (int i = 0; i < CATEGORIES.length; i++) {
            Category cat = CATEGORIES[i];
            int ty = tabStartY + i * (TAB_HEIGHT + TAB_GAP);
            boolean active = cat == activeCategory;
            boolean hovered = mouseX >= tabX && mouseX <= tabX + tabW && mouseY >= ty && mouseY <= ty + TAB_HEIGHT;
            tabHoverAnims[i] = AnimUtil.expLerp(tabHoverAnims[i], hovered ? 1.0f : 0.0f, 15.0f, dt);

            float bgAlpha = active ? 0.5f + tabHoverAnims[i] * 0.25f : tabHoverAnims[i] * 0.45f;
            if (bgAlpha > 0.005f) {
                GuiDrawUtil.fillRoundedRect(g, tabX, ty, tabW, TAB_HEIGHT, GuiTheme.RADIUS_CONTROL,
                        GuiTheme.withAlpha(active ? GuiTheme.CARD_ACTIVE : GuiTheme.CARD_HOVER, alpha * bgAlpha));
            }

            float nudge = (active ? 1.5f : 0.0f) + tabHoverAnims[i] * 2.5f;
            int iconColor = GuiTheme.withAlpha(active ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_SECONDARY, alpha);
            GuiDrawUtil.drawCategoryIcon(g, cat, tabX + 14 + nudge, ty + TAB_HEIGHT * 0.5f, iconColor);

            GuiDrawUtil.drawText(g, font, cat.getDisplayName(), tabX + 26 + nudge, ty + 10,
                    GuiTheme.withAlpha(active ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_SECONDARY, alpha), active);

            int activeCount = countEnabled(cat);
            if (activeCount > 0) {
                if (lastEnabledCounts[i] != activeCount) {
                    lastEnabledCounts[i] = activeCount;
                    enabledCountLabels[i] = Integer.toString(activeCount);
                }
                String cStr = enabledCountLabels[i];
                int cw = GuiDrawUtil.textWidth(font, cStr, false);
                GuiDrawUtil.drawText(g, font, cStr, tabX + tabW - cw - 8, ty + 10,
                        GuiTheme.withAlpha(active ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_MUTED, alpha), false);
            } else {
                lastEnabledCounts[i] = 0;
                enabledCountLabels[i] = "";
            }
        }

        // Smoothly sliding 2px vertical #FAFAFA active indicator bar
        GuiDrawUtil.fillRoundedRect(g, tabX, indicatorY - indicatorHeight * 0.5f, 2.0f, indicatorHeight, 1.0f,
                GuiTheme.withAlpha(GuiTheme.INDICATOR_BAR, alpha));

        // ---- Bottom Pinned Footer ----
        int footerTop = y + height - 92;
        g.fill(x + 14, footerTop, x + width - 14, footerTop + 1, GuiTheme.withAlpha(GuiTheme.DIVIDER, alpha));

        // Profile Switcher pill
        int profY = footerTop + 9;
        String prof = ConfigManager.getInstance().getActiveProfile();
        if (!prof.equals(lastProfile)) {
            lastProfile = prof;
            cachedProfileTitle = capitalize(prof);
        }
        String profTitle = cachedProfileTitle;
        boolean profHover = mouseX >= tabX && mouseX <= tabX + tabW && mouseY >= profY && mouseY <= profY + 20;
        GuiDrawUtil.drawRoundedCard(g, tabX, profY, tabW, 20, GuiTheme.RADIUS_CONTROL,
                GuiTheme.withAlpha(profHover ? GuiTheme.CARD_ACTIVE : GuiTheme.CARD_BG, alpha),
                GuiTheme.withAlpha(profHover ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER, alpha));
        GuiDrawUtil.drawText(g, font, "Profile", tabX + 8, profY + 6,
                GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, alpha), false);
        int pw = GuiDrawUtil.textWidth(font, profTitle, true);
        GuiDrawUtil.drawText(g, font, profTitle, tabX + tabW - pw - 8, profY + 6,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha), true);

        // Edit HUD + Panic row
        int btnY = profY + 25;
        int halfW = (tabW - 4) / 2;
        boolean hudHover = mouseX >= tabX && mouseX <= tabX + halfW && mouseY >= btnY && mouseY <= btnY + 20;
        GuiDrawUtil.drawRoundedCard(g, tabX, btnY, halfW, 20, GuiTheme.RADIUS_CONTROL,
                GuiTheme.withAlpha(hudHover ? GuiTheme.CARD_ACTIVE : GuiTheme.CARD_BG, alpha),
                GuiTheme.withAlpha(hudHover ? GuiTheme.BORDER_HOVER : GuiTheme.BORDER, alpha));
        String hudLbl = "Edit HUD";
        int hw = GuiDrawUtil.textWidth(font, hudLbl, false);
        GuiDrawUtil.drawText(g, font, hudLbl, tabX + (halfW - hw) * 0.5f, btnY + 6,
                GuiTheme.withAlpha(hudHover ? GuiTheme.TEXT_PRIMARY : GuiTheme.TEXT_SECONDARY, alpha), false);

        int panX = tabX + halfW + 4;
        boolean panicArmed = System.currentTimeMillis() < panicArmUntilMs;
        boolean panHover = mouseX >= panX && mouseX <= panX + halfW && mouseY >= btnY && mouseY <= btnY + 20;
        int panBg = panicArmed ? GuiTheme.SEMANTIC_DANGER_BG : (panHover ? GuiTheme.SEMANTIC_DANGER_BG : GuiTheme.CARD_BG);
        int panBrd = (panicArmed || panHover) ? GuiTheme.SEMANTIC_DANGER : GuiTheme.BORDER;
        int panTxt = (panicArmed || panHover) ? GuiTheme.SEMANTIC_DANGER : GuiTheme.TEXT_SECONDARY;
        GuiDrawUtil.drawRoundedCard(g, panX, btnY, halfW, 20, GuiTheme.RADIUS_CONTROL,
                GuiTheme.withAlpha(panBg, alpha), GuiTheme.withAlpha(panBrd, alpha));
        String panLbl = panicArmed ? "Confirm?" : "Panic";
        int panW = GuiDrawUtil.textWidth(font, panLbl, false);
        GuiDrawUtil.drawText(g, font, panLbl, panX + (halfW - panW) * 0.5f, btnY + 6,
                GuiTheme.withAlpha(panTxt, alpha), panicArmed);

        // Keybind legend
        String legend = "RShift Close · F8 Hide · F10";
        float legScale = 0.80f;
        float legW = font.width(GuiDrawUtil.styled(legend, false)) * legScale;
        GuiDrawUtil.drawScaledText(g, font, legend, x + (width - legW) * 0.5f, y + height - 14,
                legScale, GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, alpha), false);
    }

    public boolean mouseClicked(int x, int y, int width, int height, double mx, double my, int button) {
        if (mx < x || mx > x + width || my < y || my > y + height) {
            return false;
        }
        int tabX = x + 10;
        int tabW = width - 20;
        int divY = (int) (y + 16 + 38 + 6 + 13 + 22);
        int tabStartY = divY + 10;
        Category[] cats = Category.values();

        for (int i = 0; i < cats.length; i++) {
            int ty = tabStartY + i * (TAB_HEIGHT + TAB_GAP);
            if (mx >= tabX && mx <= tabX + tabW && my >= ty && my <= ty + TAB_HEIGHT && button == 0) {
                screen.selectCategory(cats[i]);
                return true;
            }
        }

        int footerTop = y + height - 92;
        int profY = footerTop + 9;
        if (mx >= tabX && mx <= tabX + tabW && my >= profY && my <= profY + 20) {
            List<String> profiles = ConfigManager.PROFILES;
            int idx = profiles.indexOf(ConfigManager.getInstance().getActiveProfile());
            if (idx < 0) idx = 0;
            int next = Math.floorMod(idx + (button == 1 ? -1 : 1), profiles.size());
            ConfigManager.getInstance().switchProfile(profiles.get(next));
            screen.refreshKeybindConflicts();
            return true;
        }

        int btnY = profY + 25;
        int halfW = (tabW - 4) / 2;
        if (mx >= tabX && mx <= tabX + halfW && my >= btnY && my <= btnY + 20 && button == 0) {
            ConfigManager.getInstance().flushImmediate();
            Minecraft.getInstance().setScreen(new HudEditorScreen(screen));
            return true;
        }

        int panX = tabX + halfW + 4;
        if (mx >= panX && mx <= panX + halfW && my >= btnY && my <= btnY + 20 && button == 0) {
            long now = System.currentTimeMillis();
            if (now < panicArmUntilMs) {
                panicArmUntilMs = 0L;
                ModuleManager.getInstance().fullPanic();
            } else {
                panicArmUntilMs = now + 3000L;
            }
            return true;
        }

        return true;
    }

    private int countEnabled(Category cat) {
        int count = 0;
        for (Module m : ModuleManager.getInstance().getModules(cat)) {
            if (m.isEnabled()) count++;
        }
        return count;
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "Default";
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }
}
