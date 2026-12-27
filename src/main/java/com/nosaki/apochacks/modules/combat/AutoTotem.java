package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Items;

public class AutoTotem extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Always keeps a totem in the offhand or swaps below a health threshold",
            "Always", "Always", "BelowHP"
    ));
    public final NumberSetting healthThreshold = addSetting(new NumberSetting(
            "Health Threshold", "Swap a totem into the offhand at or below this health", 10.0, 2.0, 20.0, 0.5, "hp"
    ));
    public final NumberSetting delayMs = addSetting(new NumberSetting(
            "Delay Ms", "Delay between totem swaps", 50.0, 0.0, 250.0, 1.0, "ms"
    ));
    public final BoolSetting pauseWhileUsing = addSetting(new BoolSetting(
            "Pause While Using", "Pause while using an item", true
    ));

    private long nextClickMs;

    public AutoTotem() {
        super("AutoTotem", "Moves a totem of undying into the offhand", Category.COMBAT);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            return;
        }

        LocalPlayer player = MC.player;
        InventoryMenu menu = player.inventoryMenu;
        if (player.containerMenu != menu || (pauseWhileUsing.get() && player.isUsingItem())
                || player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            return;
        }
        if (mode.is("BelowHP")
                && player.getHealth() + player.getAbsorptionAmount() > healthThreshold.getFloat()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now < nextClickMs) {
            return;
        }

        for (int slot = 9; slot <= 44; slot++) {
            if (menu.slots.get(slot).getItem().is(Items.TOTEM_OF_UNDYING)) {
                MC.gameMode.handleInventoryMouseClick(
                        menu.containerId, slot, 40, ClickType.SWAP, player
                );
                nextClickMs = now + delayMs.getInt();
                return;
            }
        }
    }

    @Override
    protected void onDisable() {
        nextClickMs = 0L;
    }

    @Override
    public void onLevelReset() {
        nextClickMs = 0L;
    }
}
