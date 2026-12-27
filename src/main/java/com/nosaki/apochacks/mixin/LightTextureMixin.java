package com.nosaki.apochacks.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.render.Fullbright;
import com.nosaki.apochacks.modules.render.NoBlinds;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Neutralizes Darkness light-scale dimming (NoBlinds) and overrides the 16x16 lightmap
 * neutrally for Fullbright Gamma mode without modifying options.gamma on disk.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    @Shadow
    @Final
    private NativeImage lightPixels;

    @Shadow
    @Final
    private DynamicTexture lightTexture;

    @Shadow
    private boolean updateLightTexture;

    @Unique
    private boolean apochacks$vanillaUpdated;

    @Unique
    private boolean apochacks$gammaApplied;

    @Inject(method = "calculateDarknessScale", at = @At("HEAD"), cancellable = true)
    private void apochacks$clearDarknessScale(LivingEntity entity, float factor, float partialTick,
                                              CallbackInfoReturnable<Float> cir) {
        NoBlinds nb = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (nb != null && nb.isEnabled() && nb.clearBlindnessFog.get()) {
            cir.setReturnValue(0.0f);
        }
    }

    @Inject(method = "updateLightTexture", at = @At("HEAD"))
    private void apochacks$captureVanillaUpdate(float partialTick, CallbackInfo ci) {
        apochacks$vanillaUpdated = updateLightTexture;
    }

    @Inject(method = "updateLightTexture", at = @At("TAIL"))
    private void apochacks$applyGammaFullbright(float partialTick, CallbackInfo ci) {
        Fullbright fb = ModuleManager.getInstance().getModule(Fullbright.class);
        if (fb == null || !fb.isGammaMode()) {
            if (apochacks$gammaApplied) {
                updateLightTexture = true;
                apochacks$gammaApplied = false;
            }
            return;
        }

        if (apochacks$vanillaUpdated || !apochacks$gammaApplied) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    this.lightPixels.setPixelRGBA(x, y, 0xFFFFFFFF);
                }
            }
            this.lightTexture.upload();
            apochacks$gammaApplied = true;
        }
    }
}
