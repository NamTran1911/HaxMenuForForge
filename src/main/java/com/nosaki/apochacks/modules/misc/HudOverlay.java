package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.gui.GuiDrawUtil;
import com.nosaki.apochacks.gui.GuiTheme;
import com.nosaki.apochacks.gui.LogoRenderer;
import com.nosaki.apochacks.util.AnimUtil;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * Monochrome studio-grade in-game HUD matching Nosa Panel:
 * - Frosted Brand Watermark pill with crisp aspect-fit nosa_logo.png
 * - Minimalist ArrayList with 1.5px white edge bar
 * - Compact Horde Counter pill with clean dot separator
 */
public class HudOverlay extends Module {
    private static final Comparator<RowState> ROW_ORDER = (left, right) -> Integer.compare(right.width, left.width);
    private static final Component WATERMARK_TEXT = GuiDrawUtil.styled(GuiTheme.BRAND_NAME, true);
    private static final Component HOSTILES_LABEL = GuiDrawUtil.styled("Hostiles: ", false);
    private static final Component HORDE_SEPARATOR = GuiDrawUtil.styled("  ·  ", false);
    private static final Component NEAREST_LABEL = GuiDrawUtil.styled("Nearest: ", false);

    public final BoolSetting showWatermark = addSetting(new BoolSetting(
            "Watermark", "Show Nosa Panel frosted logo pill", true
    ));
    public final BoolSetting showArrayList = addSetting(new BoolSetting(
            "Show ArrayList", "Show active modules in minimal monochrome", true
    ));
    public final BoolSetting showHordeCounter = addSetting(new BoolSetting(
            "Horde Counter", "Show nearby hostile count and nearest distance", true
    ));

    private final ArrayList<RowState> rows = new ArrayList<>();
    private final AnimUtil.FrameClock frameClock = new AnimUtil.FrameClock();
    private Font cachedFont;
    private int watermarkNameWidth;
    private int hostilesLabelWidth;
    private int separatorWidth;
    private int nearestLabelWidth;
    private boolean rowsInitialized;
    private boolean rowsDirty = true;
    private float hudAlpha = 1.0f;
    private int cachedHostileCount = -1;
    private int cachedNearestDistance = Integer.MIN_VALUE;
    private Component cachedCountComponent = GuiDrawUtil.styled("0", true);
    private Component cachedDistanceComponent = GuiDrawUtil.styled("--", true);
    private float hordePulseProgress = 1.0f;

    public HudOverlay() {
        super("HudOverlay", "Minimal monochrome Nosa Panel watermark, list, and horde pill", Category.MISC);
        setEnabled(true, false);
    }

    @Override
    public boolean isShowInArrayList() {
        return false;
    }

    @Override
    protected void onDisable() {
        resetAnimationState();
    }

    @Override
    public void onLevelReset() {
        resetAnimationState();
    }

    private void resetAnimationState() {
        frameClock.reset();
        hudAlpha = 1.0f;
        rowsDirty = true;
        cachedFont = null;
        cachedHostileCount = -1;
        cachedNearestDistance = Integer.MIN_VALUE;
        cachedCountComponent = GuiDrawUtil.styled("0", true);
        cachedDistanceComponent = GuiDrawUtil.styled("--", true);
        hordePulseProgress = 1.0f;
        for (RowState row : rows) {
            row.slideAnim = 0.0f;
            row.alphaAnim = 0.0f;
            row.wasEligible = false;
        }
    }

