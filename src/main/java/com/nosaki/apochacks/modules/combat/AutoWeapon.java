package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Automatically selects the highest-damage melee weapon in the hotbar
 * when targeting a hostile mob (ignores bows/crossbows/guns).
 */
public class AutoWeapon extends Module {
    public final BoolSetting swordsOnly = addSetting(new BoolSetting(
            "Swords & Axes Only", "Only switch to SwordItem or AxeItem", false
    ));

    public AutoWeapon() {
        super("AutoWeapon", "Equips the highest damage melee weapon on hostiles", Category.COMBAT);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.screen != null) {
            return;
        }
        if (MC.hitResult instanceof EntityHitResult ehr && EntityClassifier.getInstance().isHostile(ehr.getEntity())) {
            equipBestMelee(MC.player);
        }
    }

    public void equipBestMelee(LocalPlayer player) {
        int bestSlot = player.getInventory().selected;
        double bestDmg = scoreWeapon(player.getInventory().getItem(bestSlot));

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty() || stack.getItem() instanceof ProjectileWeaponItem) {
                continue;
            }
            if (swordsOnly.get() && !(stack.getItem() instanceof SwordItem) && !(stack.getItem() instanceof AxeItem)) {
                continue;
            }
            double score = scoreWeapon(stack);
            if (score > bestDmg + 0.01) {
                bestDmg = score;
                bestSlot = slot;
            }
        }
        if (bestSlot != player.getInventory().selected) {
            player.getInventory().selected = bestSlot;
        }
    }

    private double scoreWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return 1.0;
        }
        double dmg = 1.0;
        for (AttributeModifier mod : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE)) {
            dmg += mod.getAmount();
        }
        if (stack.getItem() instanceof SwordItem) {
            dmg += 0.25; // slight tie-breaker for faster sweep cooldown
        }
        return dmg;
    }
}
