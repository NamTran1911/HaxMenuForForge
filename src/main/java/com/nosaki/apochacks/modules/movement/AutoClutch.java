package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Automated MLG water bucket / hay bale / slime / cobweb fall-damage clutch.
 */
public class AutoClutch extends Module {
    public final NumberSetting minFall = addSetting(new NumberSetting(
            "Min Fall", "Minimum fall distance before attempting clutch", 4.0, 3.0, 20.0, 0.5, "m"
    ));
    public final BoolSetting pickupWater = addSetting(new BoolSetting(
            "Pickup Water", "Collect water back after landing safely", true
    ));

    private BlockPos placedWaterPos = null;
    private int ticksSinceWater = 0;

    public AutoClutch() {
        super("AutoClutch", "Automatic water bucket or hay bale MLG clutch on falls", Category.MOVEMENT);
    }

    @Override
    protected void onDisable() {
        placedWaterPos = null;
        ticksSinceWater = 0;
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            return;
        }
        LocalPlayer player = MC.player;

        // Pickup water after landing safely
        if (placedWaterPos != null) {
            ticksSinceWater++;
            if (player.onGround() && pickupWater.get()) {
                int bucketSlot = findHotbarItem(player, Items.BUCKET);
                if (bucketSlot != -1) {
                    player.getInventory().selected = bucketSlot;
                    BlockHitResult hit = new BlockHitResult(
                            Vec3.atCenterOf(placedWaterPos), Direction.UP, placedWaterPos, false
                    );
                    MC.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                }
                placedWaterPos = null;
                ticksSinceWater = 0;
                return;
            }
            if (ticksSinceWater > 40) {
                placedWaterPos = null;
                ticksSinceWater = 0;
            }
        }

        if (player.onGround() || player.isInWater() || player.isFallFlying() || player.getAbilities().mayfly) {
            return;
        }
        if (player.fallDistance < minFall.getFloat() || player.getDeltaMovement().y > -0.2) {
            return;
        }

        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 below = eye.add(0, -4.5, 0);
        BlockHitResult hit = MC.level.clip(new ClipContext(
                eye, below, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
        ));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) {
            return;
        }

        double distToGround = player.getY() - hit.getLocation().y;
        if (distToGround > 3.2) {
            return;
        }

        int slot = findHotbarItem(player, Items.WATER_BUCKET);
        boolean isWater = slot != -1;
        if (slot == -1) slot = findHotbarItem(player, Items.HAY_BLOCK);
        if (slot == -1) slot = findHotbarItem(player, Items.SLIME_BLOCK);
        if (slot == -1) slot = findHotbarItem(player, Items.COBWEB);
        if (slot == -1) {
            return;
        }

        player.getInventory().selected = slot;
        player.setXRot(88.0f);

        if (isWater) {
            MC.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            placedWaterPos = hit.getBlockPos().above();
            ticksSinceWater = 0;
        } else {
            MC.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        }
        player.swing(InteractionHand.MAIN_HAND);
    }

    private int findHotbarItem(LocalPlayer player, Item item) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(item)) {
                return i;
            }
        }
        return -1;
    }
}
