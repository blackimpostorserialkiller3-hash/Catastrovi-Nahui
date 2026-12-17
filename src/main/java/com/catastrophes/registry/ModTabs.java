package com.catastrophes.registry;

import com.catastrophes.CatastrophesMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CatastrophesMod.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.catastrophes"))
                    .icon(() -> new ItemStack(ModItems.RIFT_HEART.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.BLACK_HOLE_CORE.get());
                        output.accept(ModItems.SMALL_RIFT_SEED.get());
                        output.accept(ModItems.GIANT_RIFT_SEED.get());
                        output.accept(ModItems.REALITY_SHARD.get());
                        output.accept(ModItems.STABILITY_CHARM.get());
                        output.accept(ModItems.RIFT_HEART.get());
                        output.accept(ModItems.VISITOR_SPAWN_EGG.get());
                        output.accept(ModItems.COLOSSUS_SPAWN_EGG.get());
                    })
                    .build());
}