    @Override
    public void onRenderHUD(GuiGraphics g, float partialTick, int screenW, int screenH) {
        if (!inGame()) {
            return;
        }
        float dt = frameClock.tick();
        float hideTarget = ModuleManager.getInstance().isSoftHidden() ? 0.0f : 1.0f;
        hudAlpha = AnimUtil.expLerp(hudAlpha, hideTarget, 14.0f, dt);
        if (hudAlpha <= 0.005f && hideTarget == 0.0f) {
            return;
        }
        Font font = MC.font;
        if (cachedFont != font) {
            watermarkNameWidth = font.width(WATERMARK_TEXT);
            hostilesLabelWidth = font.width(HOSTILES_LABEL);
            separatorWidth = font.width(HORDE_SEPARATOR);
            nearestLabelWidth = font.width(NEAREST_LABEL);
        }
        updateRows(font, dt);

        // ---- Brand Watermark (tiny crisp nosa_logo.png + "Nosa Panel") ----
        if (showWatermark.get()) {
            ConfigManager.HudAnchor wm = ConfigManager.getInstance().getHudAnchor("watermark");
            int x = Math.round(wm.relX * screenW);
            int y = Math.round(wm.relY * screenH);
            int w = 6 + 15 + 6 + watermarkNameWidth + 9;
            int h = 20;
            GuiDrawUtil.drawRoundedCard(g, x, y, w, h, GuiTheme.RADIUS_HUD,
                    GuiTheme.withAlpha(GuiTheme.HUD_WATERMARK_BG, hudAlpha),
                    GuiTheme.withAlpha(GuiTheme.BORDER, hudAlpha));
            LogoRenderer.drawAspectFit(g, x + 6, y + 3, 14, 14, hudAlpha);
            drawCachedText(g, font, WATERMARK_TEXT, x + 26, y + 6,
                    GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, hudAlpha));
        }

