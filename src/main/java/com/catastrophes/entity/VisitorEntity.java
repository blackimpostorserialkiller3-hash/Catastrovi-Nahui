package com.catastrophes.entity;

import com.catastrophes.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class VisitorEntity extends PathfinderMob {
    public static final int VARIANTS = 4;

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(VisitorEntity.class, EntityDataSerializers.INT);

    private boolean gaveGift;
    private int leaveTimer = -1;
    private int age;

    public VisitorEntity(EntityType<? extends VisitorEntity> type, Level level) {
        super(type, level);
        this.entityData.set(DATA_VARIANT, this.random.nextInt(VARIANTS));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D);
    }

    public int getVariant() {
        return this.entityData.get(DATA_VARIANT);
    }

    public void setVariant(int variant) {
        this.entityData.set(DATA_VARIANT, Math.floorMod(variant, VARIANTS));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_VARIANT, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.catastrophes.visitor." + getVariant());
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            if (this.random.nextInt(6) == 0) {
                this.level().addParticle(ParticleTypes.REVERSE_PORTAL,
                        getX() + (random.nextDouble() - 0.5D) * 0.8D, getY() + random.nextDouble() * 1.8D, getZ() + (random.nextDouble() - 0.5D) * 0.8D,
                        0.0D, 0.05D, 0.0D);
            }
            return;
        }
        age++;
        if (leaveTimer > 0) {
            leaveTimer--;
            if (leaveTimer == 0) {
                glitchOut();
            }
        }
        if (age > 6000) {
            glitchOut();
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (gaveGift) {
            player.displayClientMessage(Component.translatable("chat.catastrophes.visitor.repeat"), true);
            return InteractionResult.CONSUME;
        }
        gaveGift = true;
        leaveTimer = 120;
        ServerLevel level = (ServerLevel) this.level();
        long day = level.getDayTime() / 24000L;
        int bracket = day <= 1 ? 0 : day <= 3 ? 1 : day <= 5 ? 2 : day <= 6 ? 3 : 4;
        player.sendSystemMessage(Component.translatable("chat.catastrophes.visitor", this.getName(),
                Component.translatable("story.catastrophes.visitor.line" + bracket)));
        ItemStack shards = new ItemStack(ModItems.REALITY_SHARD.get(), 1 + this.random.nextInt(2));
        if (!player.getInventory().add(shards)) {
            player.drop(shards, false);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide) {
            glitchOut();
        }
        return false;
    }

    private void glitchOut() {
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.0D, getZ(), 40, 0.4D, 0.8D, 0.4D, 0.3D);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 0.5F);
        }
        this.discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Variant", getVariant());
        tag.putBoolean("Gift", gaveGift);
        tag.putInt("Age", age);
        tag.putInt("Leave", leaveTimer);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVariant(tag.getInt("Variant"));
        gaveGift = tag.getBoolean("Gift");
        age = tag.getInt("Age");
        leaveTimer = tag.contains("Leave") ? tag.getInt("Leave") : -1;
    }
}
