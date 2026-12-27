package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;

public class FreeLook extends Module {
    public final BoolSetting invertPitch = addSetting(new BoolSetting(
            "Invert Pitch", "Invert vertical free-look mouse movement", false
    ));
    public final BoolSetting autoResetOnDisable = addSetting(new BoolSetting(
            "Auto Reset On Disable", "Discard the free-look rotation when disabled", true
    ));

    private float freeYaw;
    private float freePitch;
    private boolean initialized;

    public FreeLook() {
        super("FreeLook", "Orbit camera freely without turning player (separate from Freecam)", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        initializeFromPlayer();
    }

    @Override
    protected void onDisable() {
        if (autoResetOnDisable.get() && MC.player != null) {
            freeYaw = MC.player.getYRot();
            freePitch = MC.player.getXRot();
        }
        initialized = false;
    }

    @Override
    public void onClientTick() {
        if (!initialized && inGame()) {
            initializeFromPlayer();
        }
    }

    @Override
    public void onLevelReset() {
        if (autoResetOnDisable.get() && MC.player != null) {
            freeYaw = MC.player.getYRot();
            freePitch = MC.player.getXRot();
        }
        initialized = false;
    }

    public boolean canOverrideCamera() {
        return isEnabled() && initialized && inGame() && MC.screen == null
                && MC.getCameraEntity() == MC.player;
    }

    public float getFreeYaw() {
        return freeYaw;
    }

    public float getFreePitch() {
        return freePitch;
    }

    public void turnFreeLook(double yawDelta, double pitchDelta) {
        if (!canOverrideCamera()) {
            return;
        }
        freeYaw += (float) (yawDelta * 0.15);
        float pitchSign = invertPitch.get() ? -1.0f : 1.0f;
        freePitch += (float) (pitchDelta * 0.15) * pitchSign;
        freePitch = Math.max(-90.0f, Math.min(90.0f, freePitch));
    }

    private void initializeFromPlayer() {
        if (!inGame()) {
            initialized = false;
            return;
        }
        freeYaw = MC.player.getYRot();
        freePitch = MC.player.getXRot();
        initialized = true;
    }
}
