package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.render.NoBlinds;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional Iris/Oculus 1.7.x+ (net.irisshaders.iris) uniform guard.
 * Zeroes out blindness & darknessFactor shader uniforms when NoBlinds is enabled.
 * Guarded by ApocMixinPlugin; cleanly skipped when Oculus is absent.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class OculusModernUniformsMixin {
    @Dynamic
    @Inject(method = "getBlindness()F", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void apochacks$zeroBlindness(CallbackInfoReturnable<Float> cir) {
        NoBlinds nb = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (nb != null && nb.isEnabled() && nb.clearBlindnessFog.get()) {
            cir.setReturnValue(0.0f);
        }
    }

    @Dynamic
    @Inject(method = "getDarknessFactor()F", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void apochacks$zeroDarknessFactor(CallbackInfoReturnable<Float> cir) {
        NoBlinds nb = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (nb != null && nb.isEnabled() && nb.clearBlindnessFog.get()) {
            cir.setReturnValue(0.0f);
        }
    }
}
