package com.catastrophes.battle;

import com.catastrophes.entity.RiftColossusEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;

/** Forge event glue for the final battle. */
public class BattleEvents {
    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER) {
            return;
        }
        if (!(event.level instanceof ServerLevel level)) {
            return;
        }
        boolean overworld = level.dimension() == Level.OVERWORLD;
        boolean riftDimension = level.dimension() == RiftDimension.KEY;
        if (!overworld && !riftDimension) {
            return;
        }
        if (overworld || riftDimension) {
            ChunkJournal.tickTasks(level);
        }
        if (overworld) {
            ChunkJournal.tickRecording(level);
        }
        if (com.catastrophes.Config.BATTLE_ENABLED.get() || BattleManager.isActive()) {
            BattleManager.tick(level);
        }
        if (riftDimension && SilenceEnding.shouldKeepGhosts()) {
            SilenceEnding.tickAmbient(level);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof RiftColossusEntity c) {
            BattleManager.clampColossusDamage(c, event);
        }
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BattleManager.onPlayerAttack(player, event.getTarget());
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BattleManager.onPlayerDeath(player);
        } else if (event.getEntity().level() instanceof ServerLevel level) {
            BattleManager.onKill(level, event.getEntity(), event.getSource().getEntity());
        }
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BattleManager.onPlayerRespawn(player);
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BattleManager.onLogin(player);
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        BattleManager.onServerStopped();
        SilenceEnding.onServerStopped();
        ChunkJournal.clearTasks();
    }
}
