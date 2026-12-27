package com.nosaki.apochacks;

import com.mojang.logging.LogUtils;
import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.event.ClientEvents;
import com.nosaki.apochacks.event.RenderEvents;
import com.nosaki.apochacks.util.OreColorMap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkConstants;
import org.slf4j.Logger;

@Mod(ApocHacks.MOD_ID)
public class ApocHacks {
    public static final String MOD_ID = "apochacks";
    public static final String MOD_NAME = "ApocHacks";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ApocHacks() {
        // Client-only mod: never fail version checks when connecting to vanilla/LAN/integrated servers
        ModLoadingContext.get().registerExtensionPoint(
                IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY, (remote, isServer) -> true)
        );

        if (FMLEnvironment.dist == Dist.CLIENT) {
            IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
            modBus.addListener(this::onClientSetup);
            modBus.addListener(RenderEvents::onRegisterOverlays);

            MinecraftForge.EVENT_BUS.register(new ClientEvents());
            MinecraftForge.EVENT_BUS.register(new RenderEvents());
        } else {
            LOGGER.info("ApocHacks detected dedicated server environment; client features disabled.");
        }
    }

    private void onClientSetup(final FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ModuleManager.getInstance().init();
            OreColorMap.getInstance().rebuild();
            ConfigManager.getInstance().init();
            LOGGER.info("ApocHacks client initialized (Right Shift GUI | F8 Soft Hide | F10 Panic).");
        });
    }
}
