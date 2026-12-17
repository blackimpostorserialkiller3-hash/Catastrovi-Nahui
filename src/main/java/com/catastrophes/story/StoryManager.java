package com.catastrophes.story;

import com.catastrophes.Config;
import com.catastrophes.entity.FlyingBlockEntity;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.SmallRiftEntity;
import com.catastrophes.entity.VisitorEntity;
import com.catastrophes.registry.ModEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;

public class StoryManager {
    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER) {
            return;
        }
        if (!(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (!Config.STORY_ENABLED.get()) {
            return;
        }
        tick(level);
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        FlyingBlockEntity.resetCount();
    }

    private void tick(ServerLevel level) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return;
        }
        StoryData data = StoryData.get(level);
        if (data.defeated) {
            return;
        }
        long dayTime = level.getDayTime();
        long day = dayTime / 24000L;
        long gameTime = level.getGameTime();
        int riftDay = Config.SMALL_RIFT_DAY.get();
        if (!data.smallRifts) {
            if (day >= riftDay) {
                startSmallRifts(level, data);
            } else if (gameTime % 600L == 0L) {
                visitors(level, players);
            }
            return;
        }
        if (gameTime % Config.SMALL_RIFT_INTERVAL.get() == 0L) {
            smallRifts(level, players);
        }
        if (!data.giant) {
            long trigger = (long) (riftDay + Config.GIANT_RIFT_DELAY_DAYS.get()) * 24000L + 13000L;
            long earliest = data.smallStart + 6000L;
            if (dayTime >= trigger && dayTime >= earliest) {
                openGiant(level, data);
            }
        }
    }

    public static void startSmallRifts(ServerLevel level, StoryData data) {
        data.smallRifts = true;
        data.smallStart = level.getDayTime();
        data.setDirty();
        Messages.title(level, Component.translatable("story.catastrophes.small.title"),
                Component.translatable("story.catastrophes.small.subtitle"));
        for (ServerPlayer player : level.players()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.AMBIENT, 4.0F, 0.5F);
        }
    }

    public static void openGiant(ServerLevel level, StoryData data) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return;
        }
        data.giant = true;
        data.setDirty();
        ServerPlayer anchor = players.get(level.random.nextInt(players.size()));
        GiantRiftEntity.open(level, anchor.position());
    }

    public static void onBossDefeated(ServerLevel level) {
        StoryData data = StoryData.get(level);
        data.defeated = true;
        data.setDirty();
        Messages.title(level, Component.translatable("story.catastrophes.victory.title"),
                Component.translatable("story.catastrophes.victory.subtitle"));
    }

    private void visitors(ServerLevel level, List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            if (player.isSpectator() || level.random.nextDouble() >= Config.VISITOR_CHANCE.get()) {
                continue;
            }
            AABB box = player.getBoundingBox().inflate(90.0D);
            if (level.getEntitiesOfClass(VisitorEntity.class, box).size() >= 2) {
                continue;
            }
            spawnVisitor(level, player);
        }
    }

    public static boolean spawnVisitor(ServerLevel level, ServerPlayer player) {
        RandomSource r = level.random;
        double angle = r.nextDouble() * Math.PI * 2.0D;
        double dist = 18.0D + r.nextDouble() * 10.0D;
        int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
        int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
        if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
            return false;
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinBuildHeight() || !level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) {
            return false;
        }
        VisitorEntity visitor = ModEntities.VISITOR.get().create(level);
        if (visitor == null) {
            return false;
        }
        visitor.moveTo(x + 0.5D, y, z + 0.5D, r.nextFloat() * 360.0F, 0.0F);
        level.addFreshEntity(visitor);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x + 0.5D, y + 1.0D, z + 0.5D, 50, 0.4D, 0.9D, 0.4D, 0.3D);
        level.playSound(null, x + 0.5D, y, z + 0.5D, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 0.6F);
        player.displayClientMessage(Component.translatable("story.catastrophes.visitor.arrive", visitor.getName()), true);
        return true;
    }

    private void smallRifts(ServerLevel level, List<ServerPlayer> players) {
        RandomSource r = level.random;
        for (ServerPlayer player : players) {
            if (player.isSpectator() || r.nextInt(3) == 0) {
                continue;
            }
            AABB box = player.getBoundingBox().inflate(64.0D);
            if (level.getEntitiesOfClass(SmallRiftEntity.class, box).size() >= Config.MAX_SMALL_RIFTS.get()) {
                continue;
            }
            double angle = r.nextDouble() * Math.PI * 2.0D;
            double dist = 6.0D + r.nextDouble() * 22.0D;
            int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
                continue;
            }
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            double y = player.getY() < surface - 8 ? player.getY() + r.nextInt(3) : surface + 1.5D;
            SmallRiftEntity.spawn(level, new Vec3(x + 0.5D, y, z + 0.5D), 700 + r.nextInt(700));
        }
    }
}
