package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.StringListSetting;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.EntityHitResult;

import java.util.List;

public class TriggerBot extends Module {
    public final BoolSetting cooldownSync = addSetting(new BoolSetting(
            "Cooldown Sync", "Wait for attack strength to exceed 0.9", true
    ));
    public final BoolSetting critOnly = addSetting(new BoolSetting(
            "Crit Only", "Attack only while falling for a critical hit", false
    ));
    public final BoolSetting swingHand = addSetting(new BoolSetting(
            "Swing Hand", "Swing the main hand after attacking", true
    ));
    public final BoolSetting onlyWeapon = addSetting(new BoolSetting(
            "Only Weapon", "Require a sword, axe, or trident", false
    ));
    public final BoolSetting pauseOnRanged = addSetting(new BoolSetting(
            "Pause On Ranged", "Pause with ranged weapons or blacklisted mod items", true
    ));
    public final StringListSetting rangedBlacklist = addSetting(new StringListSetting(
            "Ranged Mods", "Mod namespaces treated as ranged weapons", List.of("tacz")
    ));

    public TriggerBot() {
        super("TriggerBot", "Attacks hostile entities under the crosshair", Category.COMBAT);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.screen != null || MC.gameMode == null) {
            return;
        }
        var player = MC.player;
        if (player.isUsingItem() || player.isBlocking()) {
            return;
        }

        HostileKillAura aura = ModuleManager.getInstance().getModule(HostileKillAura.class);
        if (aura != null && aura.isEnabled() && aura.getCurrentTarget() != null) {
            return;
        }

        ItemStack held = player.getMainHandItem();
        Item item = held.getItem();
        if (pauseOnRanged.get() && isRangedItem(item)) {
            return;
        }
        if (onlyWeapon.get() && !(item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem)) {
            return;
        }

        if (!(MC.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity living)
                || !living.isAlive() || living.isRemoved()
                || !EntityClassifier.getInstance().isHostile(living)) {
            return;
        }
        if (cooldownSync.get() && player.getAttackStrengthScale(0.5F) <= 0.9F) {
            return;
        }
        if (critOnly.get() && !(player.fallDistance > 0.0F && !player.onGround()
                && !player.onClimbable() && !player.isInWater())) {
            return;
        }

        MC.gameMode.attack(player, living);
        if (swingHand.get()) {
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private boolean isRangedItem(Item item) {
        if (item instanceof ProjectileWeaponItem || item instanceof TridentItem) {
            return true;
        }
        var id = BuiltInRegistries.ITEM.getKey(item);
        return id != null && rangedBlacklist.contains(id.getNamespace());
    }
}
