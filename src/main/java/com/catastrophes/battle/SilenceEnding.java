package com.catastrophes.battle;

import com.catastrophes.Config;
import com.catastrophes.entity.FlyingBlockEntity;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.RiftColossusEntity;
import com.catastrophes.entity.SmallRiftEntity;
import com.catastrophes.entity.VisitorEntity;
import com.catastrophes.net.ModNetwork;
import com.catastrophes.net.Packets;
import com.catastrophes.registry.ModEntities;
import com.catastrophes.registry.ModItems;
import com.catastrophes.story.Messages;
import com.catastrophes.story.StoryData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * The bad ending: the world is really erased, the players become grey ghosts and meet the Hunter, who offers a rollback
 * to day 0 (only for the chunks the players have loaded).
 */
final class SilenceEnding {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DEAD_TAG = "CatastrophesSilenceDead";
    private static final String DEAD_AGE = "CatastrophesSilenceAge";
    private static final String DEAD_PHASE = "CatastrophesSilencePhase";
    private static final String DEAD_X = "CatastrophesSilenceX";
    private static final String DEAD_Y = "CatastrophesSilenceY";
    private static final String DEAD_Z = "CatastrophesSilenceZ";

    // Monologue of the Hunter. {name} is replaced on the client with the computer user name.
    private static final String[] MONOLOGUE = {
            "...Я думал, я остался один.",
            "Столько времени я бродил по этой пустоте. Думал — всё, я последний.",
            "А ведь раньше было иначе... Игроки проходили Майнкрафт, качали моды, строили, смеялись. Это было так давно.",
            "И вот приходишь ты, {name}.",
            "Это ведь ты разбудил то, что спало за разломом. Ты. И смотри, что от всего этого осталось.",
            "Но у меня есть то, чего нет у него. Я могу откатить время. К самому началу — только для тех земель, что ты видел.",
            "Ты получишь второй шанс, {name}. Подготовься лучше. Что скажешь?"
    };
    private static final String KEY = "rollback";
    private static final String SPEAKER = "Охотник";

    private static int phase = -1;
    private static long t;
    private static long phaseT;
    private static List<ChunkPos> eraseList = new ArrayList<>();
    private static int eraseIdx;
    private static UUID hunter;
    private static UUID hand;
    private static boolean answered;
    private static boolean answerYes;
    private static boolean choiceSent;
    private static long dayStart;
    private static int line;
    private static BlockPos center = BlockPos.ZERO;

    private SilenceEnding() {
    }

    static boolean busy() {
        return phase >= 0 && phase < 90;
    }

    private static BattleManager.State rt() {
        return BattleManager.state();
    }

    private static void next(int p) {
        phase = p;
        phaseT = 0L;
    }

    // ------------------------------------------------------------------ start

    static void begin(ServerLevel level) {
        BattleManager.State rt = rt();
        if (rt == null) {
            return;
        }
        center = rt.ground;
        t = 0L;
        eraseIdx = 0;
        line = 0;
        answered = false;
        choiceSent = false;
        hunter = null;
        hand = null;
        BattleData d = BattleData.get(level);
        d.erased = true;
        d.erasedAt = level.getGameTime();
        d.setDirty();
        ChunkJournal.deleteDir(ChunkJournal.erased(level));
        Set<ChunkPos> set = new HashSet<>();
        int r = Config.ERASE_RADIUS.get();
        addAround(set, center, r);
        addAround(set, rt.arena.start, 40);
        addAround(set, rt.arena.finish, 56);
        addAround(set, rt.arena.quiet, 40);
        eraseList = new ArrayList<>(set);
        eraseList.sort(Comparator.comparingDouble(p -> {
            double dx = p.getMiddleBlockX() - center.getX();
            double dz = p.getMiddleBlockZ() - center.getZ();
            return dx * dx + dz * dz;
        }));
        BattleManager.music("", 3);
        BattleManager.fx("flash", 40, 1.0F);
        BattleManager.fx("shake", 100, 3.0F);
        BattleManager.say("Колосс", "Тишина.", 80);
        RiftColossusEntity c = null;
        Entity e = rt.colossus == null ? null : level.getEntity(rt.colossus);
        if (e instanceof RiftColossusEntity rc) {
            c = rc;
            c.roar();
            c.setInvulnerable(true);
            c.setPassive(true);
            c.setAttackScale(0.0F);
        }
        for (ServerPlayer p : BattleManager.members()) {
            if (p.isAlive()) {
                ghost(level, p);
            }
        }
        next(0);
    }

