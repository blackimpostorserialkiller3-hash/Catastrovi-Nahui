package com.catastrophes.entity;

import com.catastrophes.Config;
import com.catastrophes.item.Stability;
import com.catastrophes.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BlackHoleEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_SIZE =
            SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);

    private float radius = 3.0F;
    private int age;
    private int lifetime = -1;
    private float clientSize;
    private float prevClientSize;

    public BlackHoleEntity(EntityType<? extends BlackHoleEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static BlackHoleEntity spawn(ServerLevel level, Vec3 center) {
        BlackHoleEntity e = ModEntities.BLACK_HOLE.get().create(level);
        if (e == null) {
            return null;
        }
        e.setPos(center.x, center.y - e.getBbHeight() * 0.5D, center.z);
        e.radius = Config.BH_START.get().floatValue();
        e.lifetime = Config.BH_LIFETIME.get();
        e.entityData.set(DATA_SIZE, e.radius);
        level.addFreshEntity(e);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 4.0F, 0.4F);
        return e;
    }

    public Vec3 center() {
        return this.position().add(0.0D, this.getBbHeight() * 0.5D, 0.0D);
    }

    public float getSize() {
        return this.entityData.get(DATA_SIZE);
    }

    public float getRenderSize(float partialTick) {
        float value = prevClientSize + (clientSize - prevClientSize) * partialTick;
        return value > 0.0F ? value : getSize();
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_SIZE, 3.0F);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(getSize() * 4.0D);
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

    private void serverTick(ServerLevel level) {
        if (lifetime < 0) {
            lifetime = Config.BH_LIFETIME.get();
        }
        age++;
        if (age > lifetime) {
            collapse(level);
            return;
        }
        float max = Config.BH_MAX.get().floatValue();
        radius = Math.min(max, radius + 0.0006F);
        if (Math.abs(radius - getSize()) > 0.02F) {
            this.entityData.set(DATA_SIZE, radius);
        }
        pullEntities(level);
        devourBlocks(level);
        Vec3 c = center();
        if (age % 40 == 0) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.PORTAL_AMBIENT, SoundSource.AMBIENT, 3.0F + radius * 0.4F, 0.5F);
        }
        if (age % 120 == 0) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.AMBIENT, 2.0F + radius * 0.3F, 0.3F);
        }
    }

    private static boolean isAffected(Entity e) {
        return !(e instanceof BlackHoleEntity)
                && !(e instanceof GiantRiftEntity)
                && !(e instanceof SmallRiftEntity)
                && !(e instanceof RiftColossusEntity)
                && !(e instanceof FlyingBlockEntity)
                && !e.isSpectator()
                && !e.isRemoved();
    }

    private void pullEntities(ServerLevel level) {
        double range = radius * 6.0D + 6.0D;
        Vec3 c = center();
        AABB box = new AABB(c.x - range, c.y - range, c.z - range, c.x + range, c.y + range, c.z + range);
        for (Entity e : level.getEntities(this, box, BlackHoleEntity::isAffected)) {
            Vec3 d = c.subtract(e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D));
            double dist = d.length();
            if (dist > range) {
                continue;
            }
            if (dist < radius * 0.55D) {
                swallow(level, e);
                continue;
            }
            double f = 1.0D - dist / range;
            double strength = Config.BH_PULL.get() * (0.04D + 0.35D * f * f) * (1.0D + radius / 8.0D);
            if (e instanceof Player player && Stability.has(player)) {
                strength *= 0.5D;
            }
            Vec3 v = e.getDeltaMovement().add(d.scale(1.0D / Math.max(dist, 0.001D)).scale(strength));
            double speed = v.length();
            if (speed > 2.2D) {
                v = v.scale(2.2D / speed);
            }
            e.setDeltaMovement(v);
            e.hurtMarked = true;
            e.fallDistance = 0.0F;
        }
    }

    private void swallow(ServerLevel level, Entity e) {
        if (e instanceof Player player) {
            if (player.isCreative()) {
                return;
            }
            player.hurt(level.damageSources().fellOutOfWorld(), 1000.0F);
            radius += 0.02F;
        } else if (e instanceof LivingEntity living) {
            living.hurt(level.damageSources().fellOutOfWorld(), 1000.0F);
            radius += 0.02F;
        } else {
            e.discard();
            radius += 0.004F;
        }
    }

    private void devourBlocks(ServerLevel level) {
        if (!Config.BLOCK_DAMAGE.get() || Config.BH_BLOCKS.get() == 0) {
            return;
        }
        int budget = Math.min(80, Math.round(Config.BH_BLOCKS.get() * Math.max(1.0F, radius / 3.0F)));
        double reach = radius * 3.0D + 2.0D;
        Vec3 c = center();
        RandomSource r = level.random;
        int done = 0;
        for (int tries = 0; tries < budget * 4 && done < budget; tries++) {
            double ux = r.nextGaussian();
            double uy = r.nextGaussian();
            double uz = r.nextGaussian();
            double len = Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (len < 1.0E-4D) {
                continue;
            }
            double dist = reach * Math.cbrt(r.nextDouble());
            BlockPos pos = BlockPos.containing(c.x + ux / len * dist, c.y + uy / len * dist, c.z + uz / len * dist);
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
                continue;
            }
            boolean fluid = !state.getFluidState().isEmpty();
            boolean entityBlock = state.hasBlockEntity();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
            if (!fluid && !entityBlock) {
                FlyingBlockEntity.spawnPull(level, pos, state, c);
            }
            radius += 0.00008F;
            done++;
        }
    }

    private void collapse(ServerLevel level) {
        Vec3 c = center();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 3, radius * 0.4D, radius * 0.4D, radius * 0.4D, 0.0D);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 8.0F, 0.5F);
        double range = radius * 8.0D;
        AABB box = new AABB(c.x - range, c.y - range, c.z - range, c.x + range, c.y + range, c.z + range);
        for (Entity e : level.getEntities(this, box, BlackHoleEntity::isAffected)) {
            Vec3 away = e.position().subtract(c);
            double dist = Math.max(away.length(), 1.0D);
            e.setDeltaMovement(e.getDeltaMovement().add(away.scale(2.5D / dist)));
            e.hurtMarked = true;
        }
        this.discard();
    }

    private void clientTick() {
        prevClientSize = clientSize;
        float target = getSize();
        clientSize = clientSize <= 0.0F ? target : clientSize + (target - clientSize) * 0.15F;
        if (prevClientSize <= 0.0F) {
            prevClientSize = clientSize;
        }
        RandomSource r = this.random;
        Vec3 c = center();
        float s = clientSize;
        if (this.level().getNearestPlayer(c.x, c.y, c.z, 112.0D, false) == null || this.tickCount % 2 != 0) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double rr = s * (1.3D + r.nextDouble() * 3.0D);
            double px = c.x + Math.cos(a) * rr;
            double pz = c.z + Math.sin(a) * rr;
            double py = c.y + (r.nextDouble() - 0.5D) * s * 0.3D;
            this.level().addParticle(ParticleTypes.FLAME, px, py, pz,
                    -Math.sin(a) * 0.3D - Math.cos(a) * 0.08D, 0.0D, Math.cos(a) * 0.3D - Math.sin(a) * 0.08D);
        }
        for (int i = 0; i < 3; i++) {
            double a = r.nextDouble() * Math.PI * 2.0D;
            double b = (r.nextDouble() - 0.5D) * Math.PI;
            double rr = s * (2.0D + r.nextDouble() * 4.0D);
            double px = c.x + Math.cos(a) * Math.cos(b) * rr;
            double py = c.y + Math.sin(b) * rr;
            double pz = c.z + Math.sin(a) * Math.cos(b) * rr;
            this.level().addParticle(ParticleTypes.REVERSE_PORTAL, px, py, pz,
                    (c.x - px) * 0.06D, (c.y - py) * 0.06D, (c.z - pz) * 0.06D);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        radius = tag.getFloat("Size");
        age = tag.getInt("Age");
        lifetime = tag.getInt("Life");
        this.entityData.set(DATA_SIZE, radius);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Size", radius);
        tag.putInt("Age", age);
        tag.putInt("Life", lifetime);
    }
}
