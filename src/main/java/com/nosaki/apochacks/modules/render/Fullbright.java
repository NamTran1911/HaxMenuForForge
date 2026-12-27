package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.ModeSetting;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Shader-compatible Fullbright.
 * - Gamma mode overrides the lightmap curve neutrally inside LightTextureMixin (never touches options.gamma file)
 * - NightVision mode applies a synthetic client-side MobEffectInstance for strict PBR shaders
 */
public class Fullbright extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Gamma overrides lightmap; NightVision works with strict PBR shaders",
            "Gamma", "Gamma", "NightVision"
    ).onChange(v -> {
        if (!v.equalsIgnoreCase("NightVision")) {
            clearSyntheticNightVision();
        }
    }));

    private boolean appliedNightVision = false;

    public Fullbright() {
        super("Fullbright", "Brightens dark caves cleanly across vanilla and PBR shaders", Category.RENDER);
    }

    @Override
    public String getHudSuffix() {
        return mode.get();
    }

    public boolean isGammaMode() {
        return isEnabled() && mode.is("Gamma");
    }

    @Override
    protected void onDisable() {
        clearSyntheticNightVision();
    }

    @Override
    public void onPanic() {
        clearSyntheticNightVision();
        super.onPanic();
    }

    @Override
    public void onLevelReset() {
        appliedNightVision = false;
    }

    @Override
    public void onClientTick() {
        if (!inGame()) {
            return;
        }
        if (mode.is("NightVision")) {
            MobEffectInstance current = MC.player.getEffect(MobEffects.NIGHT_VISION);
            if (current == null || current.getDuration() < 260) {
                MC.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
                appliedNightVision = true;
            }
        } else {
            clearSyntheticNightVision();
        }
    }

    private void clearSyntheticNightVision() {
        if (appliedNightVision && MC.player != null) {
            MC.player.removeEffect(MobEffects.NIGHT_VISION);
        }
        appliedNightVision = false;
    }
}
