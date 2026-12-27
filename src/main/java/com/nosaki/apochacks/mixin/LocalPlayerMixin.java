package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.combat.HostileKillAura;
import com.nosaki.apochacks.modules.movement.NoFall;
import com.nosaki.apochacks.modules.movement.NoSlow;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks LocalPlayer movement slowdown, NoFall packet flags, and HostileKillAura packet aim.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Unique
    private boolean apochacks$spoofing = false;
    @Unique
    private float apochacks$savedYaw;
    @Unique
    private float apochacks$savedPitch;
    @Unique
    private boolean apochacks$spoofNoFallGround;

    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void apochacks$applyPacketRotation(CallbackInfo ci) {
        apochacks$spoofing = false;
        apochacks$spoofNoFallGround = false;
        LocalPlayer self = (LocalPlayer) (Object) this;
        NoFall noFall = ModuleManager.getInstance().getModule(NoFall.class);
        if (noFall != null && noFall.isEnabled()
                && !self.isFallFlying() && !self.getAbilities().flying
                && !self.isInWater() && !self.isInLava() && !self.onClimbable()
                && self.fallDistance > noFall.minFallDistance.getFloat()) {
            apochacks$spoofNoFallGround = true;
        }

        HostileKillAura aura = ModuleManager.getInstance().getModule(HostileKillAura.class);
        if (aura == null || !aura.hasPacketRotation()) {
            return;
        }
        apochacks$savedYaw = self.getYRot();
        apochacks$savedPitch = self.getXRot();
        self.setYRot(aura.getPacketYaw());
        self.setXRot(aura.getPacketPitch());
        apochacks$spoofing = true;
    }

    @Inject(method = "sendPosition", at = @At("RETURN"))
    private void apochacks$restorePacketRotation(CallbackInfo ci) {
        if (!apochacks$spoofing) {
            apochacks$spoofNoFallGround = false;
            return;
        }
        apochacks$spoofing = false;
        apochacks$spoofNoFallGround = false;
        LocalPlayer self = (LocalPlayer) (Object) this;
        self.setYRot(apochacks$savedYaw);
        self.setXRot(apochacks$savedPitch);
    }

    @Redirect(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z",
                    ordinal = 0
            )
    )
    private boolean apochacks$removeItemUseSlowdown(LocalPlayer player) {
        NoSlow noSlow = ModuleManager.getInstance().getModule(NoSlow.class);
        return noSlow != null && noSlow.isEnabled() && noSlow.shouldSuppressItemSlowdown(player)
                ? false : player.isUsingItem();
    }

    @Unique
    private boolean apochacks$packetGround(LocalPlayer player) {
        return apochacks$spoofNoFallGround || player.onGround();
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z", ordinal = 0))
    private boolean apochacks$spoofNoFallGround0(LocalPlayer player) {
        return apochacks$packetGround(player);
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z", ordinal = 1))
    private boolean apochacks$spoofNoFallGround1(LocalPlayer player) {
        return apochacks$packetGround(player);
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z", ordinal = 2))
    private boolean apochacks$spoofNoFallGround2(LocalPlayer player) {
        return apochacks$packetGround(player);
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z", ordinal = 3))
    private boolean apochacks$spoofNoFallGround3(LocalPlayer player) {
        return apochacks$packetGround(player);
    }

    @Redirect(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z", ordinal = 5))
    private boolean apochacks$spoofNoFallGround5(LocalPlayer player) {
        return apochacks$packetGround(player);
    }
}
