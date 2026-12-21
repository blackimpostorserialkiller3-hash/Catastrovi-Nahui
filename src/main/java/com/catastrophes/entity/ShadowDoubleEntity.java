package com.catastrophes.entity;

import com.catastrophes.battle.BattleManager;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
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
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A shadow copy of a player: wears the player's gear and adapts to how the player fights. */
public class ShadowDoubleEntity extends Monster {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(ShadowDoubleEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int meleeHits;
    private int rangedHits;
    private int dashCooldown = 60;
    private int shootCooldown = 40;

    public ShadowDoubleEntity(EntityType<? extends ShadowDoubleEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.33D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 0.6D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(OWNER, Optional.empty());
    }

    public Optional<UUID> getOwnerId() {
        return this.entityData.get(OWNER);
    }

    public void copyFrom(ServerPlayer player) {
        this.entityData.set(OWNER, Optional.of(player.getUUID()));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot).copy();
            this.setItemSlot(slot, stack);
            this.setDropChance(slot, 0.0F);
        }
        if (this.getMainHandItem().isEmpty()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        }
        double hp = Math.max(60.0D, player.getMaxHealth() * 3.0D);
        AttributeInstance health = this.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(hp);
        }
        this.setHealth((float) hp);
        this.setCustomName(Component.literal(player.getGameProfile().getName() + " (тень)"));
        this.setCustomNameVisible(false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15D, true));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && source.getEntity() instanceof Player attacker) {
            if (source.getDirectEntity() instanceof Projectile) {
                rangedHits++;
                if (rangedHits > meleeHits + 2) {
                    amount *= 0.45F;
                }
            } else {
                meleeHits++;
                if (meleeHits > rangedHits + 2 && this.random.nextFloat() < 0.35F) {
                    Vec3 away = attacker.position().subtract(this.position()).normalize();
                    attacker.setDeltaMovement(attacker.getDeltaMovement().add(away.x * 0.9D, 0.35D, away.z * 0.9D));
                    attacker.hurtMarked = true;
                    this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.7F);
                    ((ServerLevel) this.level()).sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.0D, getZ(), 12, 0.3D, 0.5D, 0.3D, 0.2D);
                    return false;
                }
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide) {
            if (this.random.nextInt(3) == 0) {
                this.level().addParticle(ParticleTypes.SQUID_INK, getX() + (random.nextDouble() - 0.5D) * 0.6D,
                        getY() + random.nextDouble() * 1.8D, getZ() + (random.nextDouble() - 0.5D) * 0.6D, 0.0D, 0.02D, 0.0D);
            }
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null) {
            return;
        }
        double dist = this.distanceTo(target);
        if (dashCooldown > 0) {
            dashCooldown--;
        } else if (dist > 7.0D && dist < 40.0D && this.onGround()) {
            Vec3 dir = target.position().subtract(this.position()).normalize();
            this.setDeltaMovement(dir.x * 1.2D, 0.35D, dir.z * 1.2D);
            this.hurtMarked = true;
            dashCooldown = rangedHits > meleeHits ? 30 : 70;
        }
        if (shootCooldown > 0) {
            shootCooldown--;
        } else if (dist > 5.0D && dist < 32.0D && this.getMainHandItem().is(Items.BOW) || rangedPlayer() && dist > 5.0D && dist < 32.0D) {
            shoot(target);
            shootCooldown = 28;
        }
    }

    private boolean rangedPlayer() {
        return rangedHits > meleeHits + 1;
    }

    private void shoot(LivingEntity target) {
        Arrow arrow = new Arrow(this.level(), this);
        double dx = target.getX() - getX();
        double dy = target.getEyeY() - arrow.getY() - 0.2D;
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + flat * 0.18D, dz, 1.8F, 3.0F);
        arrow.setBaseDamage(5.0D);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        this.level().addFreshEntity(arrow);
        this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 0.8F);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.0D, getZ(), 40, 0.4D, 0.8D, 0.4D, 0.05D);
            level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1.0D, getZ(), 30, 0.4D, 0.8D, 0.4D, 0.1D);
            BattleManager.onDoubleDied(level, this);
        }
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        this.getOwnerId().ifPresent(id -> tag.putUUID("Owner", id));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) {
            this.entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        }
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return target instanceof Player && super.canAttack(target);
    }

    @Override
    protected void dropAllDeathLoot(DamageSource source) {
    }

    @Override
    public boolean isPreventingPlayerRest(Player player) {
        return false;
    }

    public boolean isShadowOf(Entity entity) {
        return this.getOwnerId().map(id -> id.equals(entity.getUUID())).orElse(false);
    }
}
