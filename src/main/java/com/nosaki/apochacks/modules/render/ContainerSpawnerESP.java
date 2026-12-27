package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Highlights chests, barrels, shulkers, ender chests, furnaces, and mob spawners
 * using batched 2D projection.
 */
public class ContainerSpawnerESP extends Module {
    public final NumberSetting maxDistance = addSetting(new NumberSetting(
            "Max Distance", "Maximum container/spawner render range", 64.0, 16.0, 128.0, 4.0, "m"
    ));
    public final BoolSetting chests = addSetting(new BoolSetting("Chests", "Chests, barrels & trapped chests", true));
    public final BoolSetting shulkers = addSetting(new BoolSetting("Shulkers", "Shulker boxes & ender chests", true));
    public final BoolSetting spawners = addSetting(new BoolSetting("Spawners", "Mob spawners", true));
    public final BoolSetting furnaces = addSetting(new BoolSetting("Furnaces", "Furnaces & blast furnaces", false));
    public final NumberSetting maxBoxes = addSetting(new NumberSetting(
            "Max Boxes", "Maximum cached containers/spawners rendered per frame", 500.0, 50.0, 2000.0, 50.0
    ));

    private final ProjectionUtil.ClippedSegment clip = new ProjectionUtil.ClippedSegment();
    private final float[] bounds = new float[4];
    private final LongArrayList cachedPositions = new LongArrayList();
    private final IntArrayList cachedColors = new IntArrayList();
    private RenderBatch2D renderBatch;
    private float lineThickness;
    private int lineColor;
    private int screenWidth;
    private int screenHeight;
    private boolean drawWireframe;
    private int ticksSinceRefresh;
    private int lastChunkX = Integer.MIN_VALUE;
    private int lastChunkZ = Integer.MIN_VALUE;
    private int lastMaxDistance = Integer.MIN_VALUE;
    private int lastMaxBoxes = Integer.MIN_VALUE;
    private boolean lastChests;
    private boolean lastShulkers;
    private boolean lastSpawners;
    private boolean lastFurnaces;
    private boolean scanSettingsInitialized;
    private final ProjectionUtil.EdgeConsumer edgeConsumer = (x0, y0, x1, y1) -> {
        bounds[0] = Math.min(bounds[0], Math.min(x0, x1));
        bounds[1] = Math.min(bounds[1], Math.min(y0, y1));
        bounds[2] = Math.max(bounds[2], Math.max(x0, x1));
        bounds[3] = Math.max(bounds[3], Math.max(y0, y1));
        if (drawWireframe && ProjectionUtil.clipLine2D(x0, y0, x1, y1, 0, 0, screenWidth, screenHeight, clip)) {
            renderBatch.line(clip.x0, clip.y0, clip.x1, clip.y1, lineThickness, lineColor);
        }
    };

    public ContainerSpawnerESP() {
        super("ContainerSpawnerESP", "Highlights loot chests, shulkers, furnaces, and spawners", Category.RENDER);
    }

    @Override
    public String getHudSuffix() {
        return maxDistance.getInt() + "m";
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
        cachedPositions.clear();
        cachedColors.clear();
        ticksSinceRefresh = 0;
        lastChunkX = Integer.MIN_VALUE;
        lastChunkZ = Integer.MIN_VALUE;
        scanSettingsInitialized = false;
    }

    @Override
    public void onClientTick() {
        if (!inGame()) {
            return;
        }
        ChunkPos center = MC.player.chunkPosition();
        boolean enteredNewChunk = center.x != lastChunkX || center.z != lastChunkZ;
        if (!enteredNewChunk && ++ticksSinceRefresh < 10 && !scanSettingsChanged()) {
            return;
        }

        lastChunkX = center.x;
        lastChunkZ = center.z;
        ticksSinceRefresh = 0;
        refreshCache(center);
    }

    private boolean scanSettingsChanged() {
        return !scanSettingsInitialized
                || lastMaxDistance != maxDistance.getInt()
                || lastMaxBoxes != maxBoxes.getInt()
                || lastChests != chests.get()
                || lastShulkers != shulkers.get()
                || lastSpawners != spawners.get()
                || lastFurnaces != furnaces.get();
    }

