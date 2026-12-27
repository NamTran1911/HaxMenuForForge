package com.nosaki.apochacks.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class BlockUtil {
    private BlockUtil() {
    }

    public static boolean isSafeScaffoldBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
            return false;
        }
        return isSafeScaffoldBlock(blockItem.getBlock());
    }

    public static boolean isSafeScaffoldBlock(Block block) {
        if (block == null || block == Blocks.AIR) {
            return false;
        }
        if (block instanceof FallingBlock
                || block instanceof EntityBlock
                || block instanceof TntBlock
                || block instanceof MagmaBlock
                || block instanceof CampfireBlock
                || block instanceof CactusBlock
                || block instanceof WebBlock
                || block instanceof SlabBlock
                || block instanceof StairBlock
                || block instanceof FenceBlock
                || block instanceof WallBlock) {
            return false;
        }
        BlockState state = block.defaultBlockState();
        net.minecraft.world.level.EmptyBlockGetter getter = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        return state.isCollisionShapeFullBlock(getter, BlockPos.ZERO)
                && state.blocksMotion();
    }

    public static int findSafeHotbarBlockSlot(LocalPlayer player) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (isSafeScaffoldBlock(stack)) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * Finds a valid neighboring solid face to place a block into targetPos.
     */
    public static BlockHitResult findPlacementHit(ClientLevel level, BlockPos targetPos) {
        if (!level.getBlockState(targetPos).canBeReplaced()) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = targetPos.relative(dir);
            BlockState nState = level.getBlockState(neighbor);
            if (!nState.isAir() && !nState.canBeReplaced() && nState.blocksMotion()) {
                Direction hitFace = dir.getOpposite();
                Vec3 hitVec = new Vec3(
                        neighbor.getX() + 0.5 + hitFace.getStepX() * 0.5,
                        neighbor.getY() + 0.5 + hitFace.getStepY() * 0.5,
                        neighbor.getZ() + 0.5 + hitFace.getStepZ() * 0.5
                );
                return new BlockHitResult(hitVec, hitFace, neighbor, false);
            }
        }
        return null;
    }

    /**
     * Returns true if shifting the player slightly downward finds no ground collision
     * within the given horizontal edge margin (eagle crouch / SafeWalk probe).
     */
    public static boolean isNearEdge(ClientLevel level, LocalPlayer player, double edgeMargin) {
        AABB box = player.getBoundingBox();
        double yCheck = -0.15;
        AABB shrunk = box.deflate(edgeMargin, 0.0, edgeMargin).move(0.0, yCheck, 0.0);
        return level.noCollision(player, shrunk);
    }

    public static boolean isDirectionOverVoid(ClientLevel level, LocalPlayer player, double dx, double dz) {
        AABB testBox = player.getBoundingBox().move(dx, -0.5, dz);
        return level.noCollision(player, testBox);
    }
}
