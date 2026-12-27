package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public class AutoReplenish extends Module {
    public final NumberSetting minCount = addSetting(new NumberSetting(
            "Min Count", "Replenish hotbar stacks at or below this count", 16.0, 1.0, 32.0, 1.0, ""
    ));
    public final NumberSetting delayMs = addSetting(new NumberSetting(
            "Delay Ms", "Delay between inventory slot actions", 80.0, 0.0, 250.0, 1.0, "ms"
    ));
    public final BoolSetting onlyBlocksAndFood = addSetting(new BoolSetting(
            "Only Blocks And Food", "Replenish only block items and edible items", false
    ));

    private long nextClickMs;
    private int pendingSourceSlot = -1;
    private int pendingHotbarSlot = -1;
    private int pendingStep;

    public AutoReplenish() {
        super("AutoReplenish", "Refills low hotbar stacks from the main inventory", Category.MISC);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            return;
        }

        LocalPlayer player = MC.player;
        InventoryMenu menu = player.inventoryMenu;
        if (player.containerMenu != menu) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now < nextClickMs) {
            return;
        }
        if (pendingStep > 0) {
            continuePendingRefill(player, menu, now);
            return;
        }
        if (!menu.getCarried().isEmpty()) {
            return;
        }

        findRefill(menu);
        if (pendingSourceSlot >= 0) {
            continuePendingRefill(player, menu, now);
        }
    }

    private void findRefill(InventoryMenu menu) {
        int threshold = minCount.getInt();
        for (int hotbarSlot = 36; hotbarSlot <= 44; hotbarSlot++) {
            ItemStack target = menu.slots.get(hotbarSlot).getItem();
            if (target.isEmpty() || target.getMaxStackSize() <= 1
                    || target.getCount() > threshold || target.getCount() >= target.getMaxStackSize()
                    || (onlyBlocksAndFood.get() && !isBlockOrFood(target))) {
                continue;
            }

            for (int sourceSlot = 9; sourceSlot <= 35; sourceSlot++) {
                ItemStack source = menu.slots.get(sourceSlot).getItem();
                if (source.getCount() > 0 && ItemStack.isSameItemSameTags(target, source)) {
                    pendingSourceSlot = sourceSlot;
                    pendingHotbarSlot = hotbarSlot;
                    pendingStep = 0;
                    return;
                }
            }
        }
    }

    private static boolean isBlockOrFood(ItemStack stack) {
        return stack.getItem() instanceof BlockItem || stack.getItem().isEdible();
    }

    private void continuePendingRefill(LocalPlayer player, InventoryMenu menu, long now) {
        if (pendingStep == 0) {
            click(player, menu, pendingSourceSlot);
            pendingStep = 1;
        } else if (pendingStep == 1) {
            click(player, menu, pendingHotbarSlot);
            if (menu.getCarried().isEmpty()) {
                clearPendingRefill();
            } else {
                pendingStep = 2;
            }
        } else {
            click(player, menu, pendingSourceSlot);
            clearPendingRefill();
        }
        nextClickMs = now + delayMs.getInt();
    }

    private void click(LocalPlayer player, InventoryMenu menu, int slot) {
        MC.gameMode.handleInventoryMouseClick(
                menu.containerId, slot, 0, ClickType.PICKUP, player
        );
    }

    private void clearPendingRefill() {
        pendingSourceSlot = -1;
        pendingHotbarSlot = -1;
        pendingStep = 0;
    }

    private void returnCursorStack() {
        if (pendingStep > 0 && MC.player != null && MC.gameMode != null
                && MC.player.containerMenu == MC.player.inventoryMenu
                && pendingSourceSlot >= 0
                && !MC.player.inventoryMenu.getCarried().isEmpty()) {
            click(MC.player, MC.player.inventoryMenu, pendingSourceSlot);
        }
    }

    @Override
    protected void onDisable() {
        returnCursorStack();
        clearPendingRefill();
        nextClickMs = 0L;
    }

    @Override
    public void onLevelReset() {
        returnCursorStack();
        clearPendingRefill();
        nextClickMs = 0L;
    }
}
