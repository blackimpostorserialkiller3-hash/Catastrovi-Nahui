package com.catastrophes.battle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** The shared void realm used by every stage of the Colossus encounter. */
public final class RiftDimension {
    public static final ResourceKey<Level> KEY = ResourceKey.create(
            Registries.DIMENSION, new ResourceLocation("catastrophes", "rift"));
    public static final BlockPos SPAWN = new BlockPos(0, 64, 0);

    private RiftDimension() {
    }
}
