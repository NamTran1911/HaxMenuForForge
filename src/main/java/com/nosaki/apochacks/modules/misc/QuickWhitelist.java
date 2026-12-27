package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.core.settings.StringListSetting;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.world.phys.EntityHitResult;

import java.util.List;

/**
 * 1-key action module to add/remove the crosshair entity from the hostile whitelist,
 * and houses shared EntityClassifier settings inside the ClickGUI.
 */
public class QuickWhitelist extends Module {
    public final BoolSetting protectAllies = addSetting(new BoolSetting(
            "Protect Allies", "Exclude villagers, golems, and tamed pets/horses", true
    ).onChange(v -> EntityClassifier.getInstance().setProtectAllies(v)));

    public final ModeSetting neutralMode = addSetting(new ModeSetting(
            "Neutral Mobs", "How to classify neutral mobs like wolves/endermen/piglins",
            "ONLY_IF_ANGRY", "IGNORE", "ONLY_IF_ANGRY", "ATTACK_ALL"
    ).onChange(v -> EntityClassifier.getInstance().setNeutralModeByName(v)));

    public final StringListSetting customWhitelist = addSetting(new StringListSetting(
            "Hostile Whitelist", "IDs or mod namespaces forced hostile", List.of()
    ).onChange(v -> EntityClassifier.getInstance().getWhitelist().setValue(v)));

    public final StringListSetting customBlacklist = addSetting(new StringListSetting(
            "Hostile Blacklist", "IDs or mod namespaces always ignored", List.of()
    ).onChange(v -> EntityClassifier.getInstance().getBlacklist().setValue(v)));

    public QuickWhitelist() {
        super("QuickWhitelist", "Bind to toggle crosshair entity in hostile whitelist + ally rules", Category.MISC);
        setHoldOnly(true);
    }

    @Override
    public boolean isShowInArrayList() {
        return false;
    }

    @Override
    public void onBindPressed() {
        if (!inGame()) {
            return;
        }
        if (MC.hitResult instanceof EntityHitResult ehr) {
            EntityClassifier.getInstance().toggleEntityWhitelist(ehr.getEntity());
            customWhitelist.setValue(EntityClassifier.getInstance().getWhitelist().getValue());
            customBlacklist.setValue(EntityClassifier.getInstance().getBlacklist().getValue());
        } else {
            ModuleManager.getInstance().showToast("Aim at an entity to toggle whitelist");
        }
    }

    @Override
    protected void onEnable() {
        // One-shot trigger behavior when clicked in GUI
        onBindPressed();
        setEnabled(false, false);
    }
}
