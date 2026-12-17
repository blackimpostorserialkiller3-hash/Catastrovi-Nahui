package com.catastrophes.entity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class FloatingChunks {
    private FloatingChunks() {
    }

    public static boolean lift(ServerLevel level, double centerX, double centerZ, double spread) {
        RandomSource r = level.random;
        double angle = r.nextDouble() * Math.PI * 2.0D;
        double dist = 8.0D + r.nextDouble() * spread;
        int x = Mth.floor(centerX + Math.cos(angle) * dist);
        int z = Mth.floor(centerZ + Math.sin(angle) * dist);
        if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
            return false;
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int rad = 3 + r.nextInt(2);
        int cy = top - 2;
        if (cy - rad <= level.getMinBuildHeight() + 2) {
            return false;
        }
        int height = 20 + r.nextInt(24);
        height = Math.min(height, level.getMaxBuildHeight() - 3 - (cy + rad + 8));
        if (height < 8) {
            return false;
        }
        List<BlockPos> picked = new ArrayList<>();
        for (int ix = -rad; ix <= rad; ix++) {
            for (int iy = -rad; iy <= rad + 8; iy++) {
                for (int iz = -rad; iz <= rad; iz++) {
                    boolean sphere = ix * ix + iy * iy + iz * iz <= rad * rad;
                    boolean canopy = iy > 0 && ix * ix + iz * iz <= rad * rad * 0.6D;
                    if (!sphere && !canopy) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(x + ix, cy + iy, z + iz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F
                            || state.hasBlockEntity() || !state.getFluidState().isEmpty()) {
                        continue;
                    }
                    picked.add(pos);
                }
            }
        }
        if (picked.size() < 10 || !FlyingBlockEntity.hasRoom(picked.size())) {
            return false;
        }
        int ticks = height * 8;
        int driftX = r.nextInt(3) - 1;
        int driftZ = r.nextInt(3) - 1;
        for (BlockPos pos : picked) {
            BlockState state = level.getBlockState(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
            FlyingBlockEntity.spawnLift(level, pos, state, ticks, driftX, driftZ);
        }
        level.playSound(null, x, cy, z, SoundEvents.GENERIC_EXPLODE, SoundSource.AMBIENT, 6.0F, 0.5F);
        return true;
    }
}
