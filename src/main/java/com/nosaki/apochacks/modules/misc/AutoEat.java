package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Automatically eats hotbar food when hunger drops below threshold,
 * cleanly releasing keyUse when done or during panic.
 */
public class AutoEat extends Module {
    public final NumberSetting hungerThreshold = addSetting(new NumberSetting(
            "Hunger", "Start eating when food level is at or below this", 16.0, 2.0, 19.0, 1.0
    ));
    public final BoolSetting avoidBadFood = addSetting(new BoolSetting(
            "Avoid Bad Food", "Skip rotten flesh, spider eyes, and poisonous potatoes", true
    ));

    private boolean eating = false;
    private int savedSlot = -1;

    public AutoEat() {
        super("AutoEat", "Automatically eats hotbar food when hungry", Category.MISC);
    }

    @Override
    protected void onDisable() {
        stopEating();
    }

    @Override
    public void onPanic() {
        stopEating();
        super.onPanic();
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.screen != null) {
            stopEating();
            return;
        }
        LocalPlayer player = MC.player;
        if (player.getFoodData().getFoodLevel() > hungerThreshold.getInt()) {
            stopEating();
            return;
        }

        int foodSlot = findFoodSlot(player);
        if (foodSlot == -1) {
            stopEating();
            return;
        }

        if (!eating) {
            savedSlot = player.getInventory().selected;
            eating = true;
        }
        if (player.getInventory().selected != foodSlot) {
            player.getInventory().selected = foodSlot;
        }
        MC.options.keyUse.setDown(true);
    }

    private void stopEating() {
        if (!eating) {
            return;
        }
        eating = false;
        MC.options.keyUse.setDown(false);
        if (savedSlot >= 0 && savedSlot < 9 && MC.player != null) {
            MC.player.getInventory().selected = savedSlot;
        }
        savedSlot = -1;
    }

    private int findFoodSlot(LocalPlayer player) {
        int bestSlot = -1;
        int bestNutrition = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEdible()) {
                continue;
            }
            if (avoidBadFood.get() && isBadFood(stack)) {
                continue;
            }
            FoodProperties props = stack.getItem().getFoodProperties(stack, player);
            int nutrition = props != null ? props.getNutrition() : 0;
            if (nutrition > bestNutrition) {
                bestNutrition = nutrition;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private boolean isBadFood(ItemStack stack) {
        return stack.is(Items.ROTTEN_FLESH)
                || stack.is(Items.SPIDER_EYE)
                || stack.is(Items.POISONOUS_POTATO)
                || stack.is(Items.PUFFERFISH)
                || stack.is(Items.CHORUS_FRUIT);
    }
}
