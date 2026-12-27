package com.nosaki.apochacks.access;

import net.minecraft.client.Timer;

public final class MixinAccessors {
    private MixinAccessors() {
    }

    public interface MinecraftTimerAccess {
        Timer apochacks$getTimer();
    }

    public interface TimerSpeedAccess {
        void apochacks$setMsPerTick(float msPerTick);
    }
}
