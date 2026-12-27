package com.nosaki.apochacks.modules.world;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Switches to the fastest harvesting tool in the hotbar while mining blocks.
 */
public class AutoTool extends Module {
    public final BoolSetting restoreSlot = addSetting(new BoolSetting(
            "Restore Slot", "Restore previous slot after releasing mine button", true
    ));

    private int savedSlot = -1;

    public AutoTool() {
        super("AutoTool", "Automatically equips the fastest tool while mining", Category.WORLD);
    }

    @Override
    protected void onDisable() {
        restoreIfNeeded();
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.screen != null) {
            restoreIfNeeded();
            return;
        }
        LocalPlayer player = MC.player;
        boolean mining = MC.options.keyAttack.isDown() && MC.hitResult instanceof BlockHitResult;
        if (!mining) {
            restoreIfNeeded();
            return;
        }

        BlockPos pos = ((BlockHitResult) MC.hitResult).getBlockPos();
        BlockState state = MC.level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(MC.level, pos) < 0.0f) {
            return;
        }

        int bestSlot = player.getInventory().selected;
        float bestSpeed = getSpeed(player.getInventory().getItem(bestSlot), state);

        for (int slot = 0; slot < 9; slot++) {
            float speed = getSpeed(player.getInventory().getItem(slot), state);
            if (speed > bestSpeed + 0.01f) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }
        if (bestSlot != player.getInventory().selected) {
            if (savedSlot == -1) {
                savedSlot = player.getInventory().selected;
            }
            player.getInventory().selected = bestSlot;
        }
    }

    private float getSpeed(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) {
            return 1.0f;
        }
        return stack.getDestroySpeed(state);
    }

    private void restoreIfNeeded() {
        if (restoreSlot.get() && savedSlot >= 0 && savedSlot < 9 && MC.player != null) {
            MC.player.getInventory().selected = savedSlot;
        }
        savedSlot = -1;
    }
}
