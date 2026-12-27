package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ColorSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.render.HudRenderer;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import com.nosaki.apochacks.util.EntityClassifier;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Iterator;

/**
 * 2-tier LOD Hostile ESP covering ALL vanilla and modded hostile creatures.
 * - < 32m: corner box + HP bar + name + mod badge + distance
 * - 32–96m: compact mini-box
 * - Optional Tracers & numerically stable Off-screen Threat Arrows (amber -> red by proximity)
 */
public class HostileESP extends Module {
    public final NumberSetting maxDistance = addSetting(new NumberSetting(
            "Max Distance", "Maximum hostile ESP range", 96.0, 24.0, 128.0, 4.0, "m"
    ));
    public final NumberSetting detailDistance = addSetting(new NumberSetting(
            "Detail LOD", "Full corner box + HP + label range", 32.0, 12.0, 64.0, 2.0, "m"
    ));
    public final NumberSetting lineWidth = addSetting(new NumberSetting(
            "Line Width", "Physical line thickness for YouTube clarity", 1.75, 1.0, 4.0, 0.25, "px"
    ));
    public final BoolSetting showLabels = addSetting(new BoolSetting(
            "Labels", "Draw outlined name, mod badge, and distance", true
    ));
    public final BoolSetting showHealthBar = addSetting(new BoolSetting(
            "Health Bar", "Draw vertical HP bar next to corner boxes", true
    ));
    public final BoolSetting showTracers = addSetting(new BoolSetting(
            "Tracers", "Draw thin tracer lines to nearby hostiles", false
    ));
    public final BoolSetting threatArrows = addSetting(new BoolSetting(
            "Threat Arrows", "Off-screen directional arrows (amber -> red)", true
    ));
    public final ColorSetting boxColor = addSetting(new ColorSetting(
            "Box Color", "Primary hostile ESP accent color", 0xFFF43F5E
    ));

    private static final long LABEL_REFRESH_MS = 100L;
    private static final long LABEL_PRUNE_INTERVAL_MS = 2_000L;

    private final float[] bounds = new float[4];
    private final double[] interpolatedBounds = new double[6];
    private final ProjectionUtil.ScreenPoint screenPt = new ProjectionUtil.ScreenPoint();
    private final ProjectionUtil.ClippedSegment clip = new ProjectionUtil.ClippedSegment();
    private final Int2ObjectOpenHashMap<LabelCacheEntry> labelCache = new Int2ObjectOpenHashMap<>();
    private final StringBuilder labelBuilder = new StringBuilder(64);
    private final ProjectionUtil.EdgeConsumer boundsConsumer = (x0, y0, x1, y1) -> {
        bounds[0] = Math.min(bounds[0], Math.min(x0, x1));
        bounds[1] = Math.min(bounds[1], Math.min(y0, y1));
        bounds[2] = Math.max(bounds[2], Math.max(x0, x1));
        bounds[3] = Math.max(bounds[3], Math.max(y0, y1));
    };
    private long lastLabelPruneMs;
    private int peakLabelCacheSize;

    private static final class LabelCacheEntry {
        private int lastHpInt;
        private int lastDistInt;
        private long lastUpdateMs;
        private long lastSeenMs;
        private String label;
    }

    public HostileESP() {
        super("HostileESP", "2-tier LOD ESP with threat arrows and tracers for all hostiles", Category.RENDER);
    }

    @Override
    public String getHudSuffix() {
        return maxDistance.getInt() + "m";
    }

    @Override
    protected void onDisable() {
        clearLabelCache();
    }

    @Override
    public void onLevelReset() {
        clearLabelCache();
    }

    private void clearLabelCache() {
        labelCache.clear();
        labelBuilder.setLength(0);
        lastLabelPruneMs = 0L;
        peakLabelCacheSize = 0;
    }

