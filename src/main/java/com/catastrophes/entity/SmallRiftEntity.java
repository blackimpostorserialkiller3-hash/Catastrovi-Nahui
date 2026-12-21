package com.catastrophes.entity;

import com.catastrophes.item.Stability;
import com.catastrophes.registry.ModEffects;
import com.catastrophes.registry.ModEntities;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class SmallRiftEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_SIZE =
            SynchedEntityData.defineId(SmallRiftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_RIFT_TYPE =
            SynchedEntityData.defineId(SmallRiftEntity.class, EntityDataSerializers.INT);

    private int age;
    private int lifetime = 900;
    private float flare;
    private float clientSize;
    private float prevClientSize;

    public SmallRiftEntity(EntityType<? extends SmallRiftEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static SmallRiftEntity spawn(ServerLevel level, Vec3 pos, int lifetime) {
        return spawn(level, pos, lifetime, 0);
    }

    public static SmallRiftEntity spawn(ServerLevel level, Vec3 pos, int lifetime, int type) {
        SmallRiftEntity e = ModEntities.SMALL_RIFT.get().create(level);
        if (e == null) {
            return null;
        }
        e.setPos(pos.x, pos.y, pos.z);
        e.lifetime = lifetime;
        e.entityData.set(DATA_RIFT_TYPE, Mth.clamp(type, 0, 3));
        level.addFreshEntity(e);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.5F, 0.4F + type * 0.12F);
        return e;
    }

    public int getRiftType() {
        return Mth.clamp(this.entityData.get(DATA_RIFT_TYPE), 0, 3);
    }

    public Vec3 center() {
        return this.position().add(0.0D, this.getBbHeight() * 0.5D, 0.0D);
    }

    public float getSize() {
        return this.entityData.get(DATA_SIZE);
    }

    public float getRenderSize(float partialTick) {
        return prevClientSize + (clientSize - prevClientSize) * partialTick;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_SIZE, 1.3F);
        this.entityData.define(DATA_RIFT_TYPE, 0);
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
        age++;
        RandomSource r = level.random;
        flare *= 0.9F;
        float size = 1.3F + 0.35F * Mth.sin(age * 0.4F) + flare;
        size *= Math.min(1.0F, age / 20.0F);
        size *= Math.min(1.0F, (lifetime - age) / 20.0F);
        if (Math.abs(size - getSize()) > 0.03F) {
            this.entityData.set(DATA_SIZE, Math.max(0.0F, size));
        }
        if (r.nextInt(25) == 0) {
            this.setPos(getX() + (r.nextDouble() - 0.5D) * 0.9D, getY() + (r.nextDouble() - 0.5D) * 0.4D, getZ() + (r.nextDouble() - 0.5D) * 0.9D);
        }
        if (age % 10 == 0) {
            affectPlayers(level, age % 40 == 0);
        }
        int flareChance = getRiftType() == 3 ? 150 : 260;
        if (r.nextInt(flareChance) == 0) {
            flare(level, getRiftType() == 3 ? 11.0D : 8.0D, getRiftType() == 3 ? 2.0D : 1.4D,
                    getRiftType() == 3 ? 5.0F : 3.0F);
            flare = getRiftType() == 2 ? 1.5F : 1.2F;
        }
        if (age % 50 == 0) {
            Vec3 c = center();
            level.playSound(null, c.x, c.y, c.z, SoundEvents.PORTAL_AMBIENT, SoundSource.HOSTILE, 1.2F, 1.6F);
        }
        if (age >= lifetime) {
            Vec3 c = center();
            level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 6, 0.8D, 0.8D, 0.8D, 0.0D);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 2.0F, 1.4F);
            flare(level, 10.0D, 1.8D, 4.0F);
            this.discard();
        }
    }

    private void affectPlayers(ServerLevel level, boolean strong) {
        Vec3 c = center();
        AABB box = new AABB(c.x - 5.5D, c.y - 5.5D, c.z - 5.5D, c.x + 5.5D, c.y + 5.5D, c.z + 5.5D);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            if (player.isSpectator() || Stability.has(player)) {
                continue;
            }
            if (player.distanceToSqr(c.x, c.y, c.z) > 5.5D * 5.5D) {
                continue;
            }
            player.addEffect(new MobEffectInstance(ModEffects.RIFT_SICKNESS.get(), 120, 0));
            if (getRiftType() == 1) {
                Vec3 pull = c.subtract(player.position());
                double distance = Math.max(1.0D, pull.length());
                player.setDeltaMovement(player.getDeltaMovement().add(pull.scale(0.16D / distance)));
                player.hurtMarked = true;
            }
            if (strong || getRiftType() == 2) {
                player.addEffect(randomEffect(level.random));
            }
        }
    }

    private static MobEffectInstance randomEffect(RandomSource r) {
        return switch (r.nextInt(6)) {
            case 0 -> new MobEffectInstance(MobEffects.CONFUSION, 160, 0);
            case 1 -> new MobEffectInstance(MobEffects.WEAKNESS, 200, 0);
            case 2 -> new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1);
            case 3 -> new MobEffectInstance(MobEffects.DARKNESS, 120, 0);
            case 4 -> new MobEffectInstance(MobEffects.HUNGER, 200, 1);
            default -> new MobEffectInstance(MobEffects.BLINDNESS, 60, 0);
        };
    }

    private void flare(ServerLevel level, double range, double push, float damage) {
        Vec3 c = center();
        AABB box = new AABB(c.x - range, c.y - range, c.z - range, c.x + range, c.y + range, c.z + range);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            if (player.isSpectator()) {
                continue;
            }
            Vec3 away = player.position().subtract(c);
            double dist = Math.max(away.length(), 0.5D);
            player.setDeltaMovement(player.getDeltaMovement().add(away.scale(push / dist)).add(0.0D, 0.4D, 0.0D));
            player.hurtMarked = true;
            if (!Stability.has(player)) {
                player.hurt(level.damageSources().magic(), damage);
            }
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 60, 0.6D, 1.0D, 0.6D, 0.4D);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.0F, 1.8F);
    }

    private void clientTick() {
        prevClientSize = clientSize;
        clientSize += (getSize() - clientSize) * 0.4F;
        RandomSource r = this.random;
        Vec3 c = center();
        float s = Math.max(clientSize, 0.2F);
        if (this.level().getNearestPlayer(c.x, c.y, c.z, 64.0D, false) == null || this.tickCount % 2 != 0) {
            return;
        }
        ParticleOptions portalParticle = switch (getRiftType()) {
            case 1 -> ParticleTypes.REVERSE_PORTAL;
            case 2 -> ParticleTypes.SOUL;
            case 3 -> ParticleTypes.SOUL_FIRE_FLAME;
            default -> ParticleTypes.PORTAL;
        };
        for (int i = 0; i < 2; i++) {
            double px = c.x + (r.nextDouble() - 0.5D) * s * 0.9D;
            double py = c.y + (r.nextDouble() - 0.5D) * s * 2.0D;
            double pz = c.z + (r.nextDouble() - 0.5D) * s * 0.9D;
            this.level().addParticle(portalParticle, px, py, pz,
                    (r.nextDouble() - 0.5D) * 0.6D, (r.nextDouble() - 0.5D) * 0.6D, (r.nextDouble() - 0.5D) * 0.6D);
        }
        if (r.nextInt(4) == 0) {
            this.level().addParticle(ParticleTypes.ELECTRIC_SPARK,
                    c.x + (r.nextDouble() - 0.5D) * s, c.y + (r.nextDouble() - 0.5D) * s * 2.0D, c.z + (r.nextDouble() - 0.5D) * s,
                    (r.nextDouble() - 0.5D) * 0.3D, (r.nextDouble() - 0.5D) * 0.3D, (r.nextDouble() - 0.5D) * 0.3D);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        lifetime = tag.getInt("Life");
        this.entityData.set(DATA_RIFT_TYPE, Mth.clamp(tag.getInt("RiftType"), 0, 3));
        if (lifetime <= 0) {
            lifetime = 900;
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        tag.putInt("Life", lifetime);
        tag.putInt("RiftType", getRiftType());
    }
}
