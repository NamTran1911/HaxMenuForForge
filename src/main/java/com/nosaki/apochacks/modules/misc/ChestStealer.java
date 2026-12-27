package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

public class ChestStealer extends Module {
    public final NumberSetting delayMs = addSetting(new NumberSetting(
            "Delay Ms", "Delay between container slot transfers", 35.0, 0.0, 200.0, 1.0, "ms"
    ));
    public final BoolSetting autoClose = addSetting(new BoolSetting(
            "Auto Close", "Close supported containers after they are empty", true
    ));
    public final BoolSetting respectTitleFilter = addSetting(new BoolSetting(
            "Respect Title Filter", "Skip storage menus with clearly non-storage titles", false
    ));

    private long nextClickMs;
    private AbstractContainerScreen<?> cachedTitleScreen;
    private boolean cachedTitleAllowed;

    public ChestStealer() {
        super("ChestStealer", "Moves supported container items into the inventory", Category.MISC);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null
                || !(MC.screen instanceof AbstractContainerScreen<?> screen)) {
            cachedTitleScreen = null;
            return;
        }

        LocalPlayer player = MC.player;
        AbstractContainerMenu menu = player.containerMenu;
        if (!(menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu)
                || (respectTitleFilter.get() && !isAllowedTitle(screen))) {
            return;
        }

        int containerSlots = menu.slots.size() - 36;
        if (containerSlots <= 0) {
            return;
        }

        boolean hasContents = false;
        int slotToMove = -1;
        for (int slot = 0; slot < containerSlots; slot++) {
            ItemStack stack = menu.slots.get(slot).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            hasContents = true;
            if (slotToMove < 0 && canStore(player, stack)) {
                slotToMove = slot;
            }
        }

        if (!hasContents) {
            if (autoClose.get()) {
                player.closeContainer();
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (slotToMove < 0 || now < nextClickMs) {
            return;
        }

        MC.gameMode.handleInventoryMouseClick(
                menu.containerId, slotToMove, 0, ClickType.QUICK_MOVE, player
        );
        nextClickMs = now + delayMs.getInt();
    }

    private boolean isAllowedTitle(AbstractContainerScreen<?> screen) {
        if (cachedTitleScreen != screen) {
            cachedTitleScreen = screen;
            String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
            cachedTitleAllowed = !title.contains("inventory")
                    && !title.contains("craft")
                    && !title.contains("furnace")
                    && !title.contains("enchant")
                    && !title.contains("anvil");
        }
        return cachedTitleAllowed;
    }

    private static boolean canStore(LocalPlayer player, ItemStack source) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack existing = player.getInventory().getItem(slot);
            if (existing.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameTags(existing, source)
                    && existing.getCount() < existing.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private void resetState() {
        nextClickMs = 0L;
        cachedTitleScreen = null;
        cachedTitleAllowed = false;
    }

    @Override
    protected void onDisable() {
        resetState();
    }

    @Override
    public void onLevelReset() {
        resetState();
    }
}
