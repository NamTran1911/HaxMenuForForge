package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.render.HudRenderer;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

import java.util.Iterator;

public class ItemESP extends Module {
    private static final long LABEL_REFRESH_MS = 150L;
    private static final long CACHE_PRUNE_MS = 2_000L;
    private static final int MAX_BUFFER_SIZE = 120;

    public final NumberSetting maxDistance = addSetting(new NumberSetting(
            "Max Distance", "Maximum dropped-item ESP range", 48.0, 8.0, 96.0, 1.0, "m"
    ));
    public final NumberSetting maxBoxes = addSetting(new NumberSetting(
            "Max Boxes", "Maximum number of closest item boxes", 48.0, 10.0, 120.0, 1.0, ""
    ));
    public final BoolSetting showLabels = addSetting(new BoolSetting(
            "Show Labels", "Draw dropped-item names and distances", true
    ));
    public final BoolSetting showCount = addSetting(new BoolSetting(
            "Show Count", "Include stack counts in labels", true
    ));
    public final ModeSetting filter = addSetting(new ModeSetting(
            "Filter", "Show all items or only valuable loot and food",
            "All", "All", "ValuableAndFood"
    ));

    private final ItemEntity[] closestItems = new ItemEntity[MAX_BUFFER_SIZE];
    private final double[] closestDistanceSq = new double[MAX_BUFFER_SIZE];
    private final int[] closestColors = new int[MAX_BUFFER_SIZE];
    private final double[] interpolatedBounds = new double[6];
    private final float[] screenBounds = new float[4];
    private final Int2ObjectOpenHashMap<LabelEntry> labelCache = new Int2ObjectOpenHashMap<>();
    private final StringBuilder labelBuilder = new StringBuilder(64);
    private final ProjectionUtil.EdgeConsumer boundsConsumer = (x0, y0, x1, y1) -> {
        screenBounds[0] = Math.min(screenBounds[0], Math.min(x0, x1));
        screenBounds[1] = Math.min(screenBounds[1], Math.min(y0, y1));
        screenBounds[2] = Math.max(screenBounds[2], Math.max(x0, x1));
        screenBounds[3] = Math.max(screenBounds[3], Math.max(y0, y1));
    };
    private int closestCount;
    private long lastPruneMs;

    private static final class LabelEntry {
        private int lastCount;
        private int lastDistance;
        private long lastUpdateMs;
        private long lastSeenMs;
        private boolean lastShowCount;
        private String label;
    }