    private void pruneLabelCache(long now) {
        if (now - lastLabelPruneMs < LABEL_PRUNE_INTERVAL_MS) {
            return;
        }
        lastLabelPruneMs = now;
        Iterator<Int2ObjectMap.Entry<LabelCacheEntry>> iterator = labelCache.int2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().getValue().lastSeenMs > LABEL_PRUNE_INTERVAL_MS) {
                iterator.remove();
            }
        }
        if (labelCache.size() * 4 < peakLabelCacheSize) {
            labelCache.trim();
            peakLabelCacheSize = labelCache.size();
        }
    }

    private boolean projectEntityBounds(int screenW, int screenH) {
        bounds[0] = Float.POSITIVE_INFINITY;
        bounds[1] = Float.POSITIVE_INFINITY;
        bounds[2] = Float.NEGATIVE_INFINITY;
        bounds[3] = Float.NEGATIVE_INFINITY;
        ProjectionUtil.forEachBoxEdge(
                interpolatedBounds[0], interpolatedBounds[1], interpolatedBounds[2],
                interpolatedBounds[3], interpolatedBounds[4], interpolatedBounds[5],
                screenW, screenH, boundsConsumer
        );
        return bounds[0] != Float.POSITIVE_INFINITY
                && bounds[2] >= 0.0f && bounds[0] <= screenW
                && bounds[3] >= 0.0f && bounds[1] <= screenH;
    }

    private String getCachedLabel(LivingEntity living, int distance) {
        int entityId = living.getId();
        LabelCacheEntry entry = labelCache.get(entityId);
        if (entry == null) {
            entry = new LabelCacheEntry();
            labelCache.put(entityId, entry);
            peakLabelCacheSize = Math.max(peakLabelCacheSize, labelCache.size());
        }

        long now = System.currentTimeMillis();
        entry.lastSeenMs = now;
        int hp = Math.round(living.getHealth());
        if (entry.label == null || hp != entry.lastHpInt || distance != entry.lastDistInt
                || now - entry.lastUpdateMs >= LABEL_REFRESH_MS) {
            labelBuilder.setLength(0);
            labelBuilder.append(living.getName().getString())
                    .append(" [")
                    .append(distance)
                    .append("m]");
            entry.label = labelBuilder.toString();
            entry.lastHpInt = hp;
            entry.lastDistInt = distance;
            entry.lastUpdateMs = now;
        }
        return entry.label;
    }

    @Override
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenW, int screenH) {
        if (!inGame() || !ProjectionUtil.isValid()) {
            return;
        }
        pruneLabelCache(System.currentTimeMillis());
        EntityClassifier classifier = EntityClassifier.getInstance();
        double maxDist = maxDistance.get();
        double detailDist = detailDistance.get();
        float thickness = RenderBatch2D.logicalThickness(lineWidth.getFloat());
        float tracerThickness = RenderBatch2D.logicalThickness(1.1f);
        int baseColor = boxColor.get();
        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f;
        float arrowRadius = Math.min(screenW, screenH) * 0.34f;

        double camX = ProjectionUtil.getCamX();
        double camY = ProjectionUtil.getCamY();
        double camZ = ProjectionUtil.getCamZ();

        for (Entity entity : MC.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == MC.player) {
                continue;
            }
            if (!classifier.isHostile(living)) {
                continue;
            }
            ProjectionUtil.fillInterpolatedBounds(living, partialTick, interpolatedBounds);
            double minX = interpolatedBounds[0];
            double minY = interpolatedBounds[1];
            double minZ = interpolatedBounds[2];
            double maxX = interpolatedBounds[3];
            double maxY = interpolatedBounds[4];
            double maxZ = interpolatedBounds[5];
            double ex = (minX + maxX) * 0.5;
            double ey = (minY + maxY) * 0.5;
            double ez = (minZ + maxZ) * 0.5;
            double dist = Math.sqrt((ex - camX) * (ex - camX) + (ey - camY) * (ey - camY) + (ez - camZ) * (ez - camZ));
            if (dist > maxDist) {
                continue;
            }

            boolean projected = ProjectionUtil.projectPoint(ex, ey, ez, screenW, screenH, screenPt);
            boolean drawnBox = false;

            if (projected && projectEntityBounds(screenW, screenH)) {
                drawnBox = true;
                float x0 = bounds[0];
                float y0 = bounds[1];
                float x1 = bounds[2];
                float y1 = bounds[3];

                if (dist <= detailDist) {
                    batch.cornerBox(x0, y0, x1, y1, thickness, 0.25f, baseColor);
                    if (showHealthBar.get()) {
                        float hpRatio = living.getMaxHealth() > 0.0f ? living.getHealth() / living.getMaxHealth() : 0.0f;
                        int hpColor = RenderBatch2D.healthColor(hpRatio);
                        float barW = Math.max(2.0f, thickness * 1.4f);
                        batch.healthBarVertical(x0 - barW - 3.0f, y0, y1, barW, hpRatio, hpColor);
                    }
                } else {
                    // Far LOD compact dot/mini-box
                    float mx = (x0 + x1) * 0.5f;
                    float my = (y0 + y1) * 0.5f;
                    float half = Math.max(2.0f, Math.min(5.0f, (x1 - x0) * 0.35f));
                    int farColor = (0xBB << 24) | (baseColor & 0xFFFFFF);
                    batch.rectOutline(mx - half, my - half, half * 2.0f, half * 2.0f, Math.max(1.0f, thickness * 0.8f), farColor);
                }

                if (showTracers.get() && dist <= detailDist) {
                    float tAlpha = (float) Math.max(0.25, 1.0 - dist / detailDist);
                    int tracerColor = (Math.round(tAlpha * 165.0f) << 24) | (baseColor & 0xFFFFFF);
                    if (ProjectionUtil.clipLine2D(cx, screenH * 0.92f, (x0 + x1) * 0.5f, y1, 0, 0, screenW, screenH, clip)) {
                        batch.line(clip.x0, clip.y0, clip.x1, clip.y1, tracerThickness, tracerColor);
                    }
                }
            }

            // Off-screen Threat Arrows (numerically stable even directly above/below)
            if (threatArrows.get() && !drawnBox && dist <= 48.0) {
                float danger = (float) Math.max(0.0, Math.min(1.0, 1.0 - dist / 48.0));
                int arrowColor = RenderBatch2D.lerpColor(0xDDF59E0B, 0xFFEF4444, danger);
                float ax = cx + screenPt.dirX * arrowRadius;
                float ay = cy + screenPt.dirY * arrowRadius;
                float size = 5.5f + danger * 2.5f;
                batch.arrow(ax, ay, screenPt.arrowAngleRad, size, arrowColor);
            }
        }
    }

    @Override
    public void onRenderESPLabels(GuiGraphics g, float partialTick, int screenW, int screenH) {
        if (!inGame() || !showLabels.get() || !ProjectionUtil.isValid()) {
            return;
        }
        Font font = MC.font;
        EntityClassifier classifier = EntityClassifier.getInstance();
        double detailDist = detailDistance.get();
        double camX = ProjectionUtil.getCamX();
        double camY = ProjectionUtil.getCamY();
        double camZ = ProjectionUtil.getCamZ();

        for (Entity entity : MC.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == MC.player) {
                continue;
            }
            if (!classifier.isHostile(living)) {
                continue;
            }
            ProjectionUtil.fillInterpolatedBounds(living, partialTick, interpolatedBounds);
            double minX = interpolatedBounds[0];
            double minY = interpolatedBounds[1];
            double minZ = interpolatedBounds[2];
            double maxX = interpolatedBounds[3];
            double maxY = interpolatedBounds[4];
            double maxZ = interpolatedBounds[5];
            double ex = (minX + maxX) * 0.5;
            double ey = (minY + maxY) * 0.5;
            double ez = (minZ + maxZ) * 0.5;
            double dist = Math.sqrt((ex - camX) * (ex - camX) + (ey - camY) * (ey - camY) + (ez - camZ) * (ez - camZ));
            if (dist > detailDist) {
                continue;
            }
            if (!projectEntityBounds(screenW, screenH)) {
                continue;
            }

            float centerX = (bounds[0] + bounds[2]) * 0.5f;
            float topY = bounds[1] - 9.0f;
            String ns = classifier.getEntityNamespace(living);
            String label = getCachedLabel(living, Math.round((float) dist));
            float scale = 0.72f;
            float lw = font.width(label) * scale;
            HudRenderer.drawScaledOutlinedText(g, font, label, centerX - lw * 0.5f, topY, scale, HudRenderer.TEXT_PRIMARY);
            if (!ns.equals("minecraft")) {
                float nw = font.width(ns) * 0.6f;
                HudRenderer.drawScaledOutlinedText(g, font, ns, centerX - nw * 0.5f, topY - 6.5f, 0.6f, 0xFF38BDF8);
            }
        }
    }
}
