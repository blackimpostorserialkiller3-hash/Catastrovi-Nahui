package com.catastrophes.entity;

import com.catastrophes.Config;
import com.catastrophes.item.Stability;
import com.catastrophes.story.StoryManager;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class RiftColossusEntity extends Monster {
    private final ServerBossEvent bossEvent =
            new ServerBossEvent(this.getDisplayName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    private boolean fromRift;
    private boolean descending;
    private Vec3 riftPos;
    private int ticker;
    private int pulseLeft;

    private static final EntityDataAccessor<Integer> FORM =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SCREAM =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.BOOLEAN);

    private int formCache;
    private float formT;
    private float formTO;
    private float jaw;
    private float jawO;
    private int screamTicks;

    public RiftColossusEntity(EntityType<? extends RiftColossusEntity> type, Level level) {
        super(type, level);
        this.xpReward = 500;
        this.setPersistenceRequired();
        AttributeInstance health = this.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(Config.BOSS_HEALTH.get());
        }
        this.setHealth(this.getMaxHealth());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(FORM, 0);
        this.entityData.define(SCREAM, false);
    }

    public int getForm() {
        return this.entityData.get(FORM);
    }

    public void setForm(int form) {
        this.formCache = form;
        this.entityData.set(FORM, form);
        this.refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FORM.equals(key)) {
            this.formCache = this.entityData.get(FORM);
            this.refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.formCache == 1 ? EntityDimensions.scalable(16.0F, 18.0F) : EntityDimensions.scalable(4.2F, 11.5F);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.formCache == 1 ? this.getBoundingBox().inflate(24.0D) : this.getBoundingBox().inflate(6.0D);
    }

    public float getFormT(float partial) {
        return Mth.lerp(partial, formTO, formT);
    }

    public float getJawAmount(float partial) {
        return Mth.lerp(partial, jawO, jaw);
    }

    private void scream() {
        this.screamTicks = 14;
    }

    private void tickVisuals() {
        formTO = formT;
        float goal = this.getForm() == 1 ? 1.0F : 0.0F;
        if (formT < goal) {
            formT = Math.min(goal, formT + 0.01F);
        } else if (formT > goal) {
            formT = Math.max(goal, formT - 0.01F);
        }
        jawO = jaw;
        boolean screaming = this.level().isClientSide ? this.entityData.get(SCREAM) : screamTicks > 0;
        float jawGoal = screaming ? 1.0F : 0.12F + 0.1F * Mth.sin(this.tickCount * 0.17F);
        jaw += (jawGoal - jaw) * 0.35F;
    }

    private void hover(ServerLevel level, LivingEntity target) {
        this.setNoGravity(true);
        this.getNavigation().stop();
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(getX()), Mth.floor(getZ()));
        double wantY = Math.max(ground, target != null ? target.getY() : ground) + 22.0D;
        double vy = Mth.clamp((wantY - getY()) * 0.05D, -0.6D, 0.6D);
        double vx = 0.0D;
        double vz = 0.0D;
        if (target != null) {
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > 1.0E-3D) {
                double push = Mth.clamp((dist - 26.0D) * 0.03D, -0.5D, 0.5D);
                vx = dx / dist * push;
                vz = dz / dist * push;
            }
        }
        this.setDeltaMovement(this.getDeltaMovement().multiply(0.85D, 0.85D, 0.85D).add(vx * 0.15D, vy * 0.15D, vz * 0.15D));
        this.fallDistance = 0.0F;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 600.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 18.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 2.5D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.FOLLOW_RANGE, 96.0D);
    }

    public void setFromRift(Vec3 pos) {
        this.fromRift = true;
        this.riftPos = pos;
        this.descending = true;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, true));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 32.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private int phase() {
        float f = this.getHealth() / this.getMaxHealth();
        return f > 0.66F ? 1 : (f > 0.33F ? 2 : 3);
    }

    @Override
    public void aiStep() {
        if (descending && !this.onGround()) {
            Vec3 v = this.getDeltaMovement();
            if (v.y < -0.35D) {
                this.setDeltaMovement(v.x, -0.35D, v.z);
            }
            this.fallDistance = 0.0F;
        }
        super.aiStep();
        tickVisuals();
        if (this.level().isClientSide && this.tickCount % 2 == 0) {
            RandomSource r = this.random;
            for (int i = 0; i < 3; i++) {
                this.level().addParticle(ParticleTypes.PORTAL,
                        getX() + (r.nextDouble() - 0.5D) * 3.0D, getY() + r.nextDouble() * 9.0D, getZ() + (r.nextDouble() - 0.5D) * 3.0D,
                        (r.nextDouble() - 0.5D) * 0.6D, (r.nextDouble() - 0.5D) * 0.6D, (r.nextDouble() - 0.5D) * 0.6D);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ticker++;
        bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        ServerLevel level = (ServerLevel) this.level();
        if (screamTicks > 0) {
            screamTicks--;
        }
        boolean screaming = screamTicks > 0;
        if (this.entityData.get(SCREAM) != screaming) {
            this.entityData.set(SCREAM, screaming);
        }
        if (!descending && this.getForm() == 0 && phase() == 3) {
            setForm(1);
            this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 10.0F, 0.3F);
            scream();
        }
        if (this.getForm() == 1 && !descending) {
            hover(level, this.getTarget());
        }
        if (descending && this.onGround()) {
            descending = false;
            landingSlam(level);
        }
        if (ticker % 8 == 0) {
            smash(level);
        }
        if (pulseLeft > 0) {
            pulseTick(level);
        }
        LivingEntity target = this.getTarget();
        if (target == null || descending) {
            return;
        }
        int phase = phase();
        if (ticker % (phase == 3 ? 55 : 85) == 0) {
            volley(level, target, phase == 3 ? 5 : 3);
        }
        if (phase >= 2 && ticker % 240 == 120 && pulseLeft == 0) {
            pulseLeft = 60;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 8.0F, 0.4F);
        }
        if (phase >= 2 && ticker % 300 == 200) {
            summonRifts(level, target);
        }
        if (ticker % 140 == 70 && this.distanceToSqr(target) < 400.0D) {
            shockwave(level, 9.0D, 8.0F, 1.4D);
        }
    }

    private void smash(ServerLevel level) {
        if (!Config.BLOCK_DAMAGE.get() || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        AABB b = this.getBoundingBox().inflate(0.5D, 0.0D, 0.5D);
        int broken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(b.minX), Mth.floor(b.minY), Mth.floor(b.minZ),
                Mth.floor(b.maxX), Mth.floor(b.maxY), Mth.floor(b.maxZ))) {
            BlockState state = level.getBlockState(pos);
            float hardness = state.getDestroySpeed(level, pos);
            if (state.isAir() || hardness < 0.0F || hardness > 40.0F) {
                continue;
            }
            level.destroyBlock(pos, false, this);
            if (++broken >= 40) {
                break;
            }
        }
    }

    private void landingSlam(ServerLevel level) {
        shockwave(level, 18.0D, 20.0F, 2.5D);
        if (!Config.BLOCK_DAMAGE.get()) {
            return;
        }
        Vec3 target = riftPos != null ? riftPos : this.position().add(0.0D, 90.0D, 0.0D);
        RandomSource r = level.random;
        for (int i = 0; i < 160; i++) {
            double angle = r.nextDouble() * Math.PI * 2.0D;
            double dist = 2.0D + r.nextDouble() * 9.0D;
            BlockPos pos = BlockPos.containing(getX() + Math.cos(angle) * dist, getY() - 1.0D - r.nextInt(2), getZ() + Math.sin(angle) * dist);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
                continue;
            }
            boolean plain = state.getFluidState().isEmpty() && !state.hasBlockEntity();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
            if (plain) {
                FlyingBlockEntity.spawnPull(level, pos, state, target);
            }
        }
    }

    private void shockwave(ServerLevel level, double radius, float damage, double push) {
        AABB box = this.getBoundingBox().inflate(radius, 3.0D, radius);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, x -> x != this && !(x instanceof RiftColossusEntity) && !x.isSpectator())) {
            Vec3 away = e.position().subtract(this.position());
            double dist = Math.max(away.horizontalDistance(), 0.5D);
            if (dist > radius) {
                continue;
            }
            e.hurt(level.damageSources().mobAttack(this), damage);
            e.setDeltaMovement(e.getDeltaMovement().add(away.x / dist * push, 0.7D, away.z / dist * push));
            e.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 0.5D, getZ(), 2, radius * 0.2D, 0.2D, radius * 0.2D, 0.0D);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.3D, getZ(), 80, radius * 0.4D, 0.2D, radius * 0.4D, 0.15D);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 6.0F, 0.6F);
        scream();
    }

    private void volley(ServerLevel level, LivingEntity target, int count) {
        Vec3 origin = new Vec3(getX(), getY() + getBbHeight() * 0.72D, getZ());
        double dx = target.getX() - origin.x;
        double dy = target.getEyeY() - origin.y;
        double dz = target.getZ() - origin.z;
        for (int i = 0; i < count; i++) {
            double angle = (i - (count - 1) / 2.0D) * 0.14D;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            WitherSkull skull = new WitherSkull(level, this, dx * cos - dz * sin, dy, dx * sin + dz * cos);
            skull.setPos(origin.x, origin.y, origin.z);
            skull.setDangerous(level.random.nextFloat() < 0.2F);
            level.addFreshEntity(skull);
        }
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 4.0F, 0.6F);
        scream();
    }

    private void pulseTick(ServerLevel level) {
        pulseLeft--;
        scream();
        Vec3 c = this.position().add(0.0D, getBbHeight() * 0.5D, 0.0D);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.distanceToSqr(this) > 2500.0D) {
                continue;
            }
            Vec3 d = c.subtract(p.position());
            double dist = d.length();
            if (dist < 1.0D) {
                continue;
            }
            double strength = 0.12D * (Stability.has(p) ? 0.5D : 1.0D);
            p.setDeltaMovement(p.getDeltaMovement().add(d.scale(strength / dist)));
            p.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 20, 4.0D, 4.0D, 4.0D, 0.3D);
        if (pulseLeft == 0) {
            shockwave(level, 14.0D, 14.0F, 2.0D);
        }
    }

    private void summonRifts(ServerLevel level, LivingEntity target) {
        RandomSource r = level.random;
        for (int i = 0; i < 3; i++) {
            SmallRiftEntity.spawn(level, new Vec3(target.getX() + (r.nextDouble() - 0.5D) * 10.0D,
                    target.getY() + 1.5D, target.getZ() + (r.nextDouble() - 0.5D) * 10.0D), 500);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            target.setDeltaMovement(target.getDeltaMovement().add(0.0D, 0.8D, 0.0D));
            target.hurtMarked = true;
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide && fromRift) {
            StoryManager.onBossDefeated((ServerLevel) this.level());
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.DROWN) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        bossEvent.setName(this.getDisplayName());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENDER_DRAGON_GROWL;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.IRON_GOLEM_STEP, 2.0F, 0.5F);
    }

    @Override
    protected float getSoundVolume() {
        return 3.0F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FromRift", fromRift);
        tag.putBoolean("Descending", descending);
        tag.putInt("Form", getForm());
        if (riftPos != null) {
            tag.putDouble("RiftX", riftPos.x);
            tag.putDouble("RiftY", riftPos.y);
            tag.putDouble("RiftZ", riftPos.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        fromRift = tag.getBoolean("FromRift");
        descending = tag.getBoolean("Descending");
        setForm(tag.getInt("Form"));
        this.formT = this.formTO = getForm() == 1 ? 1.0F : 0.0F;
        if (tag.contains("RiftX")) {
            riftPos = new Vec3(tag.getDouble("RiftX"), tag.getDouble("RiftY"), tag.getDouble("RiftZ"));
        }
        if (this.hasCustomName()) {
            bossEvent.setName(this.getDisplayName());
        }
    }
}
