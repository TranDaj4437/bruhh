package com.hhsmartai;

import com.hhsmartai.command.HHAICommand;
import com.hhsmartai.config.HHAIConfig;
import com.hhsmartai.event.HHEventHandler;
import com.hhsmartai.item.ModItems;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(HHSmartAIMod.MOD_ID)
public class HHSmartAIMod {
    public static final String MOD_ID = "hh_smart_ai";

    public HHSmartAIMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.ITEMS.register(modBus);
        modBus.addListener(this::addCreative);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, HHAIConfig.SPEC, "hostile_humans_smart_ai-common.toml");
        MinecraftForge.EVENT_BUS.register(new HHEventHandler());
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(ModItems.NETHERITE_PVP_SPAWN_EGG);
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        HHAICommand.register(event.getDispatcher());
    }
}
