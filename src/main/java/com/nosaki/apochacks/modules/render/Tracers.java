package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class Tracers extends Module {
    public final NumberSetting maxDistance = addSetting(new NumberSetting(
            "Max Distance", "Maximum tracer range", 64.0, 16.0, 128.0, 1.0, "m"
    ));
    public final NumberSetting maxLines = addSetting(new NumberSetting(
            "Max Lines", "Maximum number of closest hostile tracers", 24.0, 5.0, 60.0, 1.0, ""
    ));
    public final ModeSetting origin = addSetting(new ModeSetting(
            "Origin", "Screen position where tracer lines begin", "Bottom", "Center", "Bottom"
    ));
    public final NumberSetting thickness = addSetting(new NumberSetting(
            "Thickness", "Tracer line thickness", 1.5, 1.0, 3.0, 0.1, "px"
    ));
    public final BoolSetting distanceColor = addSetting(new BoolSetting(
            "Distance Color", "Color closer hostiles red and distant hostiles gray", true
    ));

    private final double[] closestDistanceSq = new double[60];
    private final double[] targetX = new double[60];
    private final double[] targetY = new double[60];
    private final double[] targetZ = new double[60];
    private final ProjectionUtil.ScreenPoint screenPoint = new ProjectionUtil.ScreenPoint();
    private final ProjectionUtil.ClippedSegment clippedLine = new ProjectionUtil.ClippedSegment();
    private int closestCount;

    public Tracers() {
        super("Tracers", "Draws clipped tracer lines to nearby hostiles", Category.RENDER);
    }

    @Override
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenW, int screenH) {
        closestCount = 0;
        if (!inGame() || !ProjectionUtil.isValid()) {
            return;
        }

        int limit = Math.min(maxLines.getInt(), closestDistanceSq.length);
        double range = maxDistance.get();
        double maxDistanceSq = range * range;
        double camX = ProjectionUtil.getCamX();
        double camY = ProjectionUtil.getCamY();
        double camZ = ProjectionUtil.getCamZ();
        EntityClassifier classifier = EntityClassifier.getInstance();

        for (Entity entity : MC.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == MC.player
                    || !classifier.isHostile(living)) {
                continue;
            }

            double x = (living.xo + (living.getX() - living.xo) * partialTick);
            double y = (living.yo + (living.getY() - living.yo) * partialTick) + living.getBbHeight() * 0.5;
            double z = (living.zo + (living.getZ() - living.zo) * partialTick);
            double dx = x - camX;
            double dy = y - camY;
            double dz = z - camZ;
            double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq > maxDistanceSq) {
                continue;
            }

            insertClosest(distanceSq, x, y, z, limit);
        }

        float startX = screenW * 0.5f;
        float startY = origin.is("Center") ? screenH * 0.5f : screenH - 4.0f;
        float lineThickness = RenderBatch2D.logicalThickness(thickness.getFloat());
        for (int i = 0; i < closestCount; i++) {
            if (!ProjectionUtil.projectPoint(targetX[i], targetY[i], targetZ[i],
                    screenW, screenH, screenPoint)) {
                continue;
            }
            if (ProjectionUtil.clipLine2D(startX, startY, screenPoint.x, screenPoint.y,
                    0.0f, 0.0f, screenW, screenH, clippedLine)) {
                int color = distanceColor.get()
                        ? getDistanceColor((float) Math.sqrt(closestDistanceSq[i]), (float) range)
                        : 0xFFFAFAFA;
                batch.line(clippedLine.x0, clippedLine.y0, clippedLine.x1, clippedLine.y1,
                        lineThickness, color);
            }
        }
    }

    private void insertClosest(double distanceSq, double x, double y, double z, int limit) {
        int index = 0;
        while (index < closestCount && closestDistanceSq[index] <= distanceSq) {
            index++;
        }
        if (index >= limit) {
            return;
        }

        int newCount = Math.min(closestCount + 1, limit);
        for (int i = newCount - 1; i > index; i--) {
            closestDistanceSq[i] = closestDistanceSq[i - 1];
            targetX[i] = targetX[i - 1];
            targetY[i] = targetY[i - 1];
            targetZ[i] = targetZ[i - 1];
        }
        closestDistanceSq[index] = distanceSq;
        targetX[index] = x;
        targetY[index] = y;
        targetZ[index] = z;
        closestCount = newCount;
    }

    private static int getDistanceColor(float distance, float maxDistance) {
        float ratio = Math.max(0.0f, Math.min(1.0f, distance / maxDistance));
        return ratio < 0.5f
                ? RenderBatch2D.lerpColor(0xFFEF4444, 0xFFF59E0B, ratio * 2.0f)
                : RenderBatch2D.lerpColor(0xFFF59E0B, 0xFFA1A1AA, (ratio - 0.5f) * 2.0f);
    }
}
