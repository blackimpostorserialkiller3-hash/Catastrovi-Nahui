package com.catastrophes;

import com.catastrophes.battle.BattleEvents;
import com.catastrophes.battle.ChunkJournal;
import com.catastrophes.command.CatastropheCommand;
import com.catastrophes.net.ModNetwork;
import com.catastrophes.registry.ModEffects;
import com.catastrophes.registry.ModEntities;
import com.catastrophes.registry.ModItems;
import com.catastrophes.registry.ModSounds;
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
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        ModSounds.SOUNDS.register(bus);
        bus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(ModNetwork::init));
        ModEffects.EFFECTS.register(bus);
        ModEntities.ENTITIES.register(bus);
        ModItems.ITEMS.register(bus);
        ModTabs.TABS.register(bus);
        bus.addListener(ModEntities::registerAttributes);
        MinecraftForge.EVENT_BUS.register(new StoryManager());
        MinecraftForge.EVENT_BUS.register(new BattleEvents());
        MinecraftForge.EVENT_BUS.register(ChunkJournal.class);
        MinecraftForge.EVENT_BUS.addListener(CatastropheCommand::onRegisterCommands);
    }
}
