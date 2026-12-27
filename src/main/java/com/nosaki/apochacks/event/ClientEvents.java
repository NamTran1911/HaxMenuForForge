package com.nosaki.apochacks.event;

import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.modules.movement.Blink;
import com.nosaki.apochacks.modules.render.OreESP;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.util.OreColorMap;
import com.nosaki.apochacks.util.OreScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.lwjgl.glfw.GLFW;

@OnlyIn(Dist.CLIENT)
public class ClientEvents {
    private ClientLevel lastLevel = null;
    private int oreEvictionTicks = 0;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();

        // Dimension/level swap detection via reference equality
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            ProjectionUtil.invalidate();
            OreScanner.getInstance().clearAll();
            ModuleManager.getInstance().onLevelReset();
            oreEvictionTicks = 0;
            if (mc.level != null) {
                OreScanner.getInstance().onWorldEntered();
                if (ModuleManager.getInstance().isEnabled(OreESP.class)) {
                    OreScanner.getInstance().rescanLoadedChunks();
                }
            }
        }

        ConfigManager.getInstance().tick();

        boolean oreEspOn = ModuleManager.getInstance().isEnabled(OreESP.class);
        if (!oreEspOn) {
            OreScanner.getInstance().clearAll();
            oreEvictionTicks = 0;
        }

        if (mc.player == null || mc.level == null) {
            return;
        }

        if (oreEspOn) {
            if (++oreEvictionTicks >= 20) {
                oreEvictionTicks = 0;
                OreESP oreEsp = ModuleManager.getInstance().getModule(OreESP.class);
                if (oreEsp != null) {
                    int radius = Math.max(2, Math.min(8, (int) Math.ceil(oreEsp.maxDistance.get() / 16.0) + 1));
                    ChunkPos center = mc.player.chunkPosition();
                    OreScanner.getInstance().evictOutsideRadius(center.x, center.z, radius);
                }
            }
            OreScanner.getInstance().onTick(true);
        }
        ModuleManager.getInstance().onClientTick();
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return;
        }
        ModuleManager.getInstance().handleKeyPress(event.getKey());
    }

    @SubscribeEvent
    public void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return;
        }
        int button = event.getButton();
        // Never intercept default LMB/RMB gameplay attacks/uses unless explicitly bound
        if (ModuleManager.getInstance().handleMousePress(button) && button >= 2) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        if (ModuleManager.getInstance().isEnabled(OreESP.class)) {
            OreScanner.getInstance().enqueueChunk(event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        OreScanner.getInstance().removeChunk(event.getChunk().getPos());
    }

    @SubscribeEvent
    public void onTagsUpdated(TagsUpdatedEvent event) {
        OreColorMap.getInstance().rebuild();
        if (ModuleManager.getInstance().isEnabled(OreESP.class)) {
            OreScanner.getInstance().rescanLoadedChunks();
        }
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        Blink blink = ModuleManager.getInstance().getModule(Blink.class);
        if (blink != null) {
            blink.clearQueue();
            blink.setEnabled(false);
        }
        ProjectionUtil.invalidate();
        OreScanner.getInstance().clearAll();
        ModuleManager.getInstance().onLevelReset();
    }

    @SubscribeEvent
    public void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        Blink blink = ModuleManager.getInstance().getModule(Blink.class);
        if (blink != null) {
            blink.flushQueue();
            blink.setEnabled(false);
        }
        lastLevel = null;
        ProjectionUtil.invalidate();
        OreScanner.getInstance().clearAll();
        ModuleManager.getInstance().onLevelReset();
        ConfigManager.getInstance().flushImmediate();
    }
}
