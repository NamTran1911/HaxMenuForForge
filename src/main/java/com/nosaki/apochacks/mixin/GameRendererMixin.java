package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.render.NoBlinds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses Nausea confusion screen warp and smoothly scales hurt-camera tilt
 * via the 14.0D amplitude constant without mutating options.damageTiltStrength.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
    private void apochacks$skipConfusionOverlay(GuiGraphics graphics, float intensity, CallbackInfo ci) {
        NoBlinds nb = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (nb != null && nb.isEnabled() && nb.clearNausea.get()) {
            ci.cancel();
        }
    }

    @ModifyConstant(method = "bobHurt", constant = @Constant(doubleValue = 14.0D))
    private double apochacks$scaleHurtCam(double original) {
        NoBlinds nb = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (nb == null || !nb.isEnabled() || !nb.reduceHurtCam.get()) {
            return original;
        }
        return original * nb.hurtCamScale.get();
    }
}
