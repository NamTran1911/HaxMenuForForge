package com.nosaki.apochacks.util;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Time-budgeted chunk ore scanner with bit-packed entries (RGB bits 0..23, exposed bit 24)
 * and a zero-allocation primitive fixed-size max-heap for top-K nearest ore rendering.
 */
public final class OreScanner {
    private static final OreScanner INSTANCE = new OreScanner();
    private static final long TICK_BUDGET_NANOS = 1_000_000L;
    private static final long WARMUP_TICK_BUDGET_NANOS = 500_000L;
    private static final int WORLD_WARMUP_TICKS = 40;
    private static final int REDUCED_BUDGET_TICKS = 60;
    private static final int EXPOSED_BIT = 1 << 24;
    private static final int RGB_MASK = 0x00FFFFFF;

    private final Map<ChunkPos, Long2IntOpenHashMap> cache = new HashMap<>();
    private final Deque<ChunkPos> scanQueue = new ArrayDeque<>();
    private final Set<ChunkPos> queuedSet = new HashSet<>();
    private final BlockPos.MutableBlockPos scratchPos = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();
    private int warmupTicksRemaining;
    private int reducedBudgetTicksRemaining;

    // Primitive fixed-size max-heap arrays (zero boxing per frame)
    private int heapCapacity = 500;
    private long[] heapPos = new long[heapCapacity];
    private int[] heapPacked = new int[heapCapacity];
    private double[] heapDistSq = new double[heapCapacity];
    private int heapSize = 0;

    private OreScanner() {
    }

    public static OreScanner getInstance() {
        return INSTANCE;
    }

    public void enqueueChunk(ChunkPos pos) {
        if (pos == null || queuedSet.contains(pos)) {
            return;
        }
        queuedSet.add(pos);
        scanQueue.addLast(pos);
    }

    public void removeChunk(ChunkPos pos) {
        cache.remove(pos);
        queuedSet.remove(pos);
        Iterator<ChunkPos> iterator = scanQueue.iterator();
        while (iterator.hasNext()) {
            if (pos.equals(iterator.next())) {
                iterator.remove();
            }
        }
    }

    public void clearAll() {
        cache.clear();
        scanQueue.clear();
        queuedSet.clear();
        heapSize = 0;
    }

    public void onWorldEntered() {
        warmupTicksRemaining = WORLD_WARMUP_TICKS;
        reducedBudgetTicksRemaining = 0;
    }