    private void refreshCache(ChunkPos center) {
        cachedPositions.clear();
        cachedColors.clear();

        double maxDist = maxDistance.get();
        int chunkRadius = Math.min(8, (int) Math.ceil(maxDist / 16.0));

        for (int r = 0; r <= chunkRadius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int chunkX = center.x + dx;
                    int chunkZ = center.z + dz;
                    if (!MC.level.getChunkSource().hasChunk(chunkX, chunkZ)) {
                        continue;
                    }
                    LevelChunk chunk = MC.level.getChunk(chunkX, chunkZ);
                    for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                        int color = classify(blockEntity);
                        if (color == 0) {
                            continue;
                        }
                        BlockPos pos = blockEntity.getBlockPos();
                        cachedPositions.add(BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ()));
                        cachedColors.add(color);
                    }
                }
            }
        }

        lastMaxDistance = maxDistance.getInt();
        lastMaxBoxes = maxBoxes.getInt();
        lastChests = chests.get();
        lastShulkers = shulkers.get();
        lastSpawners = spawners.get();
        lastFurnaces = furnaces.get();
        scanSettingsInitialized = true;
    }

    @Override
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenW, int screenH) {
        if (!inGame() || !ProjectionUtil.isValid()) {
            return;
        }
        double camX = ProjectionUtil.getCamX();
        double camY = ProjectionUtil.getCamY();
        double camZ = ProjectionUtil.getCamZ();
        double maxDist = maxDistance.get();
        double maxDistSq = maxDist * maxDist;
        float thickness = RenderBatch2D.logicalThickness(1.6f);
        renderBatch = batch;
        lineThickness = thickness;
        screenWidth = screenW;
        screenHeight = screenH;
        try {
            int rendered = 0;
            int maxRendered = maxBoxes.getInt();

            for (int i = 0; i < cachedPositions.size() && rendered < maxRendered; i++) {
                long packedPos = cachedPositions.getLong(i);
                int x = BlockPos.getX(packedPos);
                int y = BlockPos.getY(packedPos);
                int z = BlockPos.getZ(packedPos);
                double dx = x + 0.5 - camX;
                double dy = y + 0.5 - camY;
                double dz = z + 0.5 - camZ;
                if (dx * dx + dy * dy + dz * dz > maxDistSq) {
                    continue;
                }

                lineColor = cachedColors.getInt(i);
                drawWireframe = dx * dx + dy * dy + dz * dz <= 24.0 * 24.0;
                bounds[0] = Float.POSITIVE_INFINITY;
                bounds[1] = Float.POSITIVE_INFINITY;
                bounds[2] = Float.NEGATIVE_INFINITY;
                bounds[3] = Float.NEGATIVE_INFINITY;
                ProjectionUtil.forEachBoxEdge(
                        x, y, z, x + 1.0, y + 1.0, z + 1.0,
                        screenW, screenH, edgeConsumer
                );
                if (bounds[0] == Float.POSITIVE_INFINITY || bounds[2] < 0.0f || bounds[0] > screenW
                        || bounds[3] < 0.0f || bounds[1] > screenH) {
                    continue;
                }
                if (!drawWireframe) {
                    batch.rectOutline(bounds[0], bounds[1], bounds[2] - bounds[0], bounds[3] - bounds[1], thickness, lineColor);
                }
                rendered++;
            }
        } finally {
            renderBatch = null;
        }
    }

    private int classify(BlockEntity be) {
        if (spawners.get() && be instanceof SpawnerBlockEntity) {
            return 0xFFE879F9; // Vivid magenta
        }
        if (shulkers.get() && (be instanceof ShulkerBoxBlockEntity || be instanceof EnderChestBlockEntity)) {
            return 0xFFC084FC; // Purple
        }
        if (chests.get()) {
            if (be instanceof TrappedChestBlockEntity) return 0xFFEF4444;
            if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity) return 0xFFFBBF24; // Amber gold
        }
        if (furnaces.get() && be instanceof AbstractFurnaceBlockEntity) {
            return 0xFF94A3B8; // Slate
        }
        return 0;
    }
}
