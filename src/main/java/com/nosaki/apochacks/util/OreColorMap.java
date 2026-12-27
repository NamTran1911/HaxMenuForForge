package com.nosaki.apochacks.util;

import com.nosaki.apochacks.core.ConfigManager;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.Tags;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Precomputed Block -> RGB map for fast zero-allocation OreScanner lookups.
 * Rebuilt whenever TagsUpdatedEvent fires so modded ores tagged under forge:ores are picked up automatically.
 */
public final class OreColorMap {
    private static final OreColorMap INSTANCE = new OreColorMap();

    public static final int COLOR_DIAMOND = 0x00F2FF;
    public static final int COLOR_EMERALD = 0x00FF6A;
    public static final int COLOR_GOLD = 0xFFD700;
    public static final int COLOR_IRON = 0xE0B089;
    public static final int COLOR_COPPER = 0xE87A35;
    public static final int COLOR_REDSTONE = 0xFF2A2A;
    public static final int COLOR_LAPIS = 0x2E6BFF;
    public static final int COLOR_COAL = 0x94A3B8;
    public static final int COLOR_ANCIENT_DEBRIS = 0xFF4FB6;
    public static final int COLOR_QUARTZ = 0xF1F5F9;
    public static final int COLOR_MODDED_DEFAULT = 0xC084FC;

    private final Reference2IntOpenHashMap<Block> blockColors = new Reference2IntOpenHashMap<>();
    private final Map<String, Integer> colorOverrides = new LinkedHashMap<>();
    private boolean batchRebuild;
    private boolean rebuildPending;

    // Fast category masks updated from OreESP settings
    private boolean showDiamond = true;
    private boolean showEmerald = true;
    private boolean showGold = true;
    private boolean showIron = true;
    private boolean showCopper = false;
    private boolean showRedstone = true;
    private boolean showLapis = true;
    private boolean showCoal = false;
    private boolean showAncientDebris = true;
    private boolean showQuartz = true;
    private boolean showModded = true;

    private OreColorMap() {
        blockColors.defaultReturnValue(-1);
    }

    public static OreColorMap getInstance() {
        return INSTANCE;
    }

    public void setCategoryFilters(boolean diamond, boolean emerald, boolean gold, boolean iron,
                                   boolean copper, boolean redstone, boolean lapis, boolean coal,
                                   boolean ancientDebris, boolean quartz, boolean modded) {
        this.showDiamond = diamond;
        this.showEmerald = emerald;
        this.showGold = gold;
        this.showIron = iron;
        this.showCopper = copper;
        this.showRedstone = redstone;
        this.showLapis = lapis;
        this.showCoal = coal;
        this.showAncientDebris = ancientDebris;
        this.showQuartz = quartz;
        this.showModded = modded;
        rebuild();
    }

