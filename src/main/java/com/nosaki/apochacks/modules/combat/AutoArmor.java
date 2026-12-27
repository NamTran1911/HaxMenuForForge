package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public class AutoArmor extends Module {
    public final NumberSetting delayMs = addSetting(new NumberSetting(
            "Delay Ms", "Delay between inventory slot actions", 75.0, 0.0, 250.0, 1.0, "ms"
    ));
    public final BoolSetting onlyEmptySlots = addSetting(new BoolSetting(
            "Only Empty Slots", "Equip armor only into empty armor slots", false
    ));
    public final BoolSetting skipNonArmor = addSetting(new BoolSetting(
            "Skip Non-Armor", "Never replace custom items or Elytra in armor slots", true
    ));
    public final BoolSetting onlyInInventory = addSetting(new BoolSetting(
            "Only In Inventory", "Run only while the player inventory screen is open", false
    ));

    private long nextClickMs;
    private int pendingSourceSlot = -1;
    private int pendingArmorSlot = -1;
    private int pendingStep;

    public AutoArmor() {
        super("AutoArmor", "Equips better armor from the inventory", Category.COMBAT);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.gameMode == null || !isAllowedScreen()) {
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
            continuePendingSwap(player, menu, now);
            return;
        }
        if (!menu.getCarried().isEmpty()) {
            return;
        }

        findUpgrade(menu);
        if (pendingSourceSlot >= 0) {
            continuePendingSwap(player, menu, now);
        }
    }

    private boolean isAllowedScreen() {
        if (onlyInInventory.get()) {
            return MC.screen instanceof InventoryScreen;
        }
        return MC.screen == null;
    }

    private void findUpgrade(InventoryMenu menu) {
        for (int armorSlot = 5; armorSlot <= 8; armorSlot++) {
            ItemStack worn = menu.slots.get(armorSlot).getItem();
            if (onlyEmptySlots.get() && !worn.isEmpty()) {
                continue;
            }
            if (skipNonArmor.get() && !worn.isEmpty()
                    && (!(worn.getItem() instanceof ArmorItem) || worn.is(Items.ELYTRA))) {
                continue;
            }

            EquipmentSlot equipmentSlot = getEquipmentSlot(armorSlot);
            float wornScore = worn.getItem() instanceof ArmorItem ? score(worn) : 0.0f;
            int bestSource = -1;
            float bestScore = wornScore;
            for (int sourceSlot = 9; sourceSlot <= 44; sourceSlot++) {
                ItemStack candidate = menu.slots.get(sourceSlot).getItem();
                if (!(candidate.getItem() instanceof ArmorItem armor)
                        || armor.getType().getSlot() != equipmentSlot) {
                    continue;
                }

                float candidateScore = score(candidate);
                if (candidateScore > bestScore) {
                    bestSource = sourceSlot;
                    bestScore = candidateScore;
                }
            }

            if (bestSource >= 0) {
                pendingSourceSlot = bestSource;
                pendingArmorSlot = armorSlot;
                pendingStep = 0;
                return;
            }
        }
    }

    private static EquipmentSlot getEquipmentSlot(int armorMenuSlot) {
        return switch (armorMenuSlot) {
            case 5 -> EquipmentSlot.HEAD;
            case 6 -> EquipmentSlot.CHEST;
            case 7 -> EquipmentSlot.LEGS;
            default -> EquipmentSlot.FEET;
        };
    }

    private static float score(ItemStack stack) {
        ArmorItem armor = (ArmorItem) stack.getItem();
        int protection = EnchantmentHelper.getItemEnchantmentLevel(
                Enchantments.ALL_DAMAGE_PROTECTION, stack
        );
        int unbreaking = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, stack);
        return armor.getDefense() + armor.getToughness() * 0.5f
                + protection * 0.8f + (unbreaking > 0 ? 0.1f : 0.0f);
    }

    private void continuePendingSwap(LocalPlayer player, InventoryMenu menu, long now) {
        if (pendingStep == 0) {
            click(player, menu, pendingSourceSlot);
            pendingStep = 1;
        } else if (pendingStep == 1) {
            click(player, menu, pendingArmorSlot);
            if (menu.getCarried().isEmpty()) {
                clearPendingSwap();
            } else {
                pendingStep = 2;
            }
        } else {
            click(player, menu, pendingSourceSlot);
            clearPendingSwap();
        }
        nextClickMs = now + delayMs.getInt();
    }

    private void click(LocalPlayer player, InventoryMenu menu, int slot) {
        MC.gameMode.handleInventoryMouseClick(
                menu.containerId, slot, 0, ClickType.PICKUP, player
        );
    }

    private void clearPendingSwap() {
        pendingSourceSlot = -1;
        pendingArmorSlot = -1;
        pendingStep = 0;
    }

    @Override
    protected void onDisable() {
        returnCursorStack();
        clearPendingSwap();
        nextClickMs = 0L;
    }

    @Override
    public void onLevelReset() {
        returnCursorStack();
        clearPendingSwap();
        nextClickMs = 0L;
    }

    private void returnCursorStack() {
        if (pendingStep > 0 && MC.player != null && MC.gameMode != null
                && MC.player.containerMenu == MC.player.inventoryMenu
                && pendingSourceSlot >= 0
                && !MC.player.inventoryMenu.getCarried().isEmpty()) {
            click(MC.player, MC.player.inventoryMenu, pendingSourceSlot);
        }
    }
}
