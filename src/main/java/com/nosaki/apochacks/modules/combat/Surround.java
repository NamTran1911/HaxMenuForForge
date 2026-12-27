package com.nosaki.apochacks.modules.combat;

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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.BlockState;

public class Surround extends Module {
    private static final int[] OFFSET_X = {0, 0, 1, -1};
    private static final int[] OFFSET_Z = {-1, 1, 0, 0};

    public final NumberSetting delayMs = addSetting(new NumberSetting(
            "Delay Ms", "Delay between block placements", 25.0, 0.0, 150.0, 1.0, "ms"
    ));
    public final BoolSetting swingHand = addSetting(new BoolSetting(
            "Swing Hand", "Swing the main hand after placing", true
    ));
    public final BoolSetting autoDisable = addSetting(new BoolSetting(
            "Auto Disable", "Disable when surrounded or after leaving the starting block", true
    ));
    public final BoolSetting restoreSlot = addSetting(new BoolSetting(
            "Restore Slot", "Restore the original hotbar slot when finished", true
    ));

    private final BlockPos.MutableBlockPos targetPos = new BlockPos.MutableBlockPos();
    private boolean startCaptured;
    private int startX;
    private int startY;
    private int startZ;
    private int savedSlot = -1;
    private long nextPlaceMs;

    public Surround() {
        super("Surround", "Places solid blocks around your feet against hordes", Category.COMBAT);
    }

    @Override
    protected void onEnable() {
        resetState();
        captureStartPosition();
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            return;
        }

        LocalPlayer player = MC.player;
        if (!startCaptured) {
            captureStartPosition();
        }

        int playerX = Mth.floor(player.getX());
        int playerY = Mth.floor(player.getY());
        int playerZ = Mth.floor(player.getZ());
        if (autoDisable.get() && (playerX != startX || playerY != startY || playerZ != startZ)) {
            setEnabled(false);
            return;
        }

        long now = System.currentTimeMillis();
        boolean allSolid = true;
        BlockHitResult placementHit = null;
        for (int i = 0; i < OFFSET_X.length; i++) {
            targetPos.set(playerX + OFFSET_X[i], startY, playerZ + OFFSET_Z[i]);
            BlockState state = MC.level.getBlockState(targetPos);
            if (state.blocksMotion() && state.isCollisionShapeFullBlock(MC.level, targetPos)) {
                continue;
            }

            allSolid = false;
            if (placementHit != null || now < nextPlaceMs || !state.canBeReplaced()
                    || intersectsPlayer(player.getBoundingBox(), targetPos)) {
                continue;
            }
            placementHit = BlockUtil.findPlacementHit(MC.level, targetPos);
        }

        if (autoDisable.get() && allSolid) {
            setEnabled(false);
            return;
        }
        if (placementHit == null || now < nextPlaceMs || !ensureSafeBlock(player)) {
            return;
        }

        InteractionResult result = MC.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, placementHit);
        if (result.consumesAction()) {
            if (swingHand.get()) {
                player.swing(InteractionHand.MAIN_HAND);
            }
            nextPlaceMs = now + delayMs.getInt();
        }
    }

    private void captureStartPosition() {
        if (MC.player == null) {
            return;
        }
        startX = Mth.floor(MC.player.getX());
        startY = Mth.floor(MC.player.getY());
        startZ = Mth.floor(MC.player.getZ());
        savedSlot = MC.player.getInventory().selected;
        startCaptured = true;
    }

    private static boolean intersectsPlayer(AABB bounds, BlockPos pos) {
        return bounds.intersects(pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
    }

    private boolean ensureSafeBlock(LocalPlayer player) {
        if (BlockUtil.isSafeScaffoldBlock(player.getMainHandItem())) {
            return true;
        }
        int slot = BlockUtil.findSafeHotbarBlockSlot(player);
        if (slot < 0) {
            return false;
        }
        player.getInventory().selected = slot;
        return true;
    }

    private void restoreOriginalSlot() {
        if (restoreSlot.get() && savedSlot >= 0 && savedSlot < 9 && MC.player != null) {
            MC.player.getInventory().selected = savedSlot;
        }
    }

    private void resetState() {
        startCaptured = false;
        startX = 0;
        startY = 0;
        startZ = 0;
        savedSlot = -1;
        nextPlaceMs = 0L;
    }

    @Override
    protected void onDisable() {
        restoreOriginalSlot();
        resetState();
    }

    @Override
    public void onLevelReset() {
        restoreOriginalSlot();
        resetState();
    }
}
