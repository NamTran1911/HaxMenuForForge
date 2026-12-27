package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.util.BlockUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Predictive bridge placement that leaves camera rotation and edge sneaking to the player/SafeWalk.
 */
public class ScaffoldBridge extends Module {
    private static final double MAX_REACH_SQR = 4.5 * 4.5;
    private static final double MIN_HORIZONTAL_SPEED_SQR = 0.0025;
    private static final int[] CARDINAL_X = {0, 0, 1, -1};
    private static final int[] CARDINAL_Z = {-1, 1, 0, 0};
    private static final int[] DIAGONAL_X = {1, 1, -1, -1};
    private static final int[] DIAGONAL_Z = {-1, 1, -1, 1};

    public final NumberSetting lookaheadTicks = addSetting(new NumberSetting(
            "Lookahead", "Horizontal velocity prediction for bridge placement", 2.0, 0.0, 6.0, 0.25, "t"
    ));
    public final BoolSetting keepY = addSetting(new BoolSetting(
            "Keep Y", "Keep placing at the starting ground level", false
    ));
    public final BoolSetting tower = addSetting(new BoolSetting(
            "Tower", "Place directly below while jumping", false
    ));
    public final BoolSetting restoreSlot = addSetting(new BoolSetting(
            "Restore Slot", "Restore original hotbar slot when disabling", true
    ));
    public final BoolSetting swingHand = addSetting(new BoolSetting(
            "Swing Hand", "Play visible main-hand swing animation on placement", true
    ));
    public final NumberSetting minDelayMs = addSetting(new NumberSetting(
            "Min Delay", "Minimum placement delay", 0.0, 0.0, 250.0, 1.0, "ms"
    ));
    public final NumberSetting maxDelayMs = addSetting(new NumberSetting(
            "Max Delay", "Maximum placement delay", 35.0, 0.0, 250.0, 1.0, "ms"
    ));

    private int savedSlot = -1;
    private int lockedY = Integer.MIN_VALUE;
    private final BlockPos.MutableBlockPos candidatePos = new BlockPos.MutableBlockPos();
    private long nextPlaceTimeMs;

    public ScaffoldBridge() {
        super("ScaffoldBridge", "Predictive bridging without camera rotation or automatic sneaking", Category.MOVEMENT);
    }

    @Override
    public String getHudSuffix() {
        if (tower.get()) {
            return "Tower";
        }
        return keepY.get() ? "KeepY" : lookaheadTicks.getInt() + "t";
    }

    @Override
    protected void onEnable() {
        resetState();
        if (MC.player != null) {
            savedSlot = MC.player.getInventory().selected;
            if (inGame() && keepY.get()) {
                lockedY = getFeetPlacementY(MC.player);
            }
        }
    }

    @Override
    protected void onDisable() {
        if (restoreSlot.get() && savedSlot >= 0 && savedSlot < 9 && MC.player != null) {
            MC.player.getInventory().selected = savedSlot;
        }
        resetState();
    }

    @Override
    public void onLevelReset() {
        resetState();
    }

    private void resetState() {
        savedSlot = -1;
        lockedY = Integer.MIN_VALUE;
        nextPlaceTimeMs = 0L;
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            return;
        }

        LocalPlayer player = MC.player;
        boolean keepYEnabled = keepY.get();
        boolean jumpHeld = MC.options.keyJump.isDown();
        if (!keepYEnabled) {
            lockedY = Integer.MIN_VALUE;
        }

        Vec3 motion = player.getDeltaMovement();
        boolean horizontalInput = Math.abs(player.input.forwardImpulse) > 0.01f
                || Math.abs(player.input.leftImpulse) > 0.01f;
        boolean horizontalSpeed = motion.x * motion.x + motion.z * motion.z
                > MIN_HORIZONTAL_SPEED_SQR;
        boolean towerPlacement = tower.get() && jumpHeld && !horizontalInput && !horizontalSpeed;

        int feetY = getFeetPlacementY(player);
        if (keepYEnabled) {
            if (lockedY == Integer.MIN_VALUE || towerPlacement) {
                lockedY = feetY;
            } else if (player.onGround() && !jumpHeld && hasRealSurface(player, feetY)) {
                lockedY = feetY;
            }
        }

        int targetY = keepYEnabled ? lockedY : feetY;
        if (keepYEnabled && player.getY() < lockedY) {
            targetY = feetY;
            if (player.onGround() && !jumpHeld && hasRealSurface(player, feetY)) {
                lockedY = feetY;
            }
        }

        long now = System.currentTimeMillis();
        if (now < nextPlaceTimeMs) {
            return;
        }

