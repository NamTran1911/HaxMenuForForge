package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.render.FreeLook;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void apochacks$turnFreeLook(double yawDelta, double pitchDelta, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if ((Object) this != mc.player) {
            return;
        }

        FreeLook freeLook = ModuleManager.getInstance().getModule(FreeLook.class);
        if (freeLook != null && freeLook.canOverrideCamera()) {
            freeLook.turnFreeLook(yawDelta, pitchDelta);
            ci.cancel();
        }
    }
}
