package com.catastrophes.effect;

import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public class RiftSicknessEffect extends MobEffect {
    public RiftSicknessEffect() {
        super(MobEffectCategory.HARMFUL, 0x7A1FD6);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 30 == 0;
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) {
            return;
        }
        RandomSource r = entity.getRandom();
        if (r.nextInt(3) == 0) {
            entity.randomTeleport(
                    entity.getX() + (r.nextDouble() - 0.5D) * 6.0D,
                    entity.getY() + (r.nextDouble() - 0.5D) * 2.0D,
                    entity.getZ() + (r.nextDouble() - 0.5D) * 6.0D,
                    true);
        }
        if (r.nextInt(4) == 0) {
            entity.hurt(entity.damageSources().magic(), 1.0F + amplifier);
        }
    }
}
