package com.catastrophes.registry;

import com.catastrophes.CatastrophesMod;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, CatastrophesMod.MODID);

    public static final String[] NAMES = {"rollback", "fnf", "double", "colossus", "worlds", "face", "dead_intro", "dead_loop", "dead_end", "escape_intro", "escape_loop", "escape_end", "quiet_intro", "quiet_loop", "quiet_end", "end1_intro", "end1_loop", "end2_intro", "end2_loop", "end3"};

    public static final Map<String, RegistryObject<SoundEvent>> MUSIC = new LinkedHashMap<>();

    static {
        for (String name : NAMES) {
            MUSIC.put(name, SOUNDS.register("music." + name,
                    () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(CatastrophesMod.MODID, "music." + name))));
        }
    }
}
