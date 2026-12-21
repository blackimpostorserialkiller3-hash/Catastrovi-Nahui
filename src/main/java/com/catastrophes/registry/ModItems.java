package com.catastrophes.registry;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.item.ForgottenItem;
import com.catastrophes.item.GlintItem;
import com.catastrophes.item.SpawnerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, CatastrophesMod.MODID);

    public static final RegistryObject<Item> REALITY_SHARD = ITEMS.register("reality_shard",
            () -> new GlintItem(new Item.Properties().rarity(Rarity.UNCOMMON), true,
                    "item.catastrophes.reality_shard.tip"));

    public static final RegistryObject<Item> STABILITY_CHARM = ITEMS.register("stability_charm",
            () -> new GlintItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE), true,
                    "item.catastrophes.stability_charm.tip"));

    public static final RegistryObject<Item> RIFT_HEART = ITEMS.register("rift_heart",
            () -> new GlintItem(new Item.Properties().rarity(Rarity.EPIC).fireResistant(), true,
                    "item.catastrophes.rift_heart.tip"));

    public static final RegistryObject<Item> BLACK_HOLE_CORE = ITEMS.register("black_hole_core",
            () -> new SpawnerItem(SpawnerItem.Kind.BLACK_HOLE, new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> SMALL_RIFT_SEED = ITEMS.register("small_rift_seed",
            () -> new SpawnerItem(SpawnerItem.Kind.SMALL_RIFT, new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    public static final RegistryObject<Item> GIANT_RIFT_SEED = ITEMS.register("giant_rift_seed",
            () -> new SpawnerItem(SpawnerItem.Kind.GIANT_RIFT, new Item.Properties().stacksTo(4).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> FORGOTTEN = ITEMS.register("forgotten_slot",
            () -> new ForgottenItem(new Item.Properties().stacksTo(1).rarity(Rarity.COMMON)));

    public static final RegistryObject<Item> HUNTER_LOG = ITEMS.register("rollback_journal",
            () -> new GlintItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC), true,
                    "item.catastrophes.rollback_journal.tip"));

    public static final RegistryObject<Item> VISITOR_SPAWN_EGG = ITEMS.register("visitor_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.VISITOR, 0xBFE9FF, 0x8A2BE2, new Item.Properties()));

    public static final RegistryObject<Item> COLOSSUS_SPAWN_EGG = ITEMS.register("rift_colossus_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.COLOSSUS, 0x15051F, 0xB35CFF, new Item.Properties()));
}
