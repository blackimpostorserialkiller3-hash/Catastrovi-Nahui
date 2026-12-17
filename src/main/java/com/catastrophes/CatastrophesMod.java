package com.catastrophes;

import com.catastrophes.command.CatastropheCommand;
import com.catastrophes.registry.ModEffects;
import com.catastrophes.registry.ModEntities;
import com.catastrophes.registry.ModItems;
import com.catastrophes.registry.ModTabs;
import com.catastrophes.story.StoryManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(CatastrophesMod.MODID)
public class CatastrophesMod {
    public static final String MODID = "catastrophes";

    public CatastrophesMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        ModEffects.EFFECTS.register(bus);
        ModEntities.ENTITIES.register(bus);
        ModItems.ITEMS.register(bus);
        ModTabs.TABS.register(bus);
        bus.addListener(ModEntities::registerAttributes);
        MinecraftForge.EVENT_BUS.register(new StoryManager());
        MinecraftForge.EVENT_BUS.addListener(CatastropheCommand::onRegisterCommands);
    }
}
