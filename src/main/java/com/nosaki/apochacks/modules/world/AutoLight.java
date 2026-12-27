package com.nosaki.apochacks.modules.world;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Automatically places torches at feet when block light drops below threshold.
 */
public class AutoLight extends Module {
    public final NumberSetting minLight = addSetting(new NumberSetting(
            "Light Threshold", "Place torch when block light is at or below this value", 4.0, 0.0, 12.0, 1.0
    ));
    public final NumberSetting delayTicks = addSetting(new NumberSetting(
            "Delay", "Ticks between torch placements", 10.0, 2.0, 40.0, 1.0, "t"
    ));

    private int cooldown = 0;

    public AutoLight() {
        super("AutoLight", "Places torches automatically in dark caves and corridors", Category.WORLD);
    }

    @Override
    protected void onDisable() {
        cooldown = 0;
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        LocalPlayer player = MC.player;
        if (!player.onGround()) {
            return;
        }
        BlockPos pos = player.blockPosition();
        int light = MC.level.getBrightness(LightLayer.BLOCK, pos);
        if (light > minLight.getInt()) {
            return;
        }
        if (!MC.level.getBlockState(pos).isAir()) {
            return;
        }
        BlockPos below = pos.below();
        if (!MC.level.getBlockState(below).isFaceSturdy(MC.level, below, Direction.UP)) {
            return;
        }

        int torchSlot = -1;
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(Items.TORCH)) {
                torchSlot = i;
                break;
            }
        }
        if (torchSlot == -1) {
            return;
        }

        int prevSlot = player.getInventory().selected;
        player.getInventory().selected = torchSlot;
        BlockHitResult hit = new BlockHitResult(
                new Vec3(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5),
                Direction.UP, below, false
        );
        MC.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        player.swing(InteractionHand.MAIN_HAND);
        player.getInventory().selected = prevSlot;
        cooldown = delayTicks.getInt();
    }
}
