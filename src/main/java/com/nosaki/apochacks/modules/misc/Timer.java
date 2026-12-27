package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.access.MixinAccessors;
import net.minecraft.client.Minecraft;

public class Timer extends Module {
    private static final float NORMAL_MS_PER_TICK = 50.0f;

    public final NumberSetting speed = addSetting(new NumberSetting(
            "Speed", "Client tick speed multiplier", 1.0, 0.25, 2.5, 0.05, "x"
    ));

    public Timer() {
        super("Timer", "Adjusts client tick speed (slow-mo / fast-forward)", Category.MISC);
    }

    public static float getEffectiveMsPerTick() {
        Timer module = ModuleManager.getInstance().getModule(Timer.class);
        if (module == null || !module.isEnabled()) {
            return NORMAL_MS_PER_TICK;
        }
        float multiplier = module.speed.getFloat();
        if (!Float.isFinite(multiplier)) {
            multiplier = 1.0f;
        }
        multiplier = Math.max(0.25f, Math.min(2.5f, multiplier));
        return NORMAL_MS_PER_TICK / multiplier;
    }

    @Override
    protected void onEnable() {
        applyMsPerTick(getEffectiveMsPerTick());
    }

    @Override
    protected void onDisable() {
        applyMsPerTick(NORMAL_MS_PER_TICK);
    }

    @Override
    public void onLevelReset() {
        if (isEnabled()) {
            setEnabled(false);
        } else {
            applyMsPerTick(NORMAL_MS_PER_TICK);
        }
    }

    private static void applyMsPerTick(float msPerTick) {
        Minecraft mc = Minecraft.getInstance();
        MixinAccessors.MinecraftTimerAccess minecraftAccess =
                (MixinAccessors.MinecraftTimerAccess) (Object) mc;
        net.minecraft.client.Timer gameTimer = minecraftAccess.apochacks$getTimer();
        MixinAccessors.TimerSpeedAccess timerAccess = (MixinAccessors.TimerSpeedAccess) (Object) gameTimer;
        timerAccess.apochacks$setMsPerTick(msPerTick);
    }
}
