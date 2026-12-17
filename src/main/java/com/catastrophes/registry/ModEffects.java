package com.catastrophes.registry;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.effect.RiftSicknessEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, CatastrophesMod.MODID);

    public static final RegistryObject<MobEffect> RIFT_SICKNESS =
            EFFECTS.register("rift_sickness", RiftSicknessEffect::new);
}