    public ItemESP() {
        super("ItemESP", "Draws clipped boxes and labels around dropped items", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        clearCache();
    }

    @Override
    public void onLevelReset() {
        clearCache();
    }

    private void clearCache() {
        labelCache.clear();
        labelBuilder.setLength(0);
        clearClosestItems();
        lastPruneMs = 0L;
    }

    @Override
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenW, int screenH) {
        clearClosestItems();
        if (!inGame() || !ProjectionUtil.isValid()) {
            return;
        }

        long now = System.currentTimeMillis();
        pruneLabelCache(now);
        int limit = Math.min(maxBoxes.getInt(), MAX_BUFFER_SIZE);
        double range = maxDistance.get();
        double maxDistanceSq = range * range;
        double camX = ProjectionUtil.getCamX();
        double camY = ProjectionUtil.getCamY();
        double camZ = ProjectionUtil.getCamZ();
        boolean valuableOnly = filter.is("ValuableAndFood");

        for (Entity entity : MC.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity itemEntity)) {
                continue;
            }
            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            int color = getItemColor(stack, valuableOnly);
            if (color == 0) {
                continue;
            }
            double distanceSq = itemEntity.distanceToSqr(camX, camY, camZ);
            if (distanceSq > maxDistanceSq) {
                continue;
            }
            insertClosest(itemEntity, distanceSq, color, limit);
        }

        float thickness = RenderBatch2D.logicalThickness(1.4f);
        for (int i = 0; i < closestCount; i++) {
            ItemEntity itemEntity = closestItems[i];
            ProjectionUtil.fillInterpolatedBounds(itemEntity, partialTick, interpolatedBounds);
            if (!projectBounds(screenW, screenH)) {
                continue;
            }

            float x0 = Math.max(0.0f, screenBounds[0]);
            float y0 = Math.max(0.0f, screenBounds[1]);
            float x1 = Math.min(screenW, screenBounds[2]);
            float y1 = Math.min(screenH, screenBounds[3]);
            if (x1 - x0 > 1.0f && y1 - y0 > 1.0f) {
                batch.cornerBox(x0, y0, x1, y1, thickness, 0.28f, closestColors[i]);
            }
        }
    }

    @Override
    public void onRenderESPLabels(GuiGraphics graphics, float partialTick, int screenW, int screenH) {
        if (!inGame() || !showLabels.get() || !ProjectionUtil.isValid()) {
            return;
        }

        Font font = MC.font;
        double camX = ProjectionUtil.getCamX();
        double camY = ProjectionUtil.getCamY();
        double camZ = ProjectionUtil.getCamZ();
        boolean includeCount = showCount.get();
        long now = System.currentTimeMillis();
        for (int i = 0; i < closestCount; i++) {
            ItemEntity itemEntity = closestItems[i];
            ItemStack stack = itemEntity.getItem();
            ProjectionUtil.fillInterpolatedBounds(itemEntity, partialTick, interpolatedBounds);
            if (!projectBounds(screenW, screenH)) {
                continue;
            }

            double centerX = (interpolatedBounds[0] + interpolatedBounds[3]) * 0.5;
            double centerY = (interpolatedBounds[1] + interpolatedBounds[4]) * 0.5;
            double centerZ = (interpolatedBounds[2] + interpolatedBounds[5]) * 0.5;
            double dx = centerX - camX;
            double dy = centerY - camY;
            double dz = centerZ - camZ;
            int distance = Math.round((float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            String label = getCachedLabel(itemEntity, stack, distance, includeCount, now);
            float x = (screenBounds[0] + screenBounds[2]) * 0.5f;
            float y = Math.max(0.0f, screenBounds[1] - 8.0f);
            HudRenderer.drawScaledOutlinedText(
                    graphics, font, label, x - font.width(label) * 0.36f, y,
                    0.72f, closestColors[i]
            );
        }
    }

    private void clearClosestItems() {
        for (int i = 0; i < closestCount; i++) {
            closestItems[i] = null;
        }
        closestCount = 0;
    }

    public void clearRenderReferences() {
        clearClosestItems();
    }

    private void insertClosest(ItemEntity entity, double distanceSq, int color, int limit) {
        int index = 0;
        while (index < closestCount && closestDistanceSq[index] <= distanceSq) {
            index++;
        }
        if (index >= limit) {
            return;
        }

        int newCount = Math.min(closestCount + 1, limit);
        for (int i = newCount - 1; i > index; i--) {
            closestItems[i] = closestItems[i - 1];
            closestDistanceSq[i] = closestDistanceSq[i - 1];
            closestColors[i] = closestColors[i - 1];
        }
        closestItems[index] = entity;
        closestDistanceSq[index] = distanceSq;
        closestColors[index] = color;
        closestCount = newCount;
    }

    private boolean projectBounds(int screenW, int screenH) {
        screenBounds[0] = Float.POSITIVE_INFINITY;
        screenBounds[1] = Float.POSITIVE_INFINITY;
        screenBounds[2] = Float.NEGATIVE_INFINITY;
        screenBounds[3] = Float.NEGATIVE_INFINITY;
        ProjectionUtil.forEachBoxEdge(
                interpolatedBounds[0], interpolatedBounds[1], interpolatedBounds[2],
                interpolatedBounds[3], interpolatedBounds[4], interpolatedBounds[5],
                screenW, screenH, boundsConsumer
        );
        return screenBounds[0] != Float.POSITIVE_INFINITY
                && screenBounds[2] >= 0.0f && screenBounds[0] <= screenW
                && screenBounds[3] >= 0.0f && screenBounds[1] <= screenH;
    }

    private String getCachedLabel(ItemEntity entity, ItemStack stack, int distance,
                                  boolean includeCount, long now) {
        int id = entity.getId();
        int count = stack.getCount();
        LabelEntry entry = labelCache.get(id);
        if (entry == null) {
            entry = new LabelEntry();
            labelCache.put(id, entry);
        }
        entry.lastSeenMs = now;

        if (entry.label == null || entry.lastCount != count || entry.lastDistance != distance
                || entry.lastShowCount != includeCount || now - entry.lastUpdateMs >= LABEL_REFRESH_MS) {
            labelBuilder.setLength(0);
            labelBuilder.append(stack.getHoverName().getString());
            if (includeCount && count > 1) {
                labelBuilder.append(" x").append(count);
            }
            labelBuilder.append(" [").append(distance).append("m]");
            entry.label = labelBuilder.toString();
            entry.lastCount = count;
            entry.lastDistance = distance;
            entry.lastShowCount = includeCount;
            entry.lastUpdateMs = now;
        }
        return entry.label;
    }

    private void pruneLabelCache(long now) {
        if (now - lastPruneMs < CACHE_PRUNE_MS) {
            return;
        }
        lastPruneMs = now;
        Iterator<Int2ObjectMap.Entry<LabelEntry>> iterator = labelCache.int2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().getValue().lastSeenMs > CACHE_PRUNE_MS) {
                iterator.remove();
            }
        }
    }

    private static int getItemColor(ItemStack stack, boolean valuableOnly) {
        Item item = stack.getItem();
        int color = 0xFFFAFAFA;
        boolean food = item.isEdible();
        if (food || item instanceof PotionItem) {
            color = 0xFFE87A35;
        } else if (item == Items.TOTEM_OF_UNDYING
                || item == Items.DIAMOND || item == Items.EMERALD
                || item == Items.NETHERITE_INGOT || item == Items.ANCIENT_DEBRIS) {
            color = 0xFF00FF6A;
        } else if (item == Items.IRON_INGOT || item == Items.GOLD_INGOT || item == Items.COPPER_INGOT
                || item == Items.RAW_IRON || item == Items.RAW_GOLD || item == Items.RAW_COPPER
                || item == Items.LAPIS_LAZULI || item == Items.AMETHYST_SHARD || item == Items.QUARTZ
                || item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE
                || isOreBlock(item)
                || item instanceof ArmorItem || item instanceof SwordItem || item instanceof AxeItem
                || item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem
                || item instanceof EnchantedBookItem || item instanceof ArrowItem) {
            color = 0xFFFFD700;
        }
        return valuableOnly && color == 0xFFFAFAFA ? 0 : color;
    }

    private static boolean isOreBlock(Item item) {
        if (!(item instanceof BlockItem blockItem)) {
            return false;
        }
        var state = blockItem.getBlock().defaultBlockState();
        return state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.COPPER_ORES) || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.REDSTONE_ORES) || state.is(BlockTags.LAPIS_ORES)
                || state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES);
    }
}
