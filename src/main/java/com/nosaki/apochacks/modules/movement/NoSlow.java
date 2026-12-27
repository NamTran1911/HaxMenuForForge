package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.modules.combat.HostileKillAura;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public class NoSlow extends Module {
    public final BoolSetting items = addSetting(new BoolSetting(
            "Items", "Remove use slowdown from food, bows, and shields", true
    ));
    public final BoolSetting webs = addSetting(new BoolSetting(
            "Webs", "Cobweb hook skipped because LocalPlayer inherits makeStuckInBlock from Player", true
    ));
    public final BoolSetting ignoreRangedMods = addSetting(new BoolSetting(
            "Ignore Ranged Mods", "Preserve aiming slowdown for ranged mod items", true
    ));

    public NoSlow() {
        super("NoSlow", "Reduces item-use movement slowdown", Category.MOVEMENT);
    }

    public boolean shouldSuppressItemSlowdown(LocalPlayer player) {
        if (!items.get()) {
            return false;
        }
        if (!ignoreRangedMods.get()) {
            return true;
        }

        ItemStack usingItem = player.getUseItem();
        if (usingItem.isEmpty()) {
            return true;
        }
        var id = BuiltInRegistries.ITEM.getKey(usingItem.getItem());
        if (id == null) {
            return true;
        }
        HostileKillAura aura = ModuleManager.getInstance().getModule(HostileKillAura.class);
        return aura != null
                ? !aura.rangedModBlacklist.contains(id.getNamespace())
                : !"tacz".equals(id.getNamespace());
    }
}
