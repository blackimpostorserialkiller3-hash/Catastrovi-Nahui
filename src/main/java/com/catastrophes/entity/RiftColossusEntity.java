package com.catastrophes.entity;

import com.catastrophes.Config;
import com.catastrophes.battle.BattleManager;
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
    private static final EntityDataAccessor<Integer> BATTLE_PHASE =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIMATION =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIMATION_TICKS =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIMATION_DURATION =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BATTLE_VISUAL_STAGE =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> EVOLUTION_RAGE =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ADAPTATION_MODE =
            SynchedEntityData.defineId(RiftColossusEntity.class, EntityDataSerializers.INT);

    public static final int ADAPT_BALANCED = 0;
    public static final int ADAPT_RANGED = 1;
    public static final int ADAPT_CLOSE = 2;
    public static final int ADAPT_MOBILE = 3;

    public static final int ANIM_NONE = 0;
    public static final int ANIM_INTRO = 1;
    public static final int ANIM_ROAR = 2;
    public static final int ANIM_SLAM = 3;
    public static final int ANIM_BEAM = 4;
    public static final int ANIM_PHASE_SHIFT = 5;
    public static final int ANIM_COLLAPSE = 6;
    public static final int ANIM_CAST = 7;
    public static final int ANIM_RIFT_NOVA = 8;
    public static final int ANIM_MIRROR = 9;
    public static final int ANIM_WORLD_FEAST = 10;
    public static final int ANIM_PURSUIT = 11;
    public static final int ANIM_FACE_REVEAL = 12;
    public static final int ANIM_SOUL_CALL = 13;
    public static final int ANIM_REST = 14;
    public static final int ANIM_APOCALYPSE = 15;
    public static final int ANIM_HEARTBEAT = 16;
    public static final int ANIM_OBLIVION = 17;

    private int formCache;
    private float formT;
    private float formTO;
    private float jaw;
    private float jawO;
    private int screamTicks;
    private int animationTicks;
    private int slamTicks;
    private int puppetSingTicks;
    private int puppetActionLane = -1;
    /** Local FNF portrait mood: 0=dominant, 1=neutral, 2=defeated. */
    private int puppetMood = 1;

    private boolean battleControlled;
    private boolean passive;
    private boolean smashBlocks = true;
    private float attackScale = 1.0F;
    private Vec3 hoverCenter;
    private double hoverRadius = 20.0D;
    private int beamTicks;
    private Vec3 beamDir = Vec3.ZERO;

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
        this.entityData.define(BATTLE_PHASE, 1);
        this.entityData.define(ANIMATION, ANIM_NONE);
        this.entityData.define(ANIMATION_TICKS, 0);
        this.entityData.define(ANIMATION_DURATION, 1);
        this.entityData.define(BATTLE_VISUAL_STAGE, -1);
        this.entityData.define(EVOLUTION_RAGE, 0);
        this.entityData.define(ADAPTATION_MODE, ADAPT_BALANCED);
    }

    public int getForm() {
        return this.entityData.get(FORM);
    }

    public int getBattlePhase() {
        return Mth.clamp(this.entityData.get(BATTLE_PHASE), 1, 3);
    }

    public int getBattleVisualStage() {
        return this.entityData.get(BATTLE_VISUAL_STAGE);
    }

    public void setBattleVisualStage(int stage) {
        if (!this.level().isClientSide) {
            this.entityData.set(BATTLE_VISUAL_STAGE, Mth.clamp(stage, -1, 14));
        }
    }

    public int getEvolutionRage() {
        return this.entityData.get(EVOLUTION_RAGE);
    }

    public int getAdaptationMode() {
        return this.entityData.get(ADAPTATION_MODE);
    }

    public int getEvolutionTier() {
        int rage = getEvolutionRage();
        return rage >= 90 ? 4 : (rage >= 70 ? 3 : (rage >= 45 ? 2 : (rage >= 20 ? 1 : 0)));
    }

    public void setEvolutionState(int rage, int adaptationMode) {
        if (this.level().isClientSide) {
            return;
        }
        this.entityData.set(EVOLUTION_RAGE, Mth.clamp(rage, 0, 100));
        this.entityData.set(ADAPTATION_MODE, Mth.clamp(adaptationMode, ADAPT_BALANCED, ADAPT_MOBILE));
    }

    private float getEvolvedAttackScale() {
        if (!battleControlled || !Config.COLOSSUS_EVOLUTION_ENABLED.get()) {
            return attackScale;
        }
        float rage = getEvolutionRage() / 100.0F;
        float rageBonus = 1.0F + rage * Config.COLOSSUS_RAGE_ATTACK_BONUS.get().floatValue();
        float adaptationBonus = 1.0F;
        if (Config.COLOSSUS_ADAPTATION_ENABLED.get()) {
            adaptationBonus = switch (getAdaptationMode()) {
                case ADAPT_RANGED -> 1.08F;
                case ADAPT_CLOSE -> 1.06F;
                case ADAPT_MOBILE -> 1.10F;
                default -> 1.0F;
            };
        }
        return attackScale * rageBonus * adaptationBonus;
    }

    public int getPuppetMood() {
        return puppetMood;
    }

    public void setPuppetMood(int mood) {
        puppetMood = Mth.clamp(mood, 0, 2);
    }

    public void setBattlePhase(int phase) {
        if (!this.level().isClientSide) {
            this.entityData.set(BATTLE_PHASE, Mth.clamp(phase, 1, 3));
        }
    }

    public int getAnimation() {
        return this.entityData.get(ANIMATION);
    }

    public float getAnimationProgress(float partialTick) {
        if (getAnimation() == ANIM_NONE) {
            return 0.0F;
        }
        int duration = Math.max(1, this.entityData.get(ANIMATION_DURATION));
        float remaining = Mth.clamp(this.entityData.get(ANIMATION_TICKS) - partialTick, 0.0F, (float) duration);
        return Mth.clamp(1.0F - remaining / duration, 0.0F, 1.0F);
    }

    /** Starts a network-synchronised, one-shot model animation. */
    public void playAnimation(int animation, int durationTicks) {
        if (this.level().isClientSide) {
            return;
        }
        int duration = Mth.clamp(durationTicks, 1, 20 * 30);
        this.animationTicks = duration;
        this.entityData.set(ANIMATION_DURATION, duration);
        this.entityData.set(ANIMATION_TICKS, duration);
        this.entityData.set(ANIMATION, animation);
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
        double wantX;
        double wantY;
        double wantZ;
        if (hoverCenter != null) {
            double ang = this.tickCount * 0.012D;
            wantX = hoverCenter.x + Math.cos(ang) * hoverRadius;
            wantZ = hoverCenter.z + Math.sin(ang) * hoverRadius;
            wantY = hoverCenter.y;
        } else {
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(getX()), Mth.floor(getZ()));
            wantY = Math.max(ground, target != null ? target.getY() : ground) + 22.0D;
            wantX = getX();
            wantZ = getZ();
            if (target != null) {
                double dx = target.getX() - getX();
                double dz = target.getZ() - getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 1.0E-3D) {
                    double push = Mth.clamp((dist - 26.0D) * 0.6D, -10.0D, 10.0D);
                    wantX = getX() + dx / dist * push;
                    wantZ = getZ() + dz / dist * push;
                }
            }
        }
        Vec3 want = new Vec3(wantX - getX(), wantY - getY(), wantZ - getZ());
        double len = want.length();
        Vec3 desired = len > 1.0E-3D ? want.scale(Math.min(0.5D, len * 0.06D) / len) : Vec3.ZERO;
        this.setDeltaMovement(this.getDeltaMovement().scale(0.8D).add(desired.scale(0.2D)));
        this.fallDistance = 0.0F;
    }

    public void setPassive(boolean value) {
        this.passive = value;
        if (value) {
            this.setTarget(null);
            this.getNavigation().stop();
        }
    }

    public boolean isPassive() {
        return passive;
    }

    public void setSmashBlocks(boolean value) {
        this.smashBlocks = value;
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(passive ? null : target);
    }

    public void setBattleControlled(boolean value) {
        this.battleControlled = value;
    }

    public boolean isBattleControlled() {
        return battleControlled;
    }

    public void setAttackScale(float scale) {
        this.attackScale = scale;
    }

    public void setHoverCenter(Vec3 center, double radius) {
        this.hoverCenter = center;
        this.hoverRadius = radius;
    }

    public void roar() {
        scream();
        playAnimation(ANIM_ROAR, 30);
        this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 10.0F, 0.35F);
    }

    /** Client-only puppet used by the FNF screen: advances its own form, vocals and mouth animation. */
    public void puppetTick(boolean open) {
        puppetTick(open, 0);
    }

    public void puppetTick(boolean open, int lane) {
        this.tickCount++;
        formTO = formT;
        float formGoal = this.getForm() == 1 ? 1.0F : 0.0F;
        float formDelta = Mth.clamp(formGoal - formT, -0.035F, 0.035F);
        formT += formDelta;
        if (open) {
            puppetSingTicks = 10;
            puppetActionLane = Mth.clamp(lane, 0, 3);
        } else if (puppetSingTicks > 0) {
            puppetSingTicks--;
            if (puppetSingTicks == 0) {
                puppetActionLane = -1;
            }
        }
        jawO = jaw;
        float idleJaw = 0.12F + 0.1F * Mth.sin(this.tickCount * 0.17F);
        float moodJaw = puppetMood == 0 ? 0.42F : (puppetMood == 2 ? 0.02F : idleJaw);
        float goal = open ? 1.0F : moodJaw;
        jaw += (goal - jaw) * 0.35F;
    }

    public float getPuppetSingAmount(float partialTick) {
        return Mth.clamp((puppetSingTicks - partialTick) / 10.0F, 0.0F, 1.0F);
    }

    public int getPuppetActionLane() {
        return puppetActionLane;
    }

    public void setFormNow(int form) {
        setForm(form);
        this.formT = this.formTO = form == 1 ? 1.0F : 0.0F;
    }

    public boolean fromRift() {
        return fromRift;
    }

    public void forceFromRift() {
        this.fromRift = true;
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
        if (this.level().isClientSide && this.tickCount % 3 == 0
                && this.level().getNearestPlayer(getX(), getY(), getZ(), 96.0D, false) != null) {
            RandomSource r = this.random;
            for (int i = 0; i < 2; i++) {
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
        if (animationTicks > 0) {
            animationTicks--;
            this.entityData.set(ANIMATION_TICKS, animationTicks);
            if (animationTicks == 0) {
                this.entityData.set(ANIMATION, ANIM_NONE);
            }
        }
        if (passive && this.getForm() == 0) {
            this.getNavigation().stop();
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
        }
        if (!battleControlled) {
            bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        }
        ServerLevel level = (ServerLevel) this.level();
        if (screamTicks > 0) {
            screamTicks--;
        }
        boolean screaming = screamTicks > 0;
        if (this.entityData.get(SCREAM) != screaming) {
            this.entityData.set(SCREAM, screaming);
        }
        if (!battleControlled && !descending && this.getForm() == 0 && phase() == 3) {
            setForm(1);
            this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 10.0F, 0.3F);
            scream();
        }
        if (this.getForm() == 1 && !descending) {
            hover(level, this.getTarget());
        } else if (this.isNoGravity() && this.getForm() == 0) {
            this.setNoGravity(false);
        }
        if (descending && this.onGround()) {
            descending = false;
            landingSlam(level);
            if (fromRift && Config.BATTLE_ENABLED.get()) {
                BattleManager.begin(level, this);
            }
        }
        if (ticker % 8 == 0 && this.getForm() == 0 && smashBlocks && !passive) {
            smash(level);
        }
        if (pulseLeft > 0) {
            pulseTick(level);
        }
        LivingEntity target = this.getTarget();
        if (target == null || descending) {
            return;
        }
        float combatScale = getEvolvedAttackScale();
        if (combatScale <= 0.0F) {
            return;
        }
        int phase = battleControlled ? getBattlePhase() : phase();
        int tier = battleControlled ? getEvolutionTier() : 0;
        int adaptation = battleControlled ? getAdaptationMode() : ADAPT_BALANCED;
        int baseVolley = phase == 1 ? 110 : (phase == 2 ? 78 : 52);
        int volleyEvery = Math.max(14, (int) (baseVolley / combatScale));
        if (ticker % volleyEvery == 0) {
            int count = phase == 1 ? 3 : (phase == 2 ? 5 : 7);
            if (tier >= 2) count++;
            if (tier >= 4) count++;
            if (adaptation == ADAPT_RANGED && phase >= 2) count++;
            volley(level, target, Math.min(10, count + (combatScale > 1.5F ? 2 : 0)));
        }
        int pulseBase = phase == 3 ? 180 : 240;
        if (adaptation == ADAPT_CLOSE) pulseBase = (int) (pulseBase * 0.80F);
        if (tier >= 3) pulseBase = (int) (pulseBase * 0.88F);
        int pulsePeriod = Math.max(55, (int) (pulseBase / combatScale));
        if (phase >= 2 && ticker % pulsePeriod == pulsePeriod / 2 && pulseLeft == 0) {
            pulseLeft = tier >= 3 ? 66 : 60;
            playAnimation(ANIM_RIFT_NOVA, pulseLeft);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 8.0F, 0.4F);
        }
        int riftBase = adaptation == ADAPT_MOBILE ? 230 : (adaptation == ADAPT_RANGED ? 260 : 300);
        if (tier >= 3) riftBase -= 20;
        int riftPeriod = Math.max(90, (int) (riftBase / combatScale));
        if (phase >= 2 && ticker % riftPeriod == riftPeriod / 2) {
            summonRifts(level, target);
        }
        if (slamTicks > 0) {
            slamTicks--;
            if (slamTicks == 0) {
                shockwave(level, phase >= 3 ? 13.0D : 9.0D, phase >= 3 ? 13.0F : 8.0F, phase >= 3 ? 2.0D : 1.4D);
            }
        } else {
            int slamPeriod = Math.max(92, 140 - tier * 10);
            if (this.getForm() == 0 && ticker % slamPeriod == slamPeriod / 2 && this.distanceToSqr(target) < 400.0D) {
                slamTicks = 24;
                playAnimation(ANIM_SLAM, slamTicks);
                level.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 5.0F, 0.55F);
            }
        }
        if (this.getForm() == 1) {
            int beamPeriod = Math.max(72, (int) (200 / combatScale));
            if (beamTicks == 0 && ticker % beamPeriod == beamPeriod / 2) {
                beamTicks = tier >= 3 ? 58 : 50;
                scream();
                playAnimation(ANIM_BEAM, beamTicks);
                level.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 8.0F, 0.5F);
            }
            if (beamTicks > 0) {
                beamTick(level, target);
            }
        }
    }

    private Vec3 eyePos() {
        return new Vec3(getX(), getY() + (this.getForm() == 1 ? 8.5D : 8.0D), getZ());
    }

    private void beamTick(ServerLevel level, LivingEntity target) {
        beamTicks--;
        Vec3 eye = eyePos();
        if (beamTicks > 20) {
            beamDir = target.getEyePosition().subtract(eye).normalize();
        }
        boolean firing = beamTicks <= 20;
        if (beamTicks % 2 == 0) {
            for (int i = 2; i < 70; i += 4) {
                Vec3 p = eye.add(beamDir.scale(i));
                level.sendParticles(firing ? ParticleTypes.END_ROD : ParticleTypes.PORTAL, p.x, p.y, p.z, 1, 0.1D, 0.1D, 0.1D, 0.0D);
            }
        }
        if (!firing) {
            return;
        }
        AABB box = new AABB(eye, eye.add(beamDir.scale(70.0D))).inflate(2.5D);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, x -> x != this && !(x instanceof RiftColossusEntity))) {
            Vec3 rel = e.position().add(0.0D, e.getBbHeight() / 2.0D, 0.0D).subtract(eye);
            double along = rel.dot(beamDir);
            if (along < 0.0D || along > 70.0D) {
                continue;
            }
            double off = rel.subtract(beamDir.scale(along)).length();
            if (off < 2.2D && e.tickCount % 5 == 0) {
                e.hurt(level.damageSources().magic(), 7.0F);
            }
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
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.3D, getZ(), 40, radius * 0.4D, 0.2D, radius * 0.4D, 0.15D);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 6.0F, 0.6F);
        scream();
    }

    private void volley(ServerLevel level, LivingEntity target, int count) {
        playAnimation(ANIM_CAST, 14);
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
        if (pulseLeft % 3 == 0) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 20, 4.0D, 4.0D, 4.0D, 0.3D);
        }
        if (pulseLeft == 0) {
            shockwave(level, 14.0D, 14.0F, 2.0D);
        }
    }

    private void summonRifts(ServerLevel level, LivingEntity target) {
        RandomSource r = level.random;
        int phase = battleControlled ? getBattlePhase() : phase();
        int desired = phase >= 3 ? 5 : 3;
        if (getAdaptationMode() == ADAPT_MOBILE || getEvolutionTier() >= 3) {
            desired++;
        }
        desired = Math.min(6, desired);
        int active = level.getEntitiesOfClass(SmallRiftEntity.class,
                new AABB(target.blockPosition()).inflate(24.0D)).size();
        int count = Math.min(desired, Math.max(0, 8 - active));
        int riftType = phase >= 3 ? 3 : (phase == 2 ? 1 : 0);
        for (int i = 0; i < count; i++) {
            SmallRiftEntity.spawn(level, new Vec3(target.getX() + (r.nextDouble() - 0.5D) * 14.0D,
                    target.getY() + 1.5D, target.getZ() + (r.nextDouble() - 0.5D) * 14.0D), 420, riftType);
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
        if (!battleControlled) {
            bossEvent.addPlayer(player);
        }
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