    public void loadOverrides(Map<String, Integer> overrides) {
        colorOverrides.clear();
        if (overrides != null) {
            for (Map.Entry<String, Integer> entry : overrides.entrySet()) {
                colorOverrides.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue() & 0xFFFFFF);
            }
        }
        rebuild();
    }

    public void setOverride(String blockIdOrKey, int rgb) {
        colorOverrides.put(blockIdOrKey.toLowerCase(Locale.ROOT), rgb & 0xFFFFFF);
        rebuild();
        ConfigManager cfg = ConfigManager.getInstance();
        if (cfg != null) {
            cfg.markDirty();
        }
    }

    public Map<String, Integer> getColorOverrides() {
        return Collections.unmodifiableMap(colorOverrides);
    }

    public int getColor(Block block) {
        return blockColors.getInt(block);
    }

    public boolean isTrackedOre(Block block) {
        return blockColors.getInt(block) != -1;
    }

    public synchronized void beginBatch() {
        batchRebuild = true;
    }

    public synchronized void endBatch() {
        batchRebuild = false;
        if (rebuildPending) {
            rebuildPending = false;
            rebuild();
        }
    }

    public synchronized void rebuild() {
        if (batchRebuild) {
            rebuildPending = true;
            return;
        }
        blockColors.clear();
        blockColors.defaultReturnValue(-1);

        // Explicit vanilla ore registrations
        if (showDiamond) {
            put(Blocks.DIAMOND_ORE, "diamond", COLOR_DIAMOND);
            put(Blocks.DEEPSLATE_DIAMOND_ORE, "diamond", COLOR_DIAMOND);
        }
        if (showEmerald) {
            put(Blocks.EMERALD_ORE, "emerald", COLOR_EMERALD);
            put(Blocks.DEEPSLATE_EMERALD_ORE, "emerald", COLOR_EMERALD);
        }
        if (showGold) {
            put(Blocks.GOLD_ORE, "gold", COLOR_GOLD);
            put(Blocks.DEEPSLATE_GOLD_ORE, "gold", COLOR_GOLD);
            put(Blocks.NETHER_GOLD_ORE, "gold", COLOR_GOLD);
        }
        if (showIron) {
            put(Blocks.IRON_ORE, "iron", COLOR_IRON);
            put(Blocks.DEEPSLATE_IRON_ORE, "iron", COLOR_IRON);
        }
        if (showCopper) {
            put(Blocks.COPPER_ORE, "copper", COLOR_COPPER);
            put(Blocks.DEEPSLATE_COPPER_ORE, "copper", COLOR_COPPER);
        }
        if (showRedstone) {
            put(Blocks.REDSTONE_ORE, "redstone", COLOR_REDSTONE);
            put(Blocks.DEEPSLATE_REDSTONE_ORE, "redstone", COLOR_REDSTONE);
        }
        if (showLapis) {
            put(Blocks.LAPIS_ORE, "lapis", COLOR_LAPIS);
            put(Blocks.DEEPSLATE_LAPIS_ORE, "lapis", COLOR_LAPIS);
        }
        if (showCoal) {
            put(Blocks.COAL_ORE, "coal", COLOR_COAL);
            put(Blocks.DEEPSLATE_COAL_ORE, "coal", COLOR_COAL);
        }
        if (showAncientDebris) {
            put(Blocks.ANCIENT_DEBRIS, "ancient_debris", COLOR_ANCIENT_DEBRIS);
        }
        if (showQuartz) {
            put(Blocks.NETHER_QUARTZ_ORE, "quartz", COLOR_QUARTZ);
        }

        // Dynamic Forge tag matching for modded ores (forge:ores)
        for (Block block : BuiltInRegistries.BLOCK) {
            if (blockColors.containsKey(block)) {
                continue;
            }
            if (!block.defaultBlockState().is(Tags.Blocks.ORES)) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            String fullId = id.toString().toLowerCase(Locale.ROOT);
            String path = id.getPath().toLowerCase(Locale.ROOT);

            if (path.contains("diamond")) {
                if (showDiamond) putExact(block, fullId, "diamond", COLOR_DIAMOND);
            } else if (path.contains("emerald")) {
                if (showEmerald) putExact(block, fullId, "emerald", COLOR_EMERALD);
            } else if (path.contains("gold")) {
                if (showGold) putExact(block, fullId, "gold", COLOR_GOLD);
            } else if (path.contains("iron")) {
                if (showIron) putExact(block, fullId, "iron", COLOR_IRON);
            } else if (path.contains("copper")) {
                if (showCopper) putExact(block, fullId, "copper", COLOR_COPPER);
            } else if (path.contains("redstone")) {
                if (showRedstone) putExact(block, fullId, "redstone", COLOR_REDSTONE);
            } else if (path.contains("lapis")) {
                if (showLapis) putExact(block, fullId, "lapis", COLOR_LAPIS);
            } else if (path.contains("coal")) {
                if (showCoal) putExact(block, fullId, "coal", COLOR_COAL);
            } else if (path.contains("debris") || path.contains("netherite")) {
                if (showAncientDebris) putExact(block, fullId, "ancient_debris", COLOR_ANCIENT_DEBRIS);
            } else if (path.contains("quartz")) {
                if (showQuartz) putExact(block, fullId, "quartz", COLOR_QUARTZ);
            } else if (showModded) {
                putExact(block, fullId, "modded", COLOR_MODDED_DEFAULT);
            }
        }
    }

    private void put(Block block, String categoryKey, int defaultRgb) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        putExact(block, id.toString().toLowerCase(Locale.ROOT), categoryKey, defaultRgb);
    }

    private void putExact(Block block, String fullId, String categoryKey, int defaultRgb) {
        Integer override = colorOverrides.get(fullId);
        if (override == null) {
            override = colorOverrides.get(categoryKey);
        }
        int rgb = (override != null ? override : defaultRgb) & 0xFFFFFF;
        blockColors.put(block, rgb);
    }

    public Set<Block> getTrackedBlocksSnapshot() {
        return Set.copyOf(blockColors.keySet());
    }
}
