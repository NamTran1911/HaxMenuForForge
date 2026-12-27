package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.render.NoBlinds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Narrow Mixin targeting only BlindnessFogFunction and DarknessFogFunction
 * without globally hijacking LivingEntity.hasEffect (which would break sprint/gameplay prediction).
 */
@Mixin(targets = {
        "net.minecraft.client.renderer.FogRenderer$BlindnessFogFunction",
        "net.minecraft.client.renderer.FogRenderer$DarknessFogFunction"
})
public abstract class FogRendererMixin {
    @Inject(method = "setupFog", at = @At("HEAD"), cancellable = true)
    private void apochacks$skipBlindnessOrDarknessFog(@Coerce Object fogData,
                                                      LivingEntity entity,
                                                      MobEffectInstance effect,
                                                      float farPlaneDistance,
                                                      float partialTick,
                                                      CallbackInfo ci) {
        NoBlinds nb = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (nb != null && nb.isEnabled() && nb.clearBlindnessFog.get()) {
            ci.cancel();
        }
    }
}