        int feetX = Mth.floor(player.getX());
        int feetZ = Mth.floor(player.getZ());
        int leadX = Mth.floor(player.getX() + motion.x * lookaheadTicks.get());
        int leadZ = Mth.floor(player.getZ() + motion.z * lookaheadTicks.get());
        BlockHitResult hit = findPlacementHit(
                player, feetX, feetZ, targetY, leadX, leadZ, towerPlacement
        );
        if (hit == null) {
            return;
        }
        if (!ensureSafeBlock(player)) {
            return;
        }

        InteractionResult result = MC.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        if (result.consumesAction()) {
            if (swingHand.get()) {
                player.swing(InteractionHand.MAIN_HAND);
            }
            scheduleNextPlace(now);
        }
    }

    private static int getFeetPlacementY(LocalPlayer player) {
        return Mth.floor(player.getY() + 1.0E-4) - 1;
    }

    private boolean hasRealSurface(LocalPlayer player, int surfaceY) {
        candidatePos.set(Mth.floor(player.getX()), surfaceY, Mth.floor(player.getZ()));
        BlockState state = MC.level.getBlockState(candidatePos);
        return state.blocksMotion() && !state.getCollisionShape(MC.level, candidatePos).isEmpty();
    }

    private BlockHitResult findPlacementHit(LocalPlayer player, int feetX, int feetZ, int targetY,
                                            int leadX, int leadZ, boolean towerPlacement) {
        BlockHitResult hit = findValidPlacementHit(player, feetX, targetY, feetZ);
        if (hit != null || towerPlacement) {
            return hit;
        }
        if (leadX != feetX || leadZ != feetZ) {
            hit = findValidPlacementHit(player, leadX, targetY, leadZ);
            if (hit != null) {
                return hit;
            }
        }

        hit = findClosestNeighborHit(player, feetX, feetZ, targetY, CARDINAL_X, CARDINAL_Z);
        if (hit != null) {
            return hit;
        }
        return findClosestNeighborHit(player, feetX, feetZ, targetY, DIAGONAL_X, DIAGONAL_Z);
    }

    private BlockHitResult findClosestNeighborHit(LocalPlayer player, int feetX, int feetZ, int targetY,
                                                   int[] offsetX, int[] offsetZ) {
        BlockHitResult closestHit = null;
        double closestDistanceSq = Double.POSITIVE_INFINITY;
        for (int i = 0; i < offsetX.length; i++) {
            int x = feetX + offsetX[i];
            int z = feetZ + offsetZ[i];
            BlockHitResult candidate = findValidPlacementHit(player, x, targetY, z);
            if (candidate == null) {
                continue;
            }
            double dx = x + 0.5 - player.getX();
            double dz = z + 0.5 - player.getZ();
            double distanceSq = dx * dx + dz * dz;
            if (distanceSq < closestDistanceSq) {
                closestHit = candidate;
                closestDistanceSq = distanceSq;
            }
        }
        return closestHit;
    }

    private BlockHitResult findValidPlacementHit(LocalPlayer player, int x, int y, int z) {
        candidatePos.set(x, y, z);
        if (!MC.level.getBlockState(candidatePos).canBeReplaced()) {
            return null;
        }
        AABB playerBounds = player.getBoundingBox();
        if (playerBounds.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0)) {
            return null;
        }
        BlockHitResult hit = BlockUtil.findPlacementHit(MC.level, candidatePos);
        if (hit == null) {
            return null;
        }
        Vec3 location = hit.getLocation();
        double dx = player.getX();
        double dy = player.getEyeY();
        double dz = player.getZ();
        dx -= location.x;
        dy -= location.y;
        dz -= location.z;
        return dx * dx + dy * dy + dz * dz <= MAX_REACH_SQR ? hit : null;
    }

    private void scheduleNextPlace(long now) {
        long minDelay = Math.max(0, minDelayMs.getInt());
        long maxDelay = Math.max(minDelay, maxDelayMs.getInt());
        long delay = maxDelay == minDelay
                ? minDelay
                : ThreadLocalRandom.current().nextLong(minDelay, maxDelay + 1L);
        nextPlaceTimeMs = now + delay;
    }

    private boolean ensureSafeBlock(LocalPlayer player) {
        if (BlockUtil.isSafeScaffoldBlock(player.getMainHandItem())) {
            return true;
        }
        int slot = BlockUtil.findSafeHotbarBlockSlot(player);
        if (slot == -1) {
            return false;
        }
        player.getInventory().selected = slot;
        return true;
    }
}
