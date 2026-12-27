package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.access.MixinAccessors;
import com.nosaki.apochacks.modules.misc.Timer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.Timer.class)
public abstract class TimerMixin implements MixinAccessors.TimerSpeedAccess {
    @Shadow
    @Final
    @Mutable
    private float msPerTick;

    @Inject(method = "advanceTime(J)I", at = @At("HEAD"))
    private void apochacks$applyTickSpeed(long now, CallbackInfoReturnable<Integer> cir) {
        msPerTick = Timer.getEffectiveMsPerTick();
    }

    @Override
    @Unique
    public void apochacks$setMsPerTick(float msPerTick) {
        if (!Float.isFinite(msPerTick)) {
            msPerTick = 50.0f;
        }
        this.msPerTick = Math.max(20.0f, Math.min(200.0f, msPerTick));
    }
}