    public void rescanLoadedChunks() {
        clearAll();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        int renderDist = Math.min(8, mc.options.renderDistance().get());
        ChunkPos center = mc.player.chunkPosition();
        for (int r = 0; r <= renderDist; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
                        ChunkPos cp = new ChunkPos(center.x + dx, center.z + dz);
                        if (level.getChunkSource().hasChunk(cp.x, cp.z)) {
                            enqueueChunk(cp);
                        }
                    }
                }
            }
        }
    }

    public void onTick(boolean oreEspActive) {
        if (!oreEspActive) {
            clearAll();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        if (warmupTicksRemaining > 0) {
            warmupTicksRemaining--;
            if (warmupTicksRemaining == 0) {
                reducedBudgetTicksRemaining = REDUCED_BUDGET_TICKS;
            }
            return;
        }

        boolean reducedBudget = reducedBudgetTicksRemaining > 0;
        if (reducedBudget) {
            reducedBudgetTicksRemaining--;
        }
        long budgetNanos = reducedBudget ? WARMUP_TICK_BUDGET_NANOS : TICK_BUDGET_NANOS;
        int maxChunks = reducedBudget ? 2 : Integer.MAX_VALUE;
        long deadline = System.nanoTime() + budgetNanos;
        int chunksThisTick = 0;
        while (!scanQueue.isEmpty() && System.nanoTime() < deadline && chunksThisTick < maxChunks) {
            ChunkPos pos = scanQueue.pollFirst();
            if (pos == null) {
                break;
            }
            chunksThisTick++;
            // Guard against stale entries whose chunk unloaded while waiting in deque
            if (!queuedSet.remove(pos)) {
                continue;
            }
            if (!level.getChunkSource().hasChunk(pos.x, pos.z)) {
                cache.remove(pos);
                continue;
            }
            LevelChunk chunk = level.getChunk(pos.x, pos.z);
            scanChunk(level, chunk);
        }
        compactPendingQueueIfNeeded();
    }

    public void evictOutsideRadius(int centerChunkX, int centerChunkZ, int radiusChunks) {
        int radius = Math.max(2, Math.min(8, radiusChunks));
        boolean removedAny = false;

        Iterator<Map.Entry<ChunkPos, Long2IntOpenHashMap>> cacheIterator = cache.entrySet().iterator();
        while (cacheIterator.hasNext()) {
            ChunkPos pos = cacheIterator.next().getKey();
            if (outsideRadius(pos, centerChunkX, centerChunkZ, radius)) {
                cacheIterator.remove();
                removedAny = true;
            }
        }

        Iterator<ChunkPos> pendingIterator = queuedSet.iterator();
        while (pendingIterator.hasNext()) {
            if (outsideRadius(pendingIterator.next(), centerChunkX, centerChunkZ, radius)) {
                pendingIterator.remove();
                removedAny = true;
            }
        }

        if (removedAny) {
            heapSize = 0;
            compactPendingQueueIfNeeded();
        }
    }

    private static boolean outsideRadius(ChunkPos pos, int centerChunkX, int centerChunkZ, int radius) {
        long dx = Math.abs((long) pos.x - centerChunkX);
        long dz = Math.abs((long) pos.z - centerChunkZ);
        return Math.max(dx, dz) > radius;
    }

    private void compactPendingQueueIfNeeded() {
        if (scanQueue.size() <= queuedSet.size() + 64) {
            return;
        }
        Set<ChunkPos> pending = new HashSet<>(queuedSet);
        Iterator<ChunkPos> iterator = scanQueue.iterator();
        while (iterator.hasNext()) {
            if (!pending.remove(iterator.next())) {
                iterator.remove();
            }
        }
    }

    private void scanChunk(ClientLevel level, LevelChunk chunk) {
        OreColorMap colorMap = OreColorMap.getInstance();
        ChunkPos cp = chunk.getPos();
        Long2IntOpenHashMap found = new Long2IntOpenHashMap();
        found.defaultReturnValue(-1);

        LevelChunkSection[] sections = chunk.getSections();
        int minSectionY = chunk.getMinSection();
        int baseX = cp.getMinBlockX();
        int baseZ = cp.getMinBlockZ();

        for (int sIdx = 0; sIdx < sections.length; sIdx++) {
            LevelChunkSection section = sections[sIdx];
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            // Palette skip: skip entire 16x16x16 section if no tracked ore appears in its palette
            if (!section.maybeHas(state -> colorMap.isTrackedOre(state.getBlock()))) {
                continue;
            }

            int baseY = (minSectionY + sIdx) << 4;
            for (int y = 0; y < 16; y++) {
                int wy = baseY + y;
                for (int z = 0; z < 16; z++) {
                    int wz = baseZ + z;
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        int rgb = colorMap.getColor(state.getBlock());
                        if (rgb != -1) {
                            int wx = baseX + x;
                            scratchPos.set(wx, wy, wz);
                            boolean exposed = isExposed(level, wx, wy, wz);
                            int packed = (rgb & RGB_MASK) | (exposed ? EXPOSED_BIT : 0);
                            found.put(BlockPos.asLong(wx, wy, wz), packed);
                        }
                    }
                }
            }
        }

        if (found.isEmpty()) {
            cache.remove(cp);
        } else {
            cache.put(cp, found);
        }
    }

    public void onBlockUpdated(ClientLevel level, BlockPos pos, BlockState newState) {
        if (level == null || pos == null) {
            return;
        }
        updateSingleBlock(level, pos.getX(), pos.getY(), pos.getZ(), newState);
        // Update 6 adjacent neighbors so exposedOnly immediately reveals newly uncovered ores
        for (Direction dir : Direction.values()) {
            int nx = pos.getX() + dir.getStepX();
            int ny = pos.getY() + dir.getStepY();
            int nz = pos.getZ() + dir.getStepZ();
            refreshNeighborExposure(level, nx, ny, nz);
        }
    }

    public void onExplosion(ClientLevel level, Iterable<BlockPos> affectedPositions) {
        if (level == null || affectedPositions == null) {
            return;
        }
        for (BlockPos pos : affectedPositions) {
            onBlockUpdated(level, pos, level.getBlockState(pos));
        }
    }

    private void updateSingleBlock(ClientLevel level, int x, int y, int z, BlockState state) {
        ChunkPos cp = new ChunkPos(x >> 4, z >> 4);
        long packedPos = BlockPos.asLong(x, y, z);
        int rgb = OreColorMap.getInstance().getColor(state.getBlock());
        if (rgb == -1) {
            Long2IntOpenHashMap map = cache.get(cp);
            if (map != null) {
                map.remove(packedPos);
                if (map.isEmpty()) {
                    cache.remove(cp);
                }
            }
        } else {
            Long2IntOpenHashMap map = cache.computeIfAbsent(cp, k -> {
                Long2IntOpenHashMap m = new Long2IntOpenHashMap();
                m.defaultReturnValue(-1);
                return m;
            });
            boolean exposed = isExposed(level, x, y, z);
            map.put(packedPos, (rgb & RGB_MASK) | (exposed ? EXPOSED_BIT : 0));
        }
    }

    private void refreshNeighborExposure(ClientLevel level, int x, int y, int z) {
        ChunkPos cp = new ChunkPos(x >> 4, z >> 4);
        Long2IntOpenHashMap map = cache.get(cp);
        if (map == null) {
            return;
        }
        long key = BlockPos.asLong(x, y, z);
        int existing = map.get(key);
        if (existing == -1) {
            return;
        }
        boolean exposed = isExposed(level, x, y, z);
        int updated = (existing & RGB_MASK) | (exposed ? EXPOSED_BIT : 0);
        if (updated != existing) {
            map.put(key, updated);
        }
    }

    private boolean isExposed(ClientLevel level, int x, int y, int z) {
        for (Direction dir : Direction.values()) {
            neighborPos.set(x + dir.getStepX(), y + dir.getStepY(), z + dir.getStepZ());
            if (!level.isOutsideBuildHeight(neighborPos.getY())) {
                BlockState adj = level.getBlockState(neighborPos);
                if (!adj.isSolidRender(level, neighborPos)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Collects the top-K nearest ores into the internal primitive max-heap (zero boxing).
     * Returns the count of valid entries ready to read via getResultPos / getResultRgb.
     */
    public int queryNearest(double eyeX, double eyeY, double eyeZ, double maxDistance, boolean exposedOnly, int maxBoxes) {
        if (maxBoxes <= 0 || maxDistance <= 0.0) {
            heapSize = 0;
            return 0;
        }
        if (heapCapacity != maxBoxes) {
            heapCapacity = maxBoxes;
            heapPos = new long[heapCapacity];
            heapPacked = new int[heapCapacity];
            heapDistSq = new double[heapCapacity];
        }
        heapSize = 0;

        double maxDistSq = maxDistance * maxDistance;
        int minChunkX = ((int) Math.floor(eyeX - maxDistance)) >> 4;
        int maxChunkX = ((int) Math.floor(eyeX + maxDistance)) >> 4;
        int minChunkZ = ((int) Math.floor(eyeZ - maxDistance)) >> 4;
        int maxChunkZ = ((int) Math.floor(eyeZ + maxDistance)) >> 4;

        for (Map.Entry<ChunkPos, Long2IntOpenHashMap> entry : cache.entrySet()) {
            ChunkPos cp = entry.getKey();
            if (cp.x < minChunkX || cp.x > maxChunkX || cp.z < minChunkZ || cp.z > maxChunkZ) {
                continue;
            }
            Long2IntOpenHashMap map = entry.getValue();
            for (Long2IntMap.Entry ore : map.long2IntEntrySet()) {
                int packed = ore.getIntValue();
                if (exposedOnly && (packed & EXPOSED_BIT) == 0) {
                    continue;
                }
                long posLong = ore.getLongKey();
                double dx = (BlockPos.getX(posLong) + 0.5) - eyeX;
                double dy = (BlockPos.getY(posLong) + 0.5) - eyeY;
                double dz = (BlockPos.getZ(posLong) + 0.5) - eyeZ;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq > maxDistSq) {
                    continue;
                }
                offerHeap(posLong, packed, distSq);
            }
        }
        return heapSize;
    }

    private void offerHeap(long posLong, int packed, double distSq) {
        if (heapSize < heapCapacity) {
            int i = heapSize++;
            heapPos[i] = posLong;
            heapPacked[i] = packed;
            heapDistSq[i] = distSq;
            siftUp(i);
        } else if (distSq < heapDistSq[0]) {
            heapPos[0] = posLong;
            heapPacked[0] = packed;
            heapDistSq[0] = distSq;
            siftDown(0);
        }
    }

    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) >>> 1;
            if (heapDistSq[i] <= heapDistSq[parent]) {
                break;
            }
            swap(i, parent);
            i = parent;
        }
    }

    private void siftDown(int i) {
        while (true) {
            int left = (i << 1) + 1;
            int right = left + 1;
            int largest = i;
            if (left < heapSize && heapDistSq[left] > heapDistSq[largest]) {
                largest = left;
            }
            if (right < heapSize && heapDistSq[right] > heapDistSq[largest]) {
                largest = right;
            }
            if (largest == i) {
                break;
            }
            swap(i, largest);
            i = largest;
        }
    }

    private void swap(int a, int b) {
        long tp = heapPos[a];
        heapPos[a] = heapPos[b];
        heapPos[b] = tp;

        int tc = heapPacked[a];
        heapPacked[a] = heapPacked[b];
        heapPacked[b] = tc;

        double td = heapDistSq[a];
        heapDistSq[a] = heapDistSq[b];
        heapDistSq[b] = td;
    }

    public long getResultPos(int index) {
        return heapPos[index];
    }

    public int getResultRgb(int index) {
        return heapPacked[index] & RGB_MASK;
    }

    public double getResultDistSq(int index) {
        return heapDistSq[index];
    }

    public int getCachedChunkCount() {
        return cache.size();
    }

    public int getQueuedChunkCount() {
        return scanQueue.size();
    }
}
