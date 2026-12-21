package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.BlackHoleEntity;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.RiftColossusEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = CatastrophesMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class CameraShake {
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        double best = 0.0D;
        for (Entity e : mc.level.entitiesForRendering()) {
            double strength = 0.0D;
            double dist = e.distanceTo(mc.player);
            if (e instanceof BlackHoleEntity hole) {
                double range = hole.getSize() * 7.0D + 14.0D;
                if (dist < range) {
                    strength = (1.0D - dist / range) * (0.6D + hole.getSize() * 0.12D);
                }
            } else if (e instanceof GiantRiftEntity rift) {
                if (dist < 140.0D && rift.getSize() > 5.0F) {
                    strength = (1.0D - dist / 140.0D) * 0.9D;
                }
            } else if (e instanceof RiftColossusEntity) {
                if (dist < 40.0D) {
                    strength = (1.0D - dist / 40.0D) * 0.7D;
                }
            }
            best = Math.max(best, strength);
        }
        best = Math.max(best, FxOverlay.shake());
        if (best <= 0.01D) {
            return;
        }
        float t = mc.player.tickCount + (float) event.getPartialTick();
        float k = (float) Math.min(best, 3.0D);
        event.setYaw(event.getYaw() + Mth.sin(t * 1.7F) * k * 0.9F);
        event.setPitch(event.getPitch() + Mth.cos(t * 2.3F) * k * 0.7F);
        event.setRoll(event.getRoll() + Mth.sin(t * 1.1F) * k * 0.8F);
    }
}
