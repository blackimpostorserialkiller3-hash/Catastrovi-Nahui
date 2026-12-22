package com.catastrophes.entity;

import com.catastrophes.Config;
import com.catastrophes.registry.ModEntities;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class FlyingBlockEntity extends Entity {
    public static final int MODE_PULL = 0;
    public static final int MODE_LIFT = 1;
    public static final int MODE_SILENCE_DRIFT = 2;

    private static final AtomicInteger COUNT = new AtomicInteger();

    private static final EntityDataAccessor<BlockState> DATA_STATE =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DRIFT =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TX =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TY =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TZ =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DRIFT_X =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DRIFT_Y =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DRIFT_Z =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DRIFT_PHASE =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_DRIFT_LIFETIME =
            SynchedEntityData.defineId(FlyingBlockEntity.class, EntityDataSerializers.INT);

    private Vec3 vel = Vec3.ZERO;
    private int liftTicksLeft;
    private boolean counted;

    public FlyingBlockEntity(EntityType<? extends FlyingBlockEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static int count() {
        return COUNT.get();
    }

    public static void resetCount() {
        COUNT.set(0);
    }

    public static boolean hasRoom(int needed) {
        return COUNT.get() + needed <= Config.MAX_FLYING_BLOCKS.get();
    }

    public static boolean spawnPull(ServerLevel level, BlockPos pos, BlockState state, Vec3 target) {
        if (!hasRoom(1)) {
            return false;
        }
        FlyingBlockEntity e = ModEntities.FLYING_BLOCK.get().create(level);
        if (e == null) {
            return false;
        }
        e.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        e.entityData.set(DATA_STATE, state);
        e.entityData.set(DATA_MODE, MODE_PULL);
        e.entityData.set(DATA_TX, (float) target.x);
        e.entityData.set(DATA_TY, (float) target.y);
        e.entityData.set(DATA_TZ, (float) target.z);
        level.addFreshEntity(e);
        return true;
    }

    public static boolean spawnSilenceDrift(ServerLevel level, Vec3 position, BlockState state,
                                            Vec3 drift, float phase, int lifetime) {
        if (!hasRoom(1)) return false;
        FlyingBlockEntity e = ModEntities.FLYING_BLOCK.get().create(level);
        if (e == null) return false;
        e.setPos(position.x, position.y, position.z);
        e.entityData.set(DATA_STATE, state);
        e.entityData.set(DATA_MODE, MODE_SILENCE_DRIFT);
        e.entityData.set(DATA_DRIFT_X, (float) drift.x);
        e.entityData.set(DATA_DRIFT_Y, (float) drift.y);
        e.entityData.set(DATA_DRIFT_Z, (float) drift.z);
        e.entityData.set(DATA_DRIFT_PHASE, phase);
        e.entityData.set(DATA_DRIFT_LIFETIME, Math.max(0, lifetime));
        level.addFreshEntity(e);
        return true;
    }

    public static boolean spawnLift(ServerLevel level, BlockPos pos, BlockState state, int ticks, int driftX, int driftZ) {
        if (!hasRoom(1)) {
            return false;
        }
        FlyingBlockEntity e = ModEntities.FLYING_BLOCK.get().create(level);
        if (e == null) {
            return false;
        }
        e.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        e.entityData.set(DATA_STATE, state);
        e.entityData.set(DATA_MODE, MODE_LIFT);
        e.entityData.set(DATA_DRIFT, (driftX + 1) + (driftZ + 1) * 3);
        e.liftTicksLeft = ticks;
        level.addFreshEntity(e);
        return true;
    }

    public BlockState getBlockState() {
        return this.entityData.get(DATA_STATE);
    }

    public boolean isLifting() {
        return this.entityData.get(DATA_MODE) == MODE_LIFT;
    }

    public boolean isSilenceDrift() {
        return this.entityData.get(DATA_MODE) == MODE_SILENCE_DRIFT;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_STATE, Blocks.STONE.defaultBlockState());
        this.entityData.define(DATA_MODE, MODE_PULL);
        this.entityData.define(DATA_DRIFT, 4);
        this.entityData.define(DATA_TX, 0.0F);
        this.entityData.define(DATA_TY, 0.0F);
        this.entityData.define(DATA_TZ, 0.0F);
        this.entityData.define(DATA_DRIFT_X, 0.0F);
        this.entityData.define(DATA_DRIFT_Y, 0.0F);
        this.entityData.define(DATA_DRIFT_Z, 0.0F);
        this.entityData.define(DATA_DRIFT_PHASE, 0.0F);
        this.entityData.define(DATA_DRIFT_LIFETIME, 0);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (!this.level().isClientSide && !counted) {
            counted = true;
            COUNT.incrementAndGet();
        }
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (counted) {
            counted = false;
            COUNT.decrementAndGet();
        }
    }

    @Override
    public void tick() {
        super.tick();
        int mode = this.entityData.get(DATA_MODE);
        if (mode == MODE_LIFT) {
            tickLift();
        } else if (mode == MODE_SILENCE_DRIFT) {
            tickSilenceDrift();
        } else {
            tickPull();
        }
    }

    private void tickSilenceDrift() {
        double phase = this.entityData.get(DATA_DRIFT_PHASE);
        double bob = Math.sin((this.tickCount + phase) * 0.035D) * 0.006D;
        this.setPos(this.getX() + this.entityData.get(DATA_DRIFT_X),
                this.getY() + this.entityData.get(DATA_DRIFT_Y) + bob,
                this.getZ() + this.entityData.get(DATA_DRIFT_Z));
        if (this.level().isClientSide && this.tickCount % 9 == 0) {
            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.ASH,
                    this.getX(), this.getY(), this.getZ(), 0.0D, 0.004D, 0.0D);
        }
        if (!this.level().isClientSide) {
            int lifetime = this.entityData.get(DATA_DRIFT_LIFETIME);
            if (lifetime > 0 && this.tickCount >= lifetime) this.discard();
        }
    }

    private void tickLift() {
        int drift = this.entityData.get(DATA_DRIFT);
        double dx = ((drift % 3) - 1) * 0.125D;
        double dz = ((drift / 3) - 1) * 0.125D;
        this.setPos(this.getX() + dx, this.getY() + 0.125D, this.getZ() + dz);
        if (!this.level().isClientSide) {
            liftTicksLeft--;
            if (liftTicksLeft <= 0) {
                settle();
            }
        }
    }

    private void settle() {
        ServerLevel level = (ServerLevel) this.level();
        BlockPos pos = BlockPos.containing(this.getX(), this.getY() + 0.0625D, this.getZ());
        if (level.isInWorldBounds(pos)) {
            BlockState current = level.getBlockState(pos);
            if (current.isAir() || current.canBeReplaced()) {
                level.setBlock(pos, getBlockState(), 18);
            }
        }
        this.discard();
    }

    private void tickPull() {
        Vec3 target = new Vec3(this.entityData.get(DATA_TX), this.entityData.get(DATA_TY), this.entityData.get(DATA_TZ));
        Vec3 pos = this.position();
        Vec3 d = target.subtract(pos);
        double dist = d.length();
        if (dist < 1.5D) {
            if (!this.level().isClientSide) {
                this.discard();
            }
            return;
        }
        Vec3 dir = d.scale(1.0D / dist);
        Vec3 swirl = new Vec3(-dir.z, 0.12D, dir.x).scale(0.05D * Math.min(1.0D, dist / 8.0D));
        double accel = 0.05D + 1.2D / (dist + 6.0D);
        vel = vel.add(dir.scale(accel)).add(swirl).scale(0.94D);
        double speed = vel.length();
        if (speed > 1.6D) {
            vel = vel.scale(1.6D / speed);
        }
        this.setPos(pos.x + vel.x, pos.y + vel.y, pos.z + vel.z);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        if (this.position().distanceToSqr(x, y, z) > 36.0D) {
            this.setPos(x, y, z);
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