        // ---- Minimal Monochrome ArrayList ----
        if (showArrayList.get()) {
            ConfigManager.HudAnchor al = ConfigManager.getInstance().getHudAnchor("arraylist");
            int anchorX = Math.round(al.relX * screenW);
            int y = Math.round(al.relY * screenH);
            boolean alignRight = al.relX >= 0.5f;

            for (RowState row : rows) {
                if (row.alphaAnim <= 0.02f) {
                    continue;
                }
                float rowAlpha = row.alphaAnim * hudAlpha;
                int w = row.width;
                int h = 13;
                int baseX = alignRight ? Math.max(2, anchorX - w) : anchorX;
                int x = baseX + Math.round((1.0f - row.slideAnim) * (alignRight ? w + 8 : -w - 8));

                g.fill(x, y, x + w, y + h, GuiTheme.withAlpha(GuiTheme.HUD_ARRAYLIST_BG, rowAlpha));
                if (alignRight) {
                    GuiDrawUtil.fillRoundedRect(g, x + w - 1.5f, y + 1, 1.5f, h - 2, 0.75f,
                            GuiTheme.withAlpha(GuiTheme.INDICATOR_BAR, rowAlpha));
                } else {
                    GuiDrawUtil.fillRoundedRect(g, x, y + 1, 1.5f, h - 2, 0.75f,
                            GuiTheme.withAlpha(GuiTheme.INDICATOR_BAR, rowAlpha));
                }
                int tx = x + 5;
                drawCachedText(g, font, row.nameComponent, tx, y + 2.5f,
                        GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, rowAlpha));
                if (row.suffixComponent != null) {
                    drawCachedText(g, font, row.suffixComponent, tx + row.nameWidth, y + 2.5f,
                            GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, rowAlpha));
                }
                y += h;
            }
        }

        // ---- Minimal Horde Counter Pill ----
        if (showHordeCounter.get()) {
            int hostileCount = 0;
            double nearest = Double.POSITIVE_INFINITY;
            EntityClassifier classifier = EntityClassifier.getInstance();
            for (Entity entity : MC.level.entitiesForRendering()) {
                if (entity instanceof LivingEntity living && classifier.isHostile(living)) {
                    double d = MC.player.distanceTo(living);
                    if (d <= 64.0) {
                        hostileCount++;
                        if (d < nearest) {
                            nearest = d;
                        }
                    }
                }
            }
            int nearestDistance = hostileCount == 0 ? -1 : (int) Math.round(nearest);
            if (hostileCount != cachedHostileCount || nearestDistance != cachedNearestDistance) {
                if (hostileCount > cachedHostileCount) {
                    hordePulseProgress = 0.0f;
                }
                cachedHostileCount = hostileCount;
                cachedNearestDistance = nearestDistance;
                cachedCountComponent = GuiDrawUtil.styled(Integer.toString(hostileCount), true);
                cachedDistanceComponent = GuiDrawUtil.styled(
                        nearestDistance < 0 ? "--" : nearestDistance + "m", true
                );
            }
            if (hordePulseProgress < 1.0f) {
                hordePulseProgress = Math.min(1.0f, hordePulseProgress + dt / 0.24f);
            }
            float pulse = (float) Math.sin(hordePulseProgress * Math.PI);
            float countScale = 1.0f + 0.12f * pulse;
            float countAlpha = hudAlpha * (1.0f - 0.15f * pulse);
            int countWidth = font.width(cachedCountComponent);
            int w = hostilesLabelWidth
                    + countWidth
                    + separatorWidth
                    + nearestLabelWidth
                    + font.width(cachedDistanceComponent)
                    + 18;
            int h = 18;
            ConfigManager.HudAnchor ha = ConfigManager.getInstance().getHudAnchor("horde");
            int x = Math.max(2, Math.min(screenW - w - 2, Math.round(ha.relX * screenW) - w / 2));
            int y = Math.max(2, Math.min(screenH - h - 2, Math.round(ha.relY * screenH)));

            GuiDrawUtil.drawRoundedCard(g, x, y, w, h, GuiTheme.RADIUS_PILL,
                    GuiTheme.withAlpha(GuiTheme.HUD_WATERMARK_BG, hudAlpha),
                    GuiTheme.withAlpha(GuiTheme.BORDER, hudAlpha));
            float cx = x + 9;
            drawCachedText(g, font, HOSTILES_LABEL, cx, y + 5,
                    GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, hudAlpha));
            cx += hostilesLabelWidth;
            g.pose().pushPose();
            g.pose().translate(cx + countWidth * 0.5f, y + 9.0f, 0.0f);
            g.pose().scale(countScale, countScale, 1.0f);
            g.pose().translate(-(cx + countWidth * 0.5f), -(y + 9.0f), 0.0f);
            drawCachedText(g, font, cachedCountComponent, cx, y + 5,
                    GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, countAlpha));
            g.pose().popPose();
            cx += countWidth;
            drawCachedText(g, font, HORDE_SEPARATOR, cx, y + 5,
                    GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, hudAlpha));
            cx += separatorWidth;
            drawCachedText(g, font, NEAREST_LABEL, cx, y + 5,
                    GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, hudAlpha));
            cx += nearestLabelWidth;
            drawCachedText(g, font, cachedDistanceComponent, cx, y + 5,
                    GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, hudAlpha));
        }
    }

    private void updateRows(Font font, float dt) {
        if (!rowsInitialized || rows.size() != ModuleManager.getInstance().getModules().size()) {
            rows.clear();
            for (Module module : ModuleManager.getInstance().getModules()) {
                rows.add(new RowState(module));
            }
            rowsInitialized = true;
            rowsDirty = true;
        }
        boolean fontChanged = cachedFont != font;
        cachedFont = font;
        for (RowState row : rows) {
            Module module = row.module;
            boolean eligible = module.isEnabled() && module.isShowInArrayList();
            if (eligible != row.wasEligible) {
                rowsDirty = true;
                row.wasEligible = eligible;
            }

            String name = module.getName();
            String suffix = module.getHudSuffix();
            boolean labelChanged = row.name == null || !row.name.equals(name) || !row.suffix.equals(suffix);
            if (labelChanged || fontChanged) {
                row.name = name;
                row.suffix = suffix;
                row.suffixLabel = suffix.isEmpty() ? "" : " " + suffix;
                row.nameComponent = GuiDrawUtil.styled(name, false);
                row.suffixComponent = suffix.isEmpty() ? null : GuiDrawUtil.styled(row.suffixLabel, false);
                row.nameWidth = font.width(row.nameComponent);
                row.width = row.nameWidth + (row.suffixComponent == null ? 0 : font.width(row.suffixComponent)) + 12;
                rowsDirty = true;
            }

            float target = eligible ? 1.0f : 0.0f;
            row.slideAnim = AnimUtil.expLerp(row.slideAnim, target, eligible ? 12.0f : 14.0f, dt);
            row.alphaAnim = AnimUtil.expLerp(row.alphaAnim, target, 14.0f, dt);
        }
        if (rowsDirty) {
            rows.sort(ROW_ORDER);
            rowsDirty = false;
        }
    }

    private static void drawCachedText(GuiGraphics graphics, Font font, Component text, float x, float y, int color) {
        if (((color >>> 24) & 0xFF) >= 4) {
            graphics.drawString(font, text, Math.round(x), Math.round(y), color, false);
        }
    }

    private static final class RowState {
        private final Module module;
        private String name;
        private String suffix = "";
        private String suffixLabel = "";
        private Component nameComponent;
        private Component suffixComponent;
        private int nameWidth;
        private int width;
        private float slideAnim;
        private float alphaAnim;
        private boolean wasEligible;

        private RowState(Module module) {
            this.module = module;
        }
    }
}
