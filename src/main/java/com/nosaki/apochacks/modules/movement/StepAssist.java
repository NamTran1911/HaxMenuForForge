package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.common.ForgeMod;

import java.util.UUID;

/**
 * Increases step-up height cleanly using ForgeMod.STEP_HEIGHT_ADDITION attribute modifier
 * so it restores vanilla step height cleanly on disable or panic.
 */
public class StepAssist extends Module {
    private static final UUID MOD_UUID = UUID.fromString("9e7d1a4c-64f2-4a91-b2c8-3d6f5c01a8b2");

    public final NumberSetting height = addSetting(new NumberSetting(
            "Step Height", "Maximum block height to step up automatically", 1.1, 1.0, 2.5, 0.1, "m"
    ));

    public StepAssist() {
        super("StepAssist", "Automatically steps up full blocks and ledges", Category.MOVEMENT);
    }

    @Override
    public String getHudSuffix() {
        return height.formatValue();
    }

    @Override
    protected void onDisable() {
        removeModifier();
    }

    @Override
    public void onPanic() {
        removeModifier();
        super.onPanic();
    }

    @Override
    public void onLevelReset() {
        removeModifier();
    }

    @Override
    public void onClientTick() {
        if (!inGame()) {
            return;
        }
        AttributeInstance attr = MC.player.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
        if (attr == null) {
            return;
        }
        double bonus = Math.max(0.0, height.get() - 0.6);
        AttributeModifier existing = attr.getModifier(MOD_UUID);
        if (existing == null || Math.abs(existing.getAmount() - bonus) > 0.01) {
            attr.removeModifier(MOD_UUID);
            attr.addTransientModifier(new AttributeModifier(MOD_UUID, "apochacks_step", bonus, AttributeModifier.Operation.ADDITION));
        }
    }

    private void removeModifier() {
        if (MC.player == null) {
            return;
        }
        AttributeInstance attr = MC.player.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
        if (attr != null) {
            attr.removeModifier(MOD_UUID);
        }
    }
}
