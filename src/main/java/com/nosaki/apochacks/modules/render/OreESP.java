package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ColorSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import com.nosaki.apochacks.util.OreColorMap;
import com.nosaki.apochacks.util.OreScanner;
import net.minecraft.core.BlockPos;

/**
 * High-performance batched OreESP backed by OreScanner's primitive max-heap.
 * Automatically transitions from 12-edge 3D wireframe to 4-edge 2D bounding rectangle beyond lodDistance.
 */
public class OreESP extends Module {
    public final BoolSetting exposedOnly = addSetting(new BoolSetting(
            "Exposed Only", "Only render ores adjacent to air/non-solid blocks", false
    ));
    public final NumberSetting maxDistance = addSetting(new NumberSetting(
            "Max Distance", "Maximum scan/render radius", 48.0, 12.0, 96.0, 2.0, "m"
    ));
    public final NumberSetting lodDistance = addSetting(new NumberSetting(
            "LOD Distance", "Switch 3D wireframe to 2D rect beyond this distance", 18.0, 6.0, 64.0, 1.0, "m"
    ));
    public final NumberSetting maxBoxes = addSetting(new NumberSetting(
            "Max Boxes", "Top-K nearest ores drawn per frame", 500.0, 50.0, 1000.0, 25.0
    ));
    public final NumberSetting lineWidth = addSetting(new NumberSetting(
            "Line Width", "Physical pixel line thickness for 2K/H.264 crispness", 1.75, 1.0, 4.0, 0.25, "px"
    ));

    // Per-ore toggles
    public final BoolSetting diamond = addSetting(new BoolSetting("Diamond", "Show Diamond ore", true).onChange(v -> syncOres()));
    public final BoolSetting emerald = addSetting(new BoolSetting("Emerald", "Show Emerald ore", true).onChange(v -> syncOres()));
    public final BoolSetting gold = addSetting(new BoolSetting("Gold", "Show Gold ore", true).onChange(v -> syncOres()));
    public final BoolSetting iron = addSetting(new BoolSetting("Iron", "Show Iron ore", true).onChange(v -> syncOres()));
    public final BoolSetting copper = addSetting(new BoolSetting("Copper", "Show Copper ore", false).onChange(v -> syncOres()));
    public final BoolSetting redstone = addSetting(new BoolSetting("Redstone", "Show Redstone ore", true).onChange(v -> syncOres()));
    public final BoolSetting lapis = addSetting(new BoolSetting("Lapis", "Show Lapis ore", true).onChange(v -> syncOres()));
    public final BoolSetting coal = addSetting(new BoolSetting("Coal", "Show Coal ore", false).onChange(v -> syncOres()));
    public final BoolSetting ancientDebris = addSetting(new BoolSetting("Ancient Debris", "Show Ancient Debris", true).onChange(v -> syncOres()));
    public final BoolSetting quartz = addSetting(new BoolSetting("Quartz", "Show Nether Quartz ore", true).onChange(v -> syncOres()));
    public final BoolSetting modded = addSetting(new BoolSetting("Modded Ores", "Show forge:ores modded blocks", true).onChange(v -> syncOres()));

    // Per-ore editable colors
    public final ColorSetting diamondColor = addSetting(new ColorSetting("Diamond Color", "RGB override", 0xFF00F2FF)
            .onChange(c -> OreColorMap.getInstance().setOverride("diamond", c)));
    public final ColorSetting emeraldColor = addSetting(new ColorSetting("Emerald Color", "RGB override", 0xFF00FF6A)
            .onChange(c -> OreColorMap.getInstance().setOverride("emerald", c)));
    public final ColorSetting goldColor = addSetting(new ColorSetting("Gold Color", "RGB override", 0xFFFFD700)
            .onChange(c -> OreColorMap.getInstance().setOverride("gold", c)));
    public final ColorSetting ironColor = addSetting(new ColorSetting("Iron Color", "RGB override", 0xFFE0B089)
            .onChange(c -> OreColorMap.getInstance().setOverride("iron", c)));
    public final ColorSetting debrisColor = addSetting(new ColorSetting("Debris Color", "RGB override", 0xFFFF4FB6)
            .onChange(c -> OreColorMap.getInstance().setOverride("ancient_debris", c)));

    private final ProjectionUtil.ClippedSegment clip = new ProjectionUtil.ClippedSegment();
    private final float[] bounds = new float[4];

    public OreESP() {
        super("OreESP", "Highlights ores with shader-safe 2D batching and LOD culling", Category.RENDER);
    }

    @Override
    public String getHudSuffix() {
        return maxDistance.getInt() + "m";
    }

    @Override
    protected void onEnable() {
        syncOres();
        if (!ConfigManager.getInstance().isLoading()) {
            OreScanner.getInstance().rescanLoadedChunks();
        }
    }

    @Override
    protected void onDisable() {
        OreScanner.getInstance().clearAll();
    }

    @Override
    public void onLevelReset() {
        OreScanner.getInstance().clearAll();
    }

    private void syncOres() {
        OreColorMap.getInstance().setCategoryFilters(
                diamond.get(), emerald.get(), gold.get(), iron.get(),
                copper.get(), redstone.get(), lapis.get(), coal.get(),
                ancientDebris.get(), quartz.get(), modded.get()
        );
        if (!ConfigManager.getInstance().isLoading() && isEnabled() && inGame()) {
            OreScanner.getInstance().rescanLoadedChunks();
        }
    }

    @Override
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenW, int screenH) {
        if (!inGame() || !ProjectionUtil.isValid()) {
            return;
        }
        OreScanner scanner = OreScanner.getInstance();
        int count = scanner.queryNearest(
                ProjectionUtil.getCamX(),
                ProjectionUtil.getCamY(),
                ProjectionUtil.getCamZ(),
                maxDistance.get(),
                exposedOnly.get(),
                maxBoxes.getInt()
        );
        if (count == 0) {
            return;
        }

        double lodDistSq = lodDistance.get() * lodDistance.get();
        double maxDist = maxDistance.get();
        float thickness = RenderBatch2D.logicalThickness(lineWidth.getFloat());

        for (int i = 0; i < count; i++) {
            long packedPos = scanner.getResultPos(i);
            int rgb = scanner.getResultRgb(i);
            double distSq = scanner.getResultDistSq(i);

            double dist = Math.sqrt(distSq);
            float alphaFactor = (float) Math.max(0.32, Math.min(1.0, 1.0 - (dist / maxDist) * 0.55));
            int alpha = Math.round(alphaFactor * 235.0f);
            int argb = (alpha << 24) | (rgb & 0xFFFFFF);

            int bx = BlockPos.getX(packedPos);
            int by = BlockPos.getY(packedPos);
            int bz = BlockPos.getZ(packedPos);

            if (!ProjectionUtil.transformBoxCorners(bx, by, bz, bx + 1.0, by + 1.0, bz + 1.0, screenW, screenH)) {
                continue;
            }

            if (distSq <= lodDistSq) {
                ProjectionUtil.drawTransformedBoxWireframe(batch, screenW, screenH, thickness, argb, clip);
            } else if (ProjectionUtil.getTransformedBoxBounds2D(screenW, screenH, bounds)) {
                float x0 = Math.max(0.0f, bounds[0]);
                float y0 = Math.max(0.0f, bounds[1]);
                float x1 = Math.min(screenW, bounds[2]);
                float y1 = Math.min(screenH, bounds[3]);
                batch.rectOutline(x0, y0, x1 - x0, y1 - y0, thickness, argb);
            }
        }
    }
}
