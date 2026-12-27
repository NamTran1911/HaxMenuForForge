package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.render.FreeLook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Redirect(
            method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;setRotation(FF)V"
            )
    )
    private void apochacks$freeLookRotation(Camera camera, float yaw, float pitch,
                                            BlockGetter level, Entity entity,
                                            boolean detached, boolean mirrored, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        FreeLook freeLook = ModuleManager.getInstance().getModule(FreeLook.class);
        if (entity == mc.player && freeLook != null && freeLook.canOverrideCamera()) {
            float freeYaw = freeLook.getFreeYaw();
            float freePitch = freeLook.getFreePitch();
            if (mirrored) {
                freeYaw += 180.0f;
                freePitch = -freePitch;
            }
            setRotation(freeYaw, freePitch);
            return;
        }
        setRotation(yaw, pitch);
    }
}
