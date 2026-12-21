package com.catastrophes.entity;

import com.catastrophes.Config;
import com.catastrophes.registry.ModEntities;
import com.catastrophes.story.Messages;
import com.catastrophes.story.StoryData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class GiantRiftEntity extends Entity {
    public static final float MAX_RADIUS = 36.0F;
    private static final int OPEN_TICKS = 240;
    private static final int BOSS_AT = 300;

    private static final EntityDataAccessor<Float> DATA_SIZE =
            SynchedEntityData.defineId(GiantRiftEntity.class, EntityDataSerializers.FLOAT);

    private int phase;
    private int age;
    private boolean bossSpawned;
    private int lifted;
    private float size;
    private float clientSize;
    private float prevClientSize;
    private boolean visualOnly;
    private boolean shattering;

    public GiantRiftEntity(EntityType<? extends GiantRiftEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static GiantRiftEntity open(ServerLevel level, Vec3 around) {
        RandomSource r = level.random;
        double angle = r.nextDouble() * Math.PI * 2.0D;
        double x = around.x + Math.cos(angle) * 60.0D;
        double z = around.z + Math.sin(angle) * 60.0D;
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(x), Mth.floor(z));
        double base = Math.max(surface, around.y);
        double y = Math.min(level.getMaxBuildHeight() - 40, base + 85.0D);
        GiantRiftEntity e = ModEntities.GIANT_RIFT.get().create(level);
        if (e == null) {
            return null;
        }
        e.setPos(x, y, z);
        level.addFreshEntity(e);
        level.playSound(null, x, y, z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 64.0F, 0.5F);
        level.playSound(null, x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 64.0F, 0.5F);
        level.setWeatherParameters(0, 36000, true, true);
        Messages.title(level, Component.translatable("story.catastrophes.giant.title"),
                Component.translatable("story.catastrophes.giant.subtitle"));
        return e;
    }

    public static GiantRiftEntity openBattlePortal(ServerLevel level, Vec3 position) {
        GiantRiftEntity portal = ModEntities.GIANT_RIFT.get().create(level);
        if (portal == null) {
            return null;
        }
        portal.visualOnly = true;
        portal.size = 0.0F;
        portal.syncSize();
        portal.moveTo(position.x, position.y, position.z, 0.0F, 0.0F);
        level.addFreshEntity(portal);
        level.playSound(null, position.x, position.y, position.z,
                SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 48.0F, 0.35F);
        level.playSound(null, position.x, position.y, position.z,
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 36.0F, 0.45F);
        return portal;
    }

    public void shatter() {
        if (!this.level().isClientSide && visualOnly) {
            shattering = true;
            this.level().playSound(null, getX(), getY(), getZ(),
                    SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 30.0F, 0.55F);
        }
    }

    public float getSize() {
        return this.entityData.get(DATA_SIZE);
    }

    public float getRenderSize(float partialTick) {
        return prevClientSize + (clientSize - prevClientSize) * partialTick;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_SIZE, 0.0F);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(MAX_RADIUS * 1.2D);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            clientTick();
        } else {
            serverTick((ServerLevel) this.level());
        }
    }

    private void syncSize() {
        if (Math.abs(size - getSize()) > 0.05F || size <= 0.0F) {
            this.entityData.set(DATA_SIZE, Math.max(0.0F, size));
        }
    }

    private void serverTick(ServerLevel level) {
        age++;
        Vec3 c = this.position();
        if (visualOnly) {
            if (shattering) {
                size = Math.max(0.0F, size - MAX_RADIUS / 18.0F);
                if (age % 2 == 0) {
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z,
                            90, 12.0D, 16.0D, 1.5D, 0.35D);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z,
                            65, 11.0D, 13.0D, 1.0D, 0.15D);
                }
                syncSize();
                if (size <= 0.0F) discard();
                return;
            }
            int openTicks = 70;
            int holdUntil = 190;
            if (age <= openTicks) {
                size = MAX_RADIUS * age / (float) openTicks;
            } else if (age <= holdUntil) {
                size = MAX_RADIUS;
            } else {
                size = Math.max(0.0F, MAX_RADIUS * (1.0F - (age - holdUntil) / 90.0F));
            }
            syncSize();
            if (age % 9 == 0) {
                level.playSound(null, c.x, c.y, c.z, SoundEvents.PORTAL_AMBIENT,
                        SoundSource.HOSTILE, 28.0F, 0.32F + level.random.nextFloat() * 0.08F);
            }
            if (age % 3 == 0) {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z,
                        18, 10.0D, 13.0D, 1.0D, 0.14D);
                level.sendParticles(ParticleTypes.ASH, c.x, c.y, c.z,
                        12, 11.0D, 12.0D, 1.0D, 0.015D);
            }
            if (size <= 0.0F) discard();
            return;
        }
        if (phase == 0) {
            size = Math.min(MAX_RADIUS, size + MAX_RADIUS / OPEN_TICKS);
            syncSize();
            if (age % 15 == 0) {
                level.playSound(null, c.x, c.y, c.z, SoundEvents.PORTAL_AMBIENT, SoundSource.HOSTILE, 40.0F, 0.4F);
            }
            if (age % 30 == 0) {
                lightning(level, 50.0D);
            }
            if (size >= MAX_RADIUS) {
                phase = 1;
            }
            return;
        }
        if (phase == 1) {
            if (age >= BOSS_AT && !bossSpawned) {
                spawnBoss(level);
            }
            suckBlocks(level);
            if (age % 25 == 0) {
                lightning(level, 70.0D);
            }
            if (age % 90 == 0) {
                level.playSound(null, c.x, c.y, c.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 48.0F, 0.6F);
            }
            if (Config.BLOCK_DAMAGE.get() && age % Config.CHUNK_INTERVAL.get() == 0 && lifted < Config.MAX_CHUNKS.get()) {
                if (liftChunk(level)) {
                    lifted++;
                }
            }
            if (bossSpawned && StoryData.get(level).defeated) {
                phase = 2;
                level.setWeatherParameters(6000, 0, false, false);
                level.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 64.0F, 0.8F);
            }
            return;
        }
        size -= MAX_RADIUS / 120.0F;
        syncSize();
        if (age % 10 == 0) {
            lightning(level, 40.0D);
        }
        if (size <= 0.0F) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 48.0F, 0.6F);
            this.discard();
        }
    }

    private void spawnBoss(ServerLevel level) {
        RiftColossusEntity boss = ModEntities.COLOSSUS.get().create(level);
        if (boss == null) {
            return;
        }
        boss.moveTo(getX(), getY() - 8.0D, getZ(), level.random.nextFloat() * 360.0F, 0.0F);
        boss.setFromRift(this.position());
        level.addFreshEntity(boss);
        bossSpawned = true;
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 64.0F, 0.5F);
        Messages.title(level, Component.translatable("story.catastrophes.boss.title"),
                Component.translatable("story.catastrophes.boss.subtitle"));
    }

    private void suckBlocks(ServerLevel level) {
        if (!Config.BLOCK_DAMAGE.get()) {
            return;
        }
        int budget = Config.RIFT_BLOCKS.get();
        if (budget == 0 || !FlyingBlockEntity.hasRoom(1)) {
            return;
        }
        RandomSource r = level.random;
        Vec3 c = this.position();
        Player near = level.getNearestPlayer(c.x, c.y, c.z, 200.0D, false);
        for (int i = 0; i < budget; i++) {
            double cx = c.x;
            double cz = c.z;
            double radius = 45.0D;
            if (near != null && r.nextInt(5) < 2) {
                cx = near.getX();
                cz = near.getZ();
                radius = 24.0D;
            }
            double angle = r.nextDouble() * Math.PI * 2.0D;
            double dist = Math.sqrt(r.nextDouble()) * radius;
            int x = Mth.floor(cx + Math.cos(angle) * dist);
            int z = Mth.floor(cz + Math.sin(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 - r.nextInt(3);
            if (y <= level.getMinBuildHeight()) {
                continue;
            }
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
                continue;
            }
            boolean plain = state.getFluidState().isEmpty() && !state.hasBlockEntity();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
            if (plain) {
                FlyingBlockEntity.spawnPull(level, pos, state, c);
            }
        }
    }

    private boolean liftChunk(ServerLevel level) {
        Player near = level.getNearestPlayer(getX(), getY(), getZ(), 200.0D, false);
        double cx = getX();
        double cz = getZ();
        if (near != null && level.random.nextBoolean()) {
            cx = near.getX();
            cz = near.getZ();
        }
        return FloatingChunks.lift(level, cx, cz, 28.0D);
    }

    private void lightning(ServerLevel level, double range) {
        RandomSource r = level.random;
        double angle = r.nextDouble() * Math.PI * 2.0D;
        double dist = r.nextDouble() * range;
        int x = Mth.floor(getX() + Math.cos(angle) * dist);
        int z = Mth.floor(getZ() + Math.sin(angle) * dist);
        if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
            return;
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) {
            return;
        }
        bolt.moveTo(x + 0.5D, y, z + 0.5D);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    private void clientTick() {
        prevClientSize = clientSize;
        clientSize += (getSize() - clientSize) * 0.1F;
        float s = clientSize;
        if (s < 1.0F) {
            return;
        }
        if (this.level().getNearestPlayer(getX(), getY(), getZ(), 160.0D, false) == null || this.tickCount % 2 != 0) {
            return;
        }
        RandomSource r = this.random;
        for (int i = 0; i < 5; i++) {
            double theta = r.nextDouble() * Math.PI;
            double phi = r.nextDouble() * Math.PI * 2.0D;
            double px = getX() + Math.sin(theta) * Math.cos(phi) * s * 0.42D;
            double py = getY() + Math.cos(theta) * s * 0.92D;
            double pz = getZ() + Math.sin(theta) * Math.sin(phi) * s * 0.42D;
            this.level().addParticle(ParticleTypes.REVERSE_PORTAL, px, py, pz,
                    (r.nextDouble() - 0.5D) * 0.5D, -0.2D - r.nextDouble() * 0.4D, (r.nextDouble() - 0.5D) * 0.5D);
        }
        if (r.nextInt(3) == 0) {
            double px = getX() + (r.nextDouble() - 0.5D) * s * 0.7D;
            double py = getY() + (r.nextDouble() - 0.5D) * s * 1.7D;
            double pz = getZ() + (r.nextDouble() - 0.5D) * s * 0.7D;
            this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz,
                    (r.nextDouble() - 0.5D), (r.nextDouble() - 0.5D), (r.nextDouble() - 0.5D));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        phase = tag.getInt("Phase");
        age = tag.getInt("Age");
        bossSpawned = tag.getBoolean("Boss");
        lifted = tag.getInt("Lifted");
        size = tag.getFloat("Size");
        visualOnly = tag.getBoolean("VisualOnly");
        shattering = tag.getBoolean("Shattering");
        this.entityData.set(DATA_SIZE, size);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Phase", phase);
        tag.putInt("Age", age);
        tag.putBoolean("Boss", bossSpawned);
        tag.putInt("Lifted", lifted);
        tag.putFloat("Size", size);
        tag.putBoolean("VisualOnly", visualOnly);
        tag.putBoolean("Shattering", shattering);
    }
}
