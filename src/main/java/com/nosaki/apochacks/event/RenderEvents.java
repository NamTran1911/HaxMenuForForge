package com.nosaki.apochacks.event;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nosaki.apochacks.ApocHacks;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.misc.HudOverlay;
import com.nosaki.apochacks.modules.render.ItemESP;
import com.nosaki.apochacks.modules.render.NoBlinds;
import com.nosaki.apochacks.render.HudRenderer;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Registers shader-safe dedicated IGuiOverlay layers:
 * - apochacks:esp_layer (below all vanilla overlays; immune to crosshair cancellation by TacZ)
 * - apochacks:hud_layer (above hotbar, below chat)
 *
 * Matrix capture uses RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS because it holds
 * the clean world-space PoseStack and projection matrix prior to hand/GUI rendering and
 * post-processing resets (including Oculus shaders).
 */
@OnlyIn(Dist.CLIENT)
public class RenderEvents {

    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll("esp_layer", RenderEvents::renderEspLayer);
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "hud_layer", RenderEvents::renderHudLayer);
        ApocHacks.LOGGER.info("Registered dedicated ApocHacks overlays (esp_layer, hud_layer).");
    }

    private static void renderEspLayer(ForgeGui gui, GuiGraphics g, float partialTick, int screenW, int screenH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        ModuleManager mm = ModuleManager.getInstance();
        if (mm.isSoftHidden() || !ProjectionUtil.isValid()) {
            return;
        }

        RenderBatch2D batch = RenderBatch2D.getInstance();
        ItemESP itemEsp = mm.getModule(ItemESP.class);
        try {
            batch.begin(g.pose().last().pose());
            try {
                mm.dispatchESP(batch, partialTick, screenW, screenH);
            } finally {
                batch.end();
            }

            // Crisp outlined entity names / mod badges in a separate text pass
            mm.dispatchESPLabels(g, partialTick, screenW, screenH);
        } finally {
            if (itemEsp != null) {
                itemEsp.clearRenderReferences();
            }
        }
    }

    private static void renderHudLayer(ForgeGui gui, GuiGraphics g, float partialTick, int screenW, int screenH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.isSoftHidden()) {
            mm.dispatchHUD(g, partialTick, screenW, screenH);
        } else {
            HudOverlay hudOverlay = mm.getModule(HudOverlay.class);
            if (hudOverlay != null && hudOverlay.isEnabled()) {
                hudOverlay.onRenderHUD(g, partialTick, screenW, screenH);
            }
        }

        // Always render brief status toast (e.g., F8/F10/Profile switch) cleanly
        String toast = mm.getActiveToast();
        if (!toast.isEmpty()) {
            HudRenderer.drawToast(g, screenW, screenH, toast, mm.getToastAlpha());
        }
    }

    @SubscribeEvent
    public void onRenderLevelStage(RenderLevelStageEvent event) {
        // AFTER_TRANSLUCENT_BLOCKS provides the clean world-space PoseStack & projection matrix
        // before any post-level hand/GUI modifications or Oculus post-processing resets.
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            ProjectionUtil.capture(
                    event.getPoseStack().last().pose(),
                    event.getProjectionMatrix(),
                    event.getCamera()
            );
        }
    }

    @SubscribeEvent
    public void onRenderFog(ViewportEvent.RenderFog event) {
        NoBlinds noBlinds = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (noBlinds == null || !noBlinds.isEnabled() || !noBlinds.clearBlindnessFog.get()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)) {
            float farPlane = Math.max(96.0f, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0f);
            event.setNearPlaneDistance(farPlane * 0.75f);
            event.setFarPlaneDistance(farPlane);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onBlockScreenEffect(RenderBlockScreenEffectEvent event) {
        NoBlinds noBlinds = ModuleManager.getInstance().getModule(NoBlinds.class);
        if (noBlinds == null || !noBlinds.isEnabled()) {
            return;
        }
        switch (event.getOverlayType()) {
            case BLOCK, WATER -> {
                if (noBlinds.clearBlockOverlays.get()) {
                    event.setCanceled(true);
                }
            }
            case FIRE -> {
                if (noBlinds.lowerFire.get()) {
                    PoseStack stack = event.getPoseStack();
                    stack.translate(0.0, -noBlinds.fireOffset.get(), 0.0);
                }
            }
        }
    }
}