    private static void addAround(Set<ChunkPos> set, BlockPos c, int radius) {
        int cx0 = (c.getX() - radius) >> 4;
        int cx1 = (c.getX() + radius) >> 4;
        int cz0 = (c.getZ() - radius) >> 4;
        int cz1 = (c.getZ() + radius) >> 4;
        for (int x = cx0; x <= cx1; x++) {
            for (int z = cz0; z <= cz1; z++) {
                double dx = (x * 16 + 8) - c.getX();
                double dz = (z * 16 + 8) - c.getZ();
                if (dx * dx + dz * dz <= (radius + 11.0D) * (radius + 11.0D)) {
                    set.add(new ChunkPos(x, z));
                }
            }
        }
    }

    // ------------------------------------------------------------------ ghosts

    private static String ghostKey(ServerPlayer p) {
        return "ghost:" + p.getUUID();
    }

    private static String ghostStateKey(ServerPlayer p) {
        return "ghost_state:" + p.getUUID();
    }

    private static void ghost(ServerLevel level, ServerPlayer p) {
        BattleData d = BattleData.get(level);
        String key = ghostKey(p);
        String stateKey = ghostStateKey(p);
        if (!d.stash.contains(key)) {
            ListTag list = new ListTag();
            p.getInventory().save(list);
            d.stash.put(key, list);
        }
        if (!d.stash.contains(stateKey)) {
            net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
            saved.putInt("GameMode", p.gameMode.getGameModeForPlayer().getId());
            saved.putBoolean("NoGravity", p.isNoGravity());
            saved.putBoolean("MayFly", p.getAbilities().mayfly);
            saved.putBoolean("Flying", p.getAbilities().flying);
            saved.putBoolean("Invulnerable", p.getAbilities().invulnerable);
            saved.putBoolean("Instabuild", p.getAbilities().instabuild);
            saved.putFloat("FlyingSpeed", p.getAbilities().getFlyingSpeed());
            BattleManager.State battle = rt();
            if (battle != null) {
                Vec3 home = battle.originPositions.getOrDefault(p.getUUID(), p.position());
                saved.putString("OriginDimension", battle.returnLevel.dimension().location().toString());
                saved.putDouble("OriginX", home.x);
                saved.putDouble("OriginY", home.y);
                saved.putDouble("OriginZ", home.z);
                saved.putFloat("OriginYaw", battle.originYaw.getOrDefault(p.getUUID(), p.getYRot()));
                saved.putFloat("OriginPitch", battle.originPitch.getOrDefault(p.getUUID(), p.getXRot()));
            }
            d.stash.put(stateKey, saved);
        }
        d.setDirty();
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.setGameMode(GameType.ADVENTURE);
        p.setNoGravity(true);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.getAbilities().invulnerable = true;
        p.getAbilities().setFlyingSpeed(0.085F);
        p.onUpdateAbilities();
        p.setHealth(p.getMaxHealth());
        p.teleportTo(level, center.getX() + 0.5D, center.getY() + 14.0D, center.getZ() + 0.5D, p.getYRot(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        p.hurtMarked = true;
        ModNetwork.send(p, new Packets.Fx("ghost_on", 1, 1.0F));
    }

    static void onRespawn(ServerPlayer p) {
        if (phase < 0 || phase >= 90 || BattleManager.state() == null) {
            return;
        }
        ghost(BattleManager.state().level, p);
    }

    private static void unghost(ServerLevel level, ServerPlayer p, boolean returnItems) {
        BattleData d = BattleData.get(level);
        String key = ghostKey(p);
        String stateKey = ghostStateKey(p);
        net.minecraft.nbt.CompoundTag saved = d.stash.getCompound(stateKey);
        GameType oldMode = saved.contains("GameMode")
                ? GameType.byId(saved.getInt("GameMode")) : GameType.SURVIVAL;
        p.setGameMode(oldMode);
        p.setNoGravity(saved.getBoolean("NoGravity"));
        p.getAbilities().mayfly = saved.getBoolean("MayFly");
        p.getAbilities().flying = saved.getBoolean("Flying");
        p.getAbilities().invulnerable = saved.getBoolean("Invulnerable");
        p.getAbilities().instabuild = saved.getBoolean("Instabuild");
        p.getAbilities().setFlyingSpeed(saved.contains("FlyingSpeed") ? saved.getFloat("FlyingSpeed") : 0.05F);
        p.onUpdateAbilities();
        ModNetwork.send(p, new Packets.Fx("ghost_off", 1, 1.0F));
        if (d.stash.contains(key)) {
            if (returnItems) p.getInventory().load(d.stash.getList(key, 10));
            d.stash.remove(key);
        }
        if (returnItems && saved.contains("OriginDimension")) {
            ResourceLocation dimension = ResourceLocation.tryParse(saved.getString("OriginDimension"));
            if (dimension != null) {
                ServerLevel home = level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
                if (home != null) {
                    p.teleportTo(home, saved.getDouble("OriginX"), saved.getDouble("OriginY"),
                            saved.getDouble("OriginZ"), saved.getFloat("OriginYaw"), saved.getFloat("OriginPitch"));
                }
            }
        }
        d.stash.remove(stateKey);
        d.setDirty();
    }

    // ------------------------------------------------------------------ tick

    static void tick(ServerLevel level) {
        BattleManager.State rt = rt();
        if (rt == null || phase < 0) {
            return;
        }
        t++;
        phaseT++;
        for (ServerPlayer p : BattleManager.members()) {
            if (p.isAlive() && p.getAbilities().mayfly && p.getY() < center.getY() - 60.0D) {
                p.teleportTo(level, p.getX(), center.getY() + 14.0D, p.getZ(), p.getYRot(), p.getXRot());
                p.setDeltaMovement(Vec3.ZERO);
                p.fallDistance = 0.0F;
                p.hurtMarked = true;
            }
        }
        if (t % 3L == 0L) tickDeadCreatures(level);
        switch (phase) {
            case 0 -> tickErase(level);
            case 1 -> tickScenery(level, rt);
            case 2 -> tickMonologue(level, rt);
            case 3 -> tickWaiting(level);
            case 4 -> tickYes(level);
            case 5 -> tickRollback(level);
            case 6 -> tickNo(level);
            case 7 -> tickTheEnd(level);
            default -> {
            }
        }
    }

    private static void tickErase(ServerLevel level) {
        for (int i = 0; i < 4 && eraseIdx < eraseList.size(); i++) {
            ChunkPos pos = eraseList.get(eraseIdx++);
            try {
                ChunkJournal.eraseChunk(level, pos);
            } catch (Exception e) {
                // a failed chunk must not stop the ending
            }
        }
        if (eraseIdx % 12 == 0 && eraseIdx > 0) {
            BattleManager.fx("shake", 12, 1.2F);
        }
        if (eraseIdx >= eraseList.size()) {
            AABB box = new AABB(center).inflate(Config.ERASE_RADIUS.get() + 80.0D, 400.0D, Config.ERASE_RADIUS.get() + 80.0D);
            for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) {
                if (e instanceof RiftColossusEntity) {
                    continue;
                }
                e.discard();
            }
            next(1);
            BattleManager.fx("black", 20, 0.6F);
        }
    }

    private static final EntityType<?>[] DEAD = {EntityType.ZOMBIE, EntityType.PIG, EntityType.COW, EntityType.VILLAGER,
            EntityType.SHEEP, EntityType.SKELETON, EntityType.WOLF, EntityType.CHICKEN};

    private static void tickScenery(ServerLevel level, BattleManager.State rt) {
        if (phaseT == 1) {
            RiftColossusEntity c = rt.colossus != null && level.getEntity(rt.colossus) instanceof RiftColossusEntity rc ? rc : null;
            if (c != null) {
                c.discard();
            }
            for (int i = 0; i < 16; i++) {
                double ang = rt.random.nextDouble() * Math.PI * 2.0D;
                double dist = 18.0D + rt.random.nextDouble() * 80.0D;
                int cx = center.getX() + (int) (Math.cos(ang) * dist);
                int cz = center.getZ() + (int) (Math.sin(ang) * dist);
                int cy = center.getY() - 6 + rt.random.nextInt(46);
                blob(rt, cx, cy, cz, 3 + rt.random.nextInt(6));
            }
        }
        if (phaseT == 120) {
            spawnDeadCreatures(level, rt);
            spawnFloatingDebris(level, rt);
        }
        if (phaseT == 200) {
            spawnHunter(level);
        }
        if (phaseT >= 260) {
            line = 0;
            next(2);
        }
    }

    private static void blob(BattleManager.State rt, int cx, int cy, int cz, int radius) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState deep = Blocks.DEEPSLATE.defaultBlockState();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double rr = Math.sqrt(dx * dx + dz * dz) / radius;
                if (rr > 1.0D) {
                    continue;
                }
                int depth = (int) Math.round((1.0D - rr) * radius * 0.9D) + 1;
                for (int dy = 0; dy < depth; dy++) {
                    BlockState s = dy == 0 ? grass : dy < 3 ? dirt : dy < depth - 2 ? stone : deep;
                    rt.bg.set(new BlockPos(cx + dx, cy - dy, cz + dz), s);
                }
            }
        }
    }

    private static void spawnDeadCreatures(ServerLevel level, BattleManager.State rt) {
        ServerScoreboard sb = level.getScoreboard();
        PlayerTeam team = sb.getPlayerTeam("cat_shadows");
        if (team == null) {
            team = sb.addPlayerTeam("cat_shadows");
            team.setColor(ChatFormatting.GRAY);
        }
        for (int i = 0; i < 14; i++) {
            double ang = rt.random.nextDouble() * Math.PI * 2.0D;
            double dist = 6.0D + rt.random.nextDouble() * 60.0D;
            double x = center.getX() + Math.cos(ang) * dist;
            double z = center.getZ() + Math.sin(ang) * dist;
            double y = center.getY() + 4.0D + rt.random.nextInt(30);
            Entity e = DEAD[rt.random.nextInt(DEAD.length)].create(level);
            if (e == null) {
                continue;
            }
            e.moveTo(x, y, z, rt.random.nextFloat() * 360.0F, 0.0F);
            e.setNoGravity(true);
            e.setSilent(true);
            e.setInvulnerable(true);
            e.setGlowingTag(false);
            e.getPersistentData().putBoolean(DEAD_TAG, true);
            e.getPersistentData().putDouble(DEAD_X, x);
            e.getPersistentData().putDouble(DEAD_Y, y);
            e.getPersistentData().putDouble(DEAD_Z, z);
            e.getPersistentData().putDouble(DEAD_PHASE, rt.random.nextDouble() * Math.PI * 2.0D);
            if (e instanceof Mob m) {
                m.setNoAi(true);
                m.setPersistenceRequired();
            }
            level.addFreshEntity(e);
            sb.addPlayerToTeam(e.getScoreboardName(), team);
        }
    }

    private static void spawnFloatingDebris(ServerLevel level, BattleManager.State rt) {
        BlockState[] palette = {
                Blocks.STONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(),
                Blocks.COBBLESTONE.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(),
                Blocks.BLACKSTONE.defaultBlockState()
        };
        for (int i = 0; i < 42 && FlyingBlockEntity.hasRoom(1); i++) {
            double angle = rt.random.nextDouble() * Math.PI * 2.0D;
            double distance = 7.0D + rt.random.nextDouble() * 72.0D;
            double x = center.getX() + Math.cos(angle) * distance;
            double z = center.getZ() + Math.sin(angle) * distance;
            double y = center.getY() + 5.0D + rt.random.nextDouble() * 46.0D;
            Vec3 drift = new Vec3((rt.random.nextDouble() - 0.5D) * 0.026D,
                    0.004D + rt.random.nextDouble() * 0.018D,
                    (rt.random.nextDouble() - 0.5D) * 0.026D);
            FlyingBlockEntity.spawnSilenceDrift(level, new Vec3(x, y, z),
                    palette[rt.random.nextInt(palette.length)], drift,
                    rt.random.nextFloat() * (float) (Math.PI * 2.0D), 0);
        }
    }

    private static void tickDeadCreatures(ServerLevel level) {
        AABB area = new AABB(center).inflate(150.0D, 100.0D, 150.0D);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area,
                entity -> entity.getPersistentData().getBoolean(DEAD_TAG))) {
            var data = mob.getPersistentData();
            int age = data.getInt(DEAD_AGE) + 1;
            data.putInt(DEAD_AGE, age);
            double phase = data.getDouble(DEAD_PHASE);
            Vec3 home = new Vec3(data.getDouble(DEAD_X), data.getDouble(DEAD_Y), data.getDouble(DEAD_Z));
            double wave = age * 0.018D + phase;
            Vec3 target = home.add(Math.sin(wave) * 1.6D,
                    Math.sin(wave * 1.7D) * 0.72D,
                    Math.cos(wave * 0.83D) * 1.6D);
            ServerPlayer nearest = null;
            double nearestSq = 32.0D * 32.0D;
            for (ServerPlayer player : level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                double distance = player.distanceToSqr(mob);
                if (distance < nearestSq) {
                    nearestSq = distance;
                    nearest = player;
                }
            }
            if (nearest != null) {
                Vec3 toward = nearest.position().subtract(mob.position());
                float yaw = (float) Math.toDegrees(Math.atan2(-toward.x, toward.z));
                mob.setYRot(Mth.rotLerp(0.13F, mob.getYRot(), yaw));
                mob.setYBodyRot(mob.getYRot());
                mob.setYHeadRot(mob.getYRot());
                double distance = Math.sqrt(nearestSq);
                if (distance < 9.0D && !isLookingAt(nearest, mob)) {
                    Vec3 away = new Vec3(-toward.x, 0.12D, -toward.z);
                    if (away.lengthSqr() > 0.001D) target = target.add(away.normalize().scale(2.5D));
                } else if (distance < 26.0D && !isLookingAt(nearest, mob)) {
                    if (toward.lengthSqr() > 0.001D) target = target.add(toward.normalize().scale(1.35D));
                }
                if (distance < 10.0D && age % 24 == 0) {
                    level.sendParticles(ParticleTypes.ASH, mob.getX(), mob.getY() + 0.8D, mob.getZ(),
                            7, 0.24D, 0.38D, 0.24D, 0.004D);
                }
            }
            Vec3 move = target.subtract(mob.position()).scale(0.045D);
            mob.setPos(mob.getX() + Mth.clamp(move.x, -0.085D, 0.085D),
                    mob.getY() + Mth.clamp(move.y, -0.065D, 0.065D),
                    mob.getZ() + Mth.clamp(move.z, -0.085D, 0.085D));
            mob.setDeltaMovement(Vec3.ZERO);
            mob.hurtMarked = true;
        }
    }

    private static boolean isLookingAt(ServerPlayer player, Entity target) {
        Vec3 direction = target.getEyePosition().subtract(player.getEyePosition());
        return direction.lengthSqr() < 0.001D || player.getLookAngle().dot(direction.normalize()) > 0.94D;
    }

    /**
     * Evil Hunter's public project metadata confirms the mod id via its server config name,
     * but does not publish the internal EntityType registry path. Never guess a path here:
     * enumerate the real registry and log every entity registered by the mod.
     */
    private static EntityType<?> findHunterType() {
        final String namespace = "evilhriver";
        boolean modLoaded = ModList.get().isLoaded(namespace);
        LOGGER.info("Silence/Hunter probe: mod '{}' loaded on this logical server: {}", namespace, modLoaded);

        List<String> registered = new ArrayList<>();
        EntityType<?> match = null;
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
            if (key == null) continue;
            if (namespace.equals(key.getNamespace())) {
                registered.add(key.toString());
                String path = key.getPath().toLowerCase(Locale.ROOT);
                if (match == null && (path.contains("hunter") || path.contains("evil"))) {
                    match = type;
                }
            }
        }
        registered.sort(String::compareTo);
        LOGGER.info("Silence/Hunter probe: entity types registered by '{}': {}",
                namespace, registered.isEmpty() ? "<none>" : String.join(", ", registered));

        // Also report cross-namespace Hunter-like entity names, but do not pick arbitrary mobs.
        List<String> namedCandidates = new ArrayList<>();
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
            if (key != null && key.getPath().toLowerCase(Locale.ROOT).contains("hunter")) {
                namedCandidates.add(key.toString());
            }
        }
        namedCandidates.sort(String::compareTo);
        LOGGER.info("Silence/Hunter probe: globally registered entity paths containing 'hunter': {}",
                namedCandidates.isEmpty() ? "<none>" : String.join(", ", namedCandidates));

        if (!modLoaded) {
            LOGGER.error("Evil Hunter mod '{}' is not loaded on the server. Install it on the server and clients.", namespace);
        } else if (registered.isEmpty()) {
            LOGGER.error("Evil Hunter mod '{}' is loaded, but registered no entity types in its namespace. "
                    + "The Hunter may not be exposed as a normal EntityType.", namespace);
        } else if (match == null) {
            LOGGER.error("Evil Hunter mod '{}' has entity types, but none has an identifiable Hunter/Evil path. "
                    + "Use the registry list above to identify the correct integration.", namespace);
        }
        return match;
    }

    private static void spawnHunter(ServerLevel level) {
        EntityType<?> hunterType = findHunterType();
        if (hunterType == null) {
            LOGGER.error("Hunter spawn skipped: no verified Evil Hunter EntityType was found. "
                    + "No fallback entity will be substituted.");
            for (ServerPlayer player : level.players()) {
                player.displayClientMessage(Component.literal(
                        "Не удалось определить настоящую сущность Hunter. Подробности — в latest.log."), false);
            }
            return;
        }
        ResourceLocation registryId = ForgeRegistries.ENTITY_TYPES.getKey(hunterType);
        Entity h = hunterType.create(level);
        if (h == null) {
            LOGGER.error("Evil Hunter entity type {} exists, but could not be created.", registryId);
            return;
        }
        h.moveTo(center.getX() + 7.5D, center.getY() + 12.0D, center.getZ() + 0.5D, 90.0F, 0.0F);
        h.setNoGravity(true);
        h.setInvulnerable(true);
        h.setSilent(false);
        if (h instanceof Mob m) {
            m.setNoAi(true);
            m.setPersistenceRequired();
        }
        if (!level.addFreshEntity(h)) {
            LOGGER.error("Evil Hunter entity {} was rejected by the level.", registryId);
            return;
        }
        hunter = h.getUUID();
        LOGGER.info("Silence ending spawned Evil Hunter entity {}", registryId);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, h.getX(), h.getY() + 1.0D, h.getZ(),
                60, 0.4D, 0.9D, 0.4D, 0.2D);
        BattleManager.fx("clear", 20, 1.0F);
    }

    private static Entity hunterEntity(ServerLevel level) {
        return hunter == null ? null : level.getEntity(hunter);
    }

    private static void faceHunter(ServerLevel level) {
        Entity h = hunterEntity(level);
        if (h == null) return;
        ServerPlayer nearest = null;
        double nearestSq = 64.0D * 64.0D;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            double distance = player.distanceToSqr(h);
            if (distance < nearestSq) {
                nearestSq = distance;
                nearest = player;
            }
        }
        double bob = Math.sin(level.getGameTime() * 0.035D) * 0.22D;
        h.setPos(h.getX(), center.getY() + 12.0D + bob, h.getZ());
        if (nearest != null) {
            Vec3 direction = nearest.getEyePosition().subtract(h.position());
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            h.setYRot(Mth.rotLerp(0.08F, h.getYRot(), yaw));
            h.setYHeadRot(h.getYRot());
            if (h instanceof Mob mob) mob.setYBodyRot(h.getYRot());
        }
        h.hurtMarked = true;
    }

    static boolean shouldKeepGhosts() {
        return phase == 98;
    }

    static void tickAmbient(ServerLevel level) {
        if (!shouldKeepGhosts()) return;
        if (level.getGameTime() % 3L == 0L) tickDeadCreatures(level);
        faceHunter(level);
    }

    private static void tickMonologue(ServerLevel level, BattleManager.State rt) {
        faceHunter(level);
        if (line < MONOLOGUE.length && phaseT == 1 + (long) line * 190L) {
            BattleManager.say(SPEAKER, MONOLOGUE[line], 175);
            line++;
        }
        if (line >= MONOLOGUE.length && phaseT > (long) MONOLOGUE.length * 190L + 20L) {
            choiceSent = false;
            next(3);
        }
    }

    private static void tickWaiting(ServerLevel level) {
        faceHunter(level);
        if (!choiceSent) {
            choiceSent = true;
            for (ServerPlayer p : BattleManager.members()) {
                ModNetwork.send(p, new Packets.Choice(KEY, "Откатить мир к нулевому дню?", "Да", "Нет"));
            }
        }
        if (answered) {
            closeChoices();
            next(answerYes ? 4 : 6);
        } else if (phaseT > 20L * 240L) {
            answered = true;
            answerYes = true;
        } else if (BattleManager.members().isEmpty() && phaseT > 20L * 30L) {
            // everybody left: wait for them quietly
            phaseT = 20L * 30L;
        }
    }

    private static void closeChoices() {
        for (ServerPlayer p : BattleManager.members()) {
            ModNetwork.send(p, new Packets.Choice("close", "", "", ""));
        }
    }

    static void onChoice(ServerPlayer player, String key, boolean yes) {
        if (phase != 3 || answered || !KEY.equals(key)) {
            return;
        }
        BattleManager.State rt = rt();
        if (rt == null || !rt.members.contains(player.getUUID())) {
            return;
        }
        answered = true;
        answerYes = yes;
    }

    // ------------------------------------------------------------------ yes: rollback

    private static void tickYes(ServerLevel level) {
        faceHunter(level);
        if (phaseT == 1) {
            BattleManager.say(SPEAKER, "Отлично. Тогда приготовься...", 80);
        }
        if (phaseT == 90) {
            BattleManager.say(SPEAKER, "К ОТКАТУ.", 70);
            BattleManager.fx("shake", 60, 2.0F);
        }
        if (phaseT == 160) {
            BattleManager.music("rollback", 0);
            BattleManager.fx("flash", 40, 1.0F);
            List<ChunkJournal.Task> tasks = ChunkJournal.restoreTasks(level, center, true);
            int perTick = Math.max(1, (int) Math.ceil(tasks.size() / 1000.0D));
            ChunkJournal.enqueue(tasks, perTick);
            dayStart = level.getDayTime();
            next(5);
        }
    }

    private static void tickRollback(ServerLevel level) {
        double p = Math.min(1.0D, phaseT / 1100.0D);
        level.setDayTime(Math.max(0L, (long) (dayStart * (1.0D - p))));
        if (phaseT % 160 == 0) {
            BattleManager.fx("flash", 20, 0.5F);
        }
        Entity h = hunterEntity(level);
        if (h != null && phaseT % 5 == 0) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, h.getX(), h.getY() + 1.0D, h.getZ(), 6, 0.4D, 0.9D, 0.4D, 0.1D);
        }
        if (phaseT >= 1340 && ChunkJournal.remaining() == 0) {
            finishRollback(level);
        }
    }

    private static void resetPlayer(ServerLevel level, ServerPlayer p) {
        unghost(level, p, false);
        p.getInventory().clearContent();
        p.getEnderChestInventory().clearContent();
        p.removeAllEffects();
        p.experienceLevel = 0;
        p.experienceProgress = 0.0F;
        p.totalExperience = 0;
        p.giveExperiencePoints(0);
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5.0F);
        for (Advancement adv : level.getServer().getAdvancements().getAllAdvancements()) {
            AdvancementProgress pr = p.getAdvancements().getOrStartProgress(adv);
            List<String> done = new ArrayList<>();
            for (String c : pr.getCompletedCriteria()) {
                done.add(c);
            }
            for (String c : done) {
                p.getAdvancements().revoke(adv, c);
            }
        }
        BlockPos sp = level.getSharedSpawnPos();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp.getX(), sp.getZ());
        p.teleportTo(level, sp.getX() + 0.5D, y + 1.0D, sp.getZ() + 0.5D, p.getYRot(), 0.0F);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        p.hurtMarked = true;
        p.getInventory().add(new ItemStack(ModItems.HUNTER_LOG.get()));
    }

    private static void finishRollback(ServerLevel level) {
        BattleManager.State rt = rt();
        ServerLevel homeLevel = rt != null ? rt.returnLevel : level.getServer().overworld();
        StoryData.get(homeLevel).reset();
        homeLevel.setDayTime(0L);
        homeLevel.setWeatherParameters(6000, 0, false, false);
        BattleData d = BattleData.get(homeLevel);
        d.secondRun = true;
        d.erased = false;
        d.stash = new net.minecraft.nbt.CompoundTag();
        d.setDirty();
        Entity h = hunterEntity(level);
        if (h != null) {
            h.discard();
        }
        AABB big = new AABB(center).inflate(700.0D, 400.0D, 700.0D);
        for (GiantRiftEntity e : level.getEntitiesOfClass(GiantRiftEntity.class, big)) {
            e.discard();
        }
        for (SmallRiftEntity e : level.getEntitiesOfClass(SmallRiftEntity.class, big)) {
            e.discard();
        }
        for (ServerPlayer p : new ArrayList<>(BattleManager.members())) {
            resetPlayer(homeLevel, p);
        }
        Messages.title(homeLevel, Component.literal("ОТКАТ").withStyle(ChatFormatting.AQUA),
                Component.literal("День 0. Теперь ты знаешь, что будет дальше."));
        BattleManager.fx("clear", 80, 1.0F);
        BattleManager.music("", 3);
        phase = 99;
        BattleManager.cleanup(true);
    }

    // ------------------------------------------------------------------ no

    private static void tickNo(ServerLevel level) {
        Entity h = hunterEntity(level);
        faceHunter(level);
        if (phaseT == 1) {
            BattleManager.say(SPEAKER, "...Нет?..", 60);
        }
        if (phaseT == 70) {
            BattleManager.say(SPEAKER, "ВСМЫСЛЕ «НЕТ»?! ЭТО ЕДИНСТВЕННЫЙ ШАНС НАС ВСЕХ СПА-", 110);
            BattleManager.fx("shake", 100, 2.0F);
        }
        if (phaseT == 150 && h != null) {
            ResourceLocation rl = new ResourceLocation("evilhriver", "severed_part");
            Entity part = null;
            if (ForgeRegistries.ENTITY_TYPES.containsKey(rl)) {
                part = ForgeRegistries.ENTITY_TYPES.getValue(rl).create(level);
            } else {
                ResourceLocation legacy = new ResourceLocation("evilhunter", "severed_part");
                if (ForgeRegistries.ENTITY_TYPES.containsKey(legacy)) {
                    part = ForgeRegistries.ENTITY_TYPES.getValue(legacy).create(level);
                }
            }
            Vec3 pos = h.position().add(0.0D, 1.2D, 0.0D);
            if (part != null) {
                part.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
                level.addFreshEntity(part);
                hand = part.getUUID();
            } else {
                net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(level, pos.x, pos.y, pos.z,
                        new ItemStack(net.minecraft.world.item.Items.BONE));
                level.addFreshEntity(item);
            }
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, pos.x, pos.y, pos.z, 40, 0.3D, 0.3D, 0.3D, 0.05D);
        }
        if (phaseT > 150 && phaseT < 230 && h != null && phaseT % 4 == 0) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, h.getX(), h.getY() + 1.0D, h.getZ(), 14, 0.5D, 1.0D, 0.5D, 0.06D);
            level.sendParticles(ParticleTypes.ASH, h.getX(), h.getY() + 1.0D, h.getZ(), 30, 0.6D, 1.1D, 0.6D, 0.02D);
        }
        if (phaseT == 230 && h != null) {
            h.discard();
            hunter = null;
            BattleManager.fx("flash", 20, 0.4F);
        }
        if (phaseT == 300) {
            BattleManager.fx("black", 60, 1.0F);
        }
        if (phaseT == 380) {
            Messages.title(level, Component.literal("КОНЕЦ").withStyle(ChatFormatting.GRAY),
                    Component.literal("Тишина."));
            next(7);
        }
    }

    private static void tickTheEnd(ServerLevel level) {
        if (phaseT > 20L * 25L) {
            // players stay ghosts in the erased world; an operator can bring everything back with /catastrophe restore
            phase = 98;
            BattleManager.cleanup(true);
        }
    }

    // ------------------------------------------------------------------ admin restore

    /** Puts the erased chunks back (from the snapshot taken at the moment of the erase) and releases the ghosts. */
    static void onServerStopped() {
        phase = -1;
        t = 0L;
        phaseT = 0L;
        eraseList = new ArrayList<>();
        eraseIdx = 0;
        hunter = null;
        hand = null;
        answered = false;
        choiceSent = false;
    }

    static int restoreErased(ServerLevel level) {
        ServerLevel homeLevel = level.getServer().overworld();
        ServerLevel riftLevel = level.getServer().getLevel(RiftDimension.KEY);
        if (riftLevel == null) riftLevel = level;
        List<ChunkJournal.Task> tasks = ChunkJournal.restoreTasks(homeLevel, homeLevel.getSharedSpawnPos(), false);
        ChunkJournal.enqueue(tasks, 3);
        BattleData d = BattleData.get(homeLevel);
        d.erased = false;
        d.setDirty();
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            if (d.stash.contains(ghostKey(p)) || d.stash.contains(ghostStateKey(p))
                    || p.getAbilities().invulnerable && p.gameMode.getGameModeForPlayer() == GameType.ADVENTURE) {
                unghost(homeLevel, p, true);
            }
        }
        AABB cleanup = new AABB(center).inflate(180.0D, 120.0D, 180.0D);
        for (Mob mob : riftLevel.getEntitiesOfClass(Mob.class, cleanup,
                e -> e.getPersistentData().getBoolean(DEAD_TAG))) mob.discard();
        for (FlyingBlockEntity block : riftLevel.getEntitiesOfClass(FlyingBlockEntity.class, cleanup,
                FlyingBlockEntity::isSilenceDrift)) block.discard();
        Entity h = hunterEntity(riftLevel);
        if (h != null) h.discard();
        phase = -1;
        hunter = null;
        hand = null;
        return tasks.size();
    }
}
