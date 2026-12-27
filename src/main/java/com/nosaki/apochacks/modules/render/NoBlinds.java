package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;

/**
 * Multi-layer Blindness / Darkness / Nausea / Hurt-Cam / Fire overlay neutralizer.
 * Works cleanly with Forge events, narrow Mixins, and optional Oculus uniform zeroing
 * without globally hijacking LivingEntity.hasEffect.
 */
public class NoBlinds extends Module {
    public final BoolSetting clearBlindnessFog = addSetting(new BoolSetting(
            "No Blindness/Dark", "Remove Blindness and Darkness fog + shader uniforms", true
    ));
    public final BoolSetting clearNausea = addSetting(new BoolSetting(
            "No Nausea", "Suppress Nausea screen warping overlay", true
    ));
    public final BoolSetting reduceHurtCam = addSetting(new BoolSetting(
            "Reduce HurtCam", "Reduce screen shake when taking damage", true
    ));
    public final NumberSetting hurtCamScale = addSetting(new NumberSetting(
            "HurtCam Scale", "Multiplier for hurt camera bob", 0.15, 0.0, 1.0, 0.05
    ));
    public final BoolSetting clearBlockOverlays = addSetting(new BoolSetting(
            "No Water/Block Overlay", "Hide underwater and inside-block suffocation overlays", true
    ));
    public final BoolSetting lowerFire = addSetting(new BoolSetting(
            "Lower Fire", "Drop first-person fire overlay lower on screen", true
    ));
    public final NumberSetting fireOffset = addSetting(new NumberSetting(
            "Fire Offset", "Vertical downward shift for fire overlay", 0.35, 0.1, 0.65, 0.05
    ));

    public NoBlinds() {
        super("NoBlinds", "Clears blindness, darkness, nausea, hurt-cam, and fire overlays (shader-safe)", Category.RENDER);
        setEnabled(true, false);
    }

    @Override
    public boolean isShowInArrayList() {
        return true;
    }
}
