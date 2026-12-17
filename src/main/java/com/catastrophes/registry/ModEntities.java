package com.catastrophes.registry;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.BlackHoleEntity;
import com.catastrophes.entity.FlyingBlockEntity;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.RiftColossusEntity;
import com.catastrophes.entity.SmallRiftEntity;
import com.catastrophes.entity.VisitorEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, CatastrophesMod.MODID);

    public static final RegistryObject<EntityType<BlackHoleEntity>> BLACK_HOLE = ENTITIES.register("black_hole",
            () -> EntityType.Builder.<BlackHoleEntity>of(BlackHoleEntity::new, MobCategory.MISC)
                    .sized(2.0F, 2.0F).fireImmune().clientTrackingRange(16).updateInterval(2)
                    .build("black_hole"));

    public static final RegistryObject<EntityType<FlyingBlockEntity>> FLYING_BLOCK = ENTITIES.register("flying_block",
            () -> EntityType.Builder.<FlyingBlockEntity>of(FlyingBlockEntity::new, MobCategory.MISC)
                    .sized(0.98F, 0.98F).fireImmune().clientTrackingRange(12).updateInterval(3)
                    .build("flying_block"));

    public static final RegistryObject<EntityType<SmallRiftEntity>> SMALL_RIFT = ENTITIES.register("small_rift",
            () -> EntityType.Builder.<SmallRiftEntity>of(SmallRiftEntity::new, MobCategory.MISC)
                    .sized(1.6F, 2.8F).fireImmune().clientTrackingRange(10).updateInterval(2)
                    .build("small_rift"));

    public static final RegistryObject<EntityType<GiantRiftEntity>> GIANT_RIFT = ENTITIES.register("giant_rift",
            () -> EntityType.Builder.<GiantRiftEntity>of(GiantRiftEntity::new, MobCategory.MISC)
                    .sized(4.0F, 4.0F).fireImmune().clientTrackingRange(32).updateInterval(10)
                    .build("giant_rift"));

    public static final RegistryObject<EntityType<RiftColossusEntity>> COLOSSUS = ENTITIES.register("rift_colossus",
            () -> EntityType.Builder.<RiftColossusEntity>of(RiftColossusEntity::new, MobCategory.MONSTER)
                    .sized(3.2F, 9.0F).fireImmune().clientTrackingRange(24)
                    .build("rift_colossus"));

    public static final RegistryObject<EntityType<VisitorEntity>> VISITOR = ENTITIES.register("visitor",
            () -> EntityType.Builder.<VisitorEntity>of(VisitorEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10)
                    .build("visitor"));

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(COLOSSUS.get(), RiftColossusEntity.createAttributes().build());
        event.put(VISITOR.get(), VisitorEntity.createAttributes().build());
    }
}
