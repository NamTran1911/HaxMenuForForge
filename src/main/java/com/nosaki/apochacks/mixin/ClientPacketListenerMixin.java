package com.nosaki.apochacks.mixin;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.combat.Velocity;
import com.nosaki.apochacks.modules.movement.Blink;
import com.nosaki.apochacks.modules.render.OreESP;
import com.nosaki.apochacks.util.OreScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies local Velocity handling while keeping OreScanner synchronized with block updates,
 * section updates, chunk loads, and explosions.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Shadow
    private ClientLevel level;

    @Unique
    private Vec3 apochacks$preExplosionVelocity;

    @Inject(method = "handleSetEntityMotion", at = @At("HEAD"), cancellable = true)
    private void apochacks$scaleEntityMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            return;
        }

        Velocity velocity = ModuleManager.getInstance().getModule(Velocity.class);
        if (velocity == null || !velocity.isEnabled() || mc.player == null
                || packet.getId() != mc.player.getId()) {
            return;
        }

        double horizontal = velocity.horizontal.get() / 100.0;
        double vertical = velocity.vertical.get() / 100.0;
        if (horizontal <= 0.001 && vertical <= 0.001) {
            ci.cancel();
            return;
        }

        Vec3 current = mc.player.getDeltaMovement();
        mc.player.setDeltaMovement(
                current.x + (packet.getXa() / 8000.0 - current.x) * horizontal,
                current.y + (packet.getYa() / 8000.0 - current.y) * vertical,
                current.z + (packet.getZa() / 8000.0 - current.z) * horizontal
        );
        ci.cancel();
    }

    @Inject(method = "handleExplosion", at = @At("HEAD"))
    private void apochacks$snapshotExplosionVelocity(ClientboundExplodePacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            return;
        }

        apochacks$preExplosionVelocity = mc.player == null ? null : mc.player.getDeltaMovement();
    }

    @Inject(method = "handleExplosion", at = @At("TAIL"))
    private void apochacks$scaleExplosionVelocity(ClientboundExplodePacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            apochacks$preExplosionVelocity = null;
            return;
        }

        Vec3 before = apochacks$preExplosionVelocity;
        apochacks$preExplosionVelocity = null;
        if (before == null) {
            return;
        }

        Velocity velocity = ModuleManager.getInstance().getModule(Velocity.class);
        if (mc.player == null || velocity == null || !velocity.isEnabled() || !velocity.explosions.get()) {
            return;
        }

        double horizontal = velocity.horizontal.get() / 100.0;
        double vertical = velocity.vertical.get() / 100.0;
        Vec3 current = mc.player.getDeltaMovement();
        Vec3 delta = current.subtract(before);
        mc.player.setDeltaMovement(
                before.x + delta.x * horizontal,
                before.y + delta.y * vertical,
                before.z + delta.z * horizontal
        );
    }

    @Inject(method = "handleBlockUpdate", at = @At("TAIL"))
    private void apochacks$onBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (this.level != null && ModuleManager.getInstance().isEnabled(OreESP.class)) {
            OreScanner.getInstance().onBlockUpdated(this.level, packet.getPos(), packet.getBlockState());
        }
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"))
    private void apochacks$onSectionBlocksUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (this.level != null && ModuleManager.getInstance().isEnabled(OreESP.class)) {
            packet.runUpdates((pos, state) -> OreScanner.getInstance().onBlockUpdated(this.level, pos, state));
        }
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
    private void apochacks$onChunkWithLight(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (this.level != null && ModuleManager.getInstance().isEnabled(OreESP.class)) {
            OreScanner.getInstance().enqueueChunk(new ChunkPos(packet.getX(), packet.getZ()));
        }
    }

    @Inject(method = "handleExplosion", at = @At("TAIL"))
    private void apochacks$onExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
        if (this.level != null && ModuleManager.getInstance().isEnabled(OreESP.class)) {
            OreScanner.getInstance().onExplosion(this.level, packet.getToBlow());
        }
    }

    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void apochacks$queueBlinkMovement(Packet<?> packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || !(packet instanceof ServerboundMovePlayerPacket move)) {
            return;
        }

        Blink blink = ModuleManager.getInstance().getModule(Blink.class);
        if (blink != null && blink.isEnabled() && !blink.isFlushing()
                && blink.queueMovementPacket(move)) {
            ci.cancel();
        }
    }
}
