package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.access.MixinAccessors;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.misc.FastPlace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Timer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin implements MixinAccessors.MinecraftTimerAccess {
    @Shadow
    private int rightClickDelay;

    @Shadow
    @Final
    private Timer timer;

    @Inject(method = "startUseItem()V", at = @At("RETURN"))
    private void apochacks$fastPlace(CallbackInfo ci) {
        FastPlace fastPlace = ModuleManager.getInstance().getModule(FastPlace.class);
        if (fastPlace != null && fastPlace.shouldReduceDelay()
                && rightClickDelay > fastPlace.delayTicks.getInt()) {
            rightClickDelay = fastPlace.delayTicks.getInt();
        }
    }

    @Override
    @Unique
    public Timer apochacks$getTimer() {
        return timer;
    }
}
