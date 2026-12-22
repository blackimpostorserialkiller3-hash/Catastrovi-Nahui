package com.catastrophes.battle;

import com.catastrophes.Config;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.RiftAnchorEntity;
import com.catastrophes.entity.RiftColossusEntity;
import com.catastrophes.entity.SmallRiftEntity;
import com.catastrophes.entity.ShadowDoubleEntity;
import com.catastrophes.entity.VisitorEntity;
import com.catastrophes.net.ModNetwork;
import com.catastrophes.net.Packets;
import com.catastrophes.registry.ModEntities;
import com.catastrophes.registry.ModItems;
import com.catastrophes.story.Messages;
import com.catastrophes.story.StoryManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

/** Server side state machine of the multi-stage final battle. */
public final class BattleManager {
    private static final UUID HP_MOD = UUID.fromString("5f3d2d62-7a49-4c1f-9d5e-0e1c2b3a4d11");
    private static final String SHADOW_TEAM = "cat_shadows";

    static State rt;

    static final class State {
        final ServerLevel level;
        final BlockPos ground;
        final ServerLevel returnLevel;
        final BlockPos returnGround;
        final Arena arena;
        UUID colossus;
        Stage stage = Stage.COLOSSUS;
        long stageTick;
        Stage pending;
        long pendingAt;
        boolean ready;
        final ServerBossEvent bar = new ServerBossEvent(Component.literal("Колосс"), BossEvent.BossBarColor.PURPLE,
                BossEvent.BossBarOverlay.NOTCHED_10);
        final BuildQueue queue = new BuildQueue();
        final BuildQueue bg = new BuildQueue();
        final Set<UUID> members = new HashSet<>();
        final Set<UUID> spawned = new HashSet<>();
        final Set<UUID> dead = new HashSet<>();
        final Set<UUID> cameos = new HashSet<>();
        final Set<UUID> helpers = new HashSet<>();
        final Map<UUID, GameType> prevMode = new HashMap<>();
        final Map<UUID, Long> respawnAt = new HashMap<>();
        final Map<UUID, Vec3> lastSafe = new HashMap<>();
        final Map<UUID, Vec3> originPositions = new HashMap<>();
        final Map<UUID, Float> originYaw = new HashMap<>();
        final Map<UUID, Float> originPitch = new HashMap<>();
        final UUID[] anchors = new UUID[4];
        final RandomSource random;
        double floorHp;
        int wave;
        long nextWaveAt;
        long phaseAt;
        int phase;
        boolean phaseTransitioning;
        int secretVariant;
        long firstAnchorTick;
        int hpSteps;
        boolean oblivionStarted;
        double wallX;
        boolean fnfSent;
        boolean fnfDone;
        boolean fnfLostOnce;
        UUID grabbed;
        int grabHits;
        long decayTotal;
        int shrink;
        int goneTicks;
        boolean built;
        boolean hunterSaid;
        boolean secondRun;
        double rage;
        int rageTier;
        int adaptationMode;
        int candidateAdaptation = -1;
        int candidateSamples;
        String barLabel = "Колосс";
        UUID battlePortal;

        State(ServerLevel level, BlockPos ground, ServerLevel returnLevel, BlockPos returnGround) {
            this.level = level;
            this.ground = ground;
            this.returnLevel = returnLevel;
            this.returnGround = returnGround;
            this.arena = new Arena(level, ground);
            this.random = level.random;
        }
    }

    private BattleManager() {
    }

    // ------------------------------------------------------------------ public API

    public static boolean isActive() {
        return rt != null;
    }

    public static Stage currentStage() {
        return rt != null ? rt.stage : null;
    }

    public static void begin(ServerLevel level, RiftColossusEntity colossus) {
        if (rt != null) {
            return;
        }

        ServerLevel destination = level.getServer().getLevel(RiftDimension.KEY);
        if (destination == null) {
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(colossus) < 320.0D * 320.0D) {
                    player.displayClientMessage(Component.literal(
                            "Измерение Разлома не загружено. Перезапустите мир после установки обновления."), false);
                }
            }
            return;
        }

        BattleData data = BattleData.get(level);
        BlockPos origin = colossus.blockPosition();
        BlockPos arenaGround = RiftDimension.SPAWN;
        rt = new State(destination, arenaGround, level, origin);
        rt.secondRun = data.secondRun;

        List<ServerPlayer> participants = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            double dx = player.getX() - origin.getX();
            double dz = player.getZ() - origin.getZ();
            if (dx * dx + dz * dz <= 320.0D * 320.0D) {
                participants.add(player);
                rt.members.add(player.getUUID());
                rt.originPositions.put(player.getUUID(), player.position());
                rt.originYaw.put(player.getUUID(), player.getYRot());
                rt.originPitch.put(player.getUUID(), player.getXRot());
            }
        }

        RiftColossusEntity battleBoss = ModEntities.COLOSSUS.get().create(destination);
        if (battleBoss == null) {
            rt = null;
            for (ServerPlayer player : participants) {
                player.displayClientMessage(Component.literal("Не удалось открыть арену Разлома."), false);
            }
            return;
        }

        Vec3 center = Vec3.atBottomCenterOf(rt.arena.main);
        battleBoss.moveTo(center.x + 0.5D, center.y + 1.0D, center.z - 12.0D, 0.0F, 0.0F);
        battleBoss.forceFromRift();
        battleBoss.setHealth(battleBoss.getMaxHealth());
        destination.addFreshEntity(battleBoss);
        colossus.discard();
        rt.colossus = battleBoss.getUUID();

        GiantRiftEntity portal = GiantRiftEntity.openBattlePortal(destination,
                new Vec3(center.x + 0.5D, center.y + 13.0D, center.z - 15.0D));
        rt.battlePortal = portal == null ? null : portal.getUUID();

        for (int i = 0; i < participants.size(); i++) {
            ServerPlayer player = participants.get(i);
            double angle = Math.PI * 2.0D * i / Math.max(1, participants.size());
            double radius = 8.0D;
            player.teleportTo(destination,
                    center.x + 0.5D + Math.cos(angle) * radius,
                    center.y + 1.0D,
                    center.z + Math.sin(angle) * 8.0D,
                    player.getYRot(), player.getXRot());
            rt.bar.addPlayer(player);
        }

        data.active = true;
        data.ground = origin;
        data.stage = Stage.COLOSSUS.ordinal();
        data.setDirty();

        rt.arena.buildOpeningPlatform(rt.queue);
        rt.bar.setVisible(true);
        enterStage(Stage.COLOSSUS);
    }

    /** Test / command entry: spawn a Colossus here and jump straight to the given stage. */
    public static boolean startTest(ServerLevel level, Vec3 pos, Stage stage) {
        if (rt != null) {
            return false;
        }
        RiftColossusEntity c = ModEntities.COLOSSUS.get().create(level);
        if (c == null) {
            return false;
        }
        c.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        c.forceFromRift();
        level.addFreshEntity(c);
        begin(level, c);
        if (stage != Stage.COLOSSUS) {
            jumpTo(stage);
        }
        return true;
    }

    public static void jumpTo(Stage stage) {
        if (rt == null) {
            return;
        }
        ensureBuilt();
        rt.pending = null;
        enterStage(stage);
    }

    public static void abort() {
        if (rt == null) {
            return;
        }
        cleanup(true);
    }

    // ------------------------------------------------------------------ helpers

    private static RiftColossusEntity colossus() {
        if (rt == null || rt.colossus == null) {
            return null;
        }
        Entity e = rt.level.getEntity(rt.colossus);
        return e instanceof RiftColossusEntity c ? c : null;
    }

    static List<ServerPlayer> members() {
        List<ServerPlayer> out = new ArrayList<>();
        if (rt == null) {
            return out;
        }
        for (ServerPlayer p : rt.level.players()) {
            if (rt.members.contains(p.getUUID())) {
                out.add(p);
            }
        }
        if (rt.stage == Stage.SILENCE && rt.returnLevel != rt.level) {
            for (ServerPlayer p : rt.returnLevel.players()) {
                if (rt.members.contains(p.getUUID()) && !out.contains(p)) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    static List<ServerPlayer> alive() {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : members()) {
            if (p.isAlive() && !p.isSpectator() && !rt.dead.contains(p.getUUID())) {
                out.add(p);
            }
        }
        return out;
    }

    private static void forMembers(Consumer<ServerPlayer> action) {
        for (ServerPlayer p : members()) {
            action.accept(p);
        }
    }

    private static void syncMembers() {
        if (rt.stage == Stage.SILENCE) {
            // the players are in the overworld now, nobody joins or leaves the cast any more
            return;
        }
        double max = 320.0D * 320.0D;
        for (ServerPlayer p : rt.level.players()) {
            double dx = p.getX() - rt.arena.main.getX();
            double dz = p.getZ() - rt.arena.main.getZ();
            if (dx * dx + dz * dz < max) {
                if (rt.members.add(p.getUUID())) {
                    rt.bar.addPlayer(p);
                }
            } else if (rt.members.remove(p.getUUID())) {
                rt.bar.removePlayer(p);
            }
        }
        rt.members.removeIf(id -> rt.level.getPlayerByUUID(id) == null && rt.returnLevel.getPlayerByUUID(id) == null);
    }

    static void say(String speaker, String text, int ticks) {
        forMembers(p -> ModNetwork.send(p, new Packets.Dialogue(speaker, text, ticks)));
    }

    static void fx(String kind, int ticks, float strength) {
        forMembers(p -> ModNetwork.send(p, new Packets.Fx(kind, ticks, strength)));
    }

    static void music(String track, int mode) {
        forMembers(p -> ModNetwork.send(p, new Packets.Music(track, mode)));
    }

    private static void tp(ServerPlayer p, double x, double y, double z) {
        p.teleportTo(rt.level, x, y, z, p.getYRot(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        p.hurtMarked = true;
    }

    private static void spreadMembers(Vec3 center, double radius, double y) {
        List<ServerPlayer> list = members();
        int n = Math.max(1, list.size());
        for (int i = 0; i < list.size(); i++) {
            ServerPlayer p = list.get(i);
            double ang = Math.PI * 2.0D * i / n;
            double r = n == 1 ? 0.0D : radius;
            if (p.isSpectator()) {
                tp(p, center.x, y + 4.0D, center.z);
            } else {
                tp(p, center.x + Math.cos(ang) * r, y, center.z + Math.sin(ang) * r);
            }
        }
    }

    private static void ensureBuilt() {
        if (rt.built) {
            return;
        }
        rt.built = true;
        RandomSource r = rt.level.random;
        rt.arena.buildMainIsland(rt.queue, r);
        rt.arena.buildCourse(rt.bg, r);
        rt.arena.buildFinal(rt.bg);
        rt.arena.buildQuiet(rt.bg);
    }

    private static void barLook(String name, BossEvent.BossBarColor color) {
        rt.barLabel = name;
        rt.bar.setName(Component.literal(name));
        rt.bar.setColor(color);
    }

    /** Total length of the cut between two stages; the stage itself switches in the middle, behind the cover. */
    private static final int TRANSITION_TICKS = 100;

    private record Card(String kicker, String title, String subtitle, int accent) {
    }

    private static Card cardFor(Stage s) {
        return switch (s) {
            case COLOSSUS -> new Card(s.label, "КОЛОСС", "НЕЧТО ОГРОМНОЕ ПРОБИВАЕТСЯ СКВОЗЬ РАЗЛОМ", 0xFFB070FF);
            case DOUBLE -> new Card(s.label, "ЗЕРКАЛО", "ТВОЯ ТЕНЬ УЧИТСЯ ТЕБЯ НЕНАВИДЕТЬ", 0xFF79C8FF);
            case WORLDS -> new Card(s.label, "ПАРАД МИРОВ", "КАЖДЫЙ МИР СМОТРИТ НА ТЕБЯ", 0xFF68FFD0);
            case ESCAPE -> new Card(s.label, "НЕ ОГЛЯДЫВАЙСЯ", "БЕГИ. РАЗЛОМ ПРЯМО ЗА СПИНОЙ", 0xFFB58CFF);
            case FACE -> new Card(s.label, "ЛИЦО", "ЧТО-ТО СМОТРИТ В ОТВЕТ", 0xFFFF6666);
            case DEAD -> new Card(s.label, "ПАРАД МЁРТВЫХ", "ПОБЕЖДЁННЫЕ НЕ ЗАБЫЛИ", 0xFF83A9FF);
            case QUIET -> new Card(s.label, "ТИХАЯ КОМНАТА", "СДЕЛАЙ ПОСЛЕДНИЙ ВДОХ", 0xFFFFD7A0);
            case END_OF_WORLD -> new Card(s.label, "КОНЕЦ СВЕТА", "СТОЯТЬ БОЛЬШЕ НЕГДЕ", 0xFFFF6B4F);
            case HEART -> new Card(s.label, "СЕРДЦЕ РАЗЛОМА", "РАЗБЕЙТЕ ЧЕТЫРЕ ЯКОРЯ ВМЕСТЕ", 0xFFCF74FF);
            case OBLIVION -> new Card(s.label, "ЗАБВЕНИЕ", "СТИРАТЬ БОЛЬШЕ НЕЧЕГО", 0xFFE7F5FF);
            case FNF -> new Card(s.label, "ПОСЛЕДНЯЯ ПЕСНЯ", "ОДНА ПЕСНЯ. ОДИН ШАНС", 0xFF6DEBFF);
            case DECAY -> new Card(s.label, "РАСПАД", "ОН ТАЕТ, НО ТЯНЕТ ТЕБЯ ЗА СОБОЙ", 0xFFB6FF9A);
            case SECRET -> new Card(s.label, rt != null && rt.secretVariant >= 2 ? "ОБЕЩАНИЕ ОХОТНИКА" : "РАЗЛОМ ПОМНИТ",
                    "ИДЕАЛЬНОЕ ВЫСТУПЛЕНИЕ ИЗМЕНИЛО КОНЦОВКУ", 0xFFBCEBFF);
            default -> new Card("", "", "", 0xFFB67CFF);
        };
    }

    /** Letterboxed title card of a stage: "kicker|TITLE", Russian only. */
    private static void stageCard(Stage s) {
        Card c = cardFor(s);
        if (c.title().isEmpty()) {
            return;
        }
        cinematic(c.kicker() + "|" + c.title(), c.subtitle(), 120, c.accent());
    }

    private static String transitionKind(Stage next) {
        return switch (next) {
            case DOUBLE, FNF -> "glitch";
            case WORLDS, QUIET, SECRET -> "iris";
            case ESCAPE -> "rift";
            case FACE, HEART -> "pulse";
            case DEAD, DECAY -> "drop";
            case END_OF_WORLD -> "shatter";
            case OBLIVION, SILENCE -> "tv";
            default -> "iris";
        };
    }

    private static void goTo(Stage next) {
        if (rt.pending != null) {
            return;
        }
        rt.pending = next;
        rt.pendingAt = rt.stageTick + TRANSITION_TICKS / 2;
        Card card = cardFor(next);
        int accent = card.accent();
        cine(transitionKind(next), TRANSITION_TICKS, accent, next == Stage.DEAD ? 1.0F : 0.0F);
        RiftColossusEntity boss = colossus();
        if (boss != null && boss.isAlive() && next != Stage.DECAY && next != Stage.SILENCE) {
            boss.playAnimation(RiftColossusEntity.ANIM_ROAR, 40);
        }
        int shakeTicks = switch (next) {
            case ESCAPE, END_OF_WORLD, OBLIVION -> 60;
            case FACE, HEART, DEAD -> 46;
            default -> 30;
        };
        float shakeStrength = switch (next) {
            case ESCAPE, END_OF_WORLD -> 3.0F;
            case FACE, OBLIVION, HEART -> 2.2F;
            default -> 1.0F;
        };
        fx("shake", shakeTicks, shakeStrength);
        if (next == Stage.HEART || next == Stage.OBLIVION) {
            music(next.track, 1);
        }
    }

    /** Shows one stage title card to a single player, for the preview command. */
    public static void previewCard(ServerPlayer player, Stage stage) {
        Card c = cardFor(stage);
        if (!c.title().isEmpty()) {
            ModNetwork.send(player, new Packets.Cinematic(c.kicker() + "|" + c.title(), c.subtitle(), 120, c.accent()));
        }
    }

    static void cine(String kind, int ticks, int accent, float arg) {
        forMembers(p -> ModNetwork.send(p, new Packets.Cine(kind, ticks, accent, arg)));
    }

    private static void cinematic(String title, String subtitle, int ticks, int accent) {
        forMembers(p -> ModNetwork.send(p, new Packets.Cinematic(title, subtitle, ticks, accent)));
    }

    private static void giveEffect(ServerPlayer p, net.minecraft.world.effect.MobEffect effect, int ticks, int amp) {
        p.addEffect(new MobEffectInstance(effect, ticks, amp, false, false, true));
    }

    // ------------------------------------------------------------------ main tick

    public static void tick(ServerLevel level) {
        BattleData data = BattleData.get(level);
        if (rt == null) {
            if (data.active) {
                data.active = false;
                data.setDirty();
            }
            return;
        }
        if (rt.level != level) {
            // the bad ending plays out in the overworld, so it is driven by the overworld tick
            if (rt.stage == Stage.SILENCE && level == rt.returnLevel) {
                SilenceEnding.tick(level);
            }
            return;
        }
        rt.stageTick++;
        rt.queue.tick(level, 700);
        rt.bg.tick(level, 350);
        if (level.getGameTime() % 20L == 0L) {
            syncMembers();
        }
        RiftColossusEntity c = colossus();
        if (c != null && c.isAlive()) {
            updateColossusEvolution(c);
        }
        if (c == null || !c.isAlive()) {
            if (rt.stage == Stage.DECAY || rt.stage == Stage.SILENCE || rt.stage == Stage.OVER) {
                // handled by the stage itself
            } else if (++rt.goneTicks > 400) {
                cleanup(true);
                return;
            }
        } else {
            rt.goneTicks = 0;
        }
        for (Map.Entry<UUID, Long> e : new ArrayList<>(rt.respawnAt.entrySet())) {
            if (rt.stageTick >= e.getValue()) {
                rt.respawnAt.remove(e.getKey());
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
                if (p != null) {
                    returnPlayer(p);
                }
            }
        }
        if (rt.pending != null) {
            if (rt.stageTick >= rt.pendingAt) {
                Stage next = rt.pending;
                rt.pending = null;
                enterStage(next);
            }
            return;
        }
        if (!rt.ready) {
            boolean needsBuild = rt.stage == Stage.COLOSSUS || rt.stage == Stage.WORLDS || rt.stage == Stage.ESCAPE || rt.stage == Stage.QUIET
                    || rt.stage == Stage.FACE || rt.stage == Stage.DEAD || rt.stage == Stage.END_OF_WORLD
                    || rt.stage == Stage.HEART || rt.stage == Stage.OBLIVION;
            if (!needsBuild || (rt.queue.isEmpty() && (rt.bg.isEmpty() || rt.stage == Stage.WORLDS))) {
                rt.ready = true;
                onReady(rt.stage);
            } else if (rt.stageTick % 40 == 0) {
                forMembers(p -> p.displayClientMessage(Component.literal("Реальность перестраивается..."), true));
            }
            return;
        }
        switch (rt.stage) {
            case COLOSSUS -> tickColossus(c);
            case DOUBLE -> tickDouble(c);
            case WORLDS -> tickWorlds(c);
            case ESCAPE -> tickEscape(c);
            case FACE -> tickFace(c);
            case DEAD -> tickDead(c);
            case QUIET -> tickQuiet(c);
            case END_OF_WORLD -> tickEndOfWorld(c);
            case HEART -> tickHeart(c);
            case OBLIVION -> tickOblivion(c);
            case FNF -> tickFnf(c);
            case SECRET -> tickSecret(c);
            case DECAY -> tickDecay(c);
            default -> {
            }
        }
        if (rt != null && c != null) {
            updateBar(c);
        }
    }

    private static boolean isEvolutionCombatStage() {
        if (rt == null) {
            return false;
        }
        return switch (rt.stage) {
            case COLOSSUS -> rt.phase > 0 && !rt.phaseTransitioning;
            case FACE, END_OF_WORLD, HEART, OBLIVION -> true;
            default -> false;
        };
    }

    private static int rageTier(double rage) {
        return rage >= 90.0D ? 4 : (rage >= 70.0D ? 3 : (rage >= 45.0D ? 2 : (rage >= 20.0D ? 1 : 0)));
    }

    private static void updateColossusEvolution(RiftColossusEntity c) {
        if (rt == null || c == null) {
            return;
        }
        if (!Config.COLOSSUS_EVOLUTION_ENABLED.get()) {
            rt.rage = 0.0D;
            rt.rageTier = 0;
            rt.adaptationMode = RiftColossusEntity.ADAPT_BALANCED;
            rt.candidateAdaptation = -1;
            rt.candidateSamples = 0;
            c.setEvolutionState(0, RiftColossusEntity.ADAPT_BALANCED);
            if (rt.stageTick % 20L == 0L) {
                updateEvolutionBar(false);
            }
            return;
        }

        boolean combatActive = rt.ready && rt.pending == null && isEvolutionCombatStage();
        if (combatActive) {
            double perSecond = Config.COLOSSUS_RAGE_PER_SECOND.get();
            rt.rage = Math.min(100.0D, rt.rage + perSecond / 20.0D);
            if (rt.stageTick % 40L == 0L) {
                sampleColossusAdaptation(c);
            }
        } else {
            rt.candidateAdaptation = -1;
            rt.candidateSamples = 0;
        }

        int publishedRage = Mth.clamp((int) Math.floor(rt.rage), 0, 100);
        int publishedMode = combatActive && Config.COLOSSUS_ADAPTATION_ENABLED.get()
                ? rt.adaptationMode : RiftColossusEntity.ADAPT_BALANCED;
        c.setEvolutionState(publishedRage, publishedMode);

        int tier = rageTier(rt.rage);
        if (combatActive && tier > rt.rageTier) {
            rt.rageTier = tier;
            String title = switch (tier) {
                case 1 -> "АДАПТАЦИЯ";
                case 2 -> "ОХОТА УСКОРЯЕТСЯ";
                case 3 -> "ПЕРЕГРУЗКА РАЗЛОМА";
                default -> "ПРЕДЕЛ ЯРОСТИ";
            };
            String subtitle = switch (tier) {
                case 1 -> "КОЛОСС ИЗУЧАЕТ ТВОИ ДВИЖЕНИЯ";
                case 2 -> "С КАЖДОЙ СЕКУНДОЙ ОН СИЛЬНЕЕ";
                case 3 -> "РАЗЛОМ ОТВЕЧАЕТ НА ЕГО ЗОВ";
                default -> "ОН ДОСТИГ СВОЕГО ПРЕДЕЛА";
            };
            int accent = tier >= 3 ? 0xFFFF5E78 : 0xFFB070FF;
            cinematic("НАКАЛ|" + title, subtitle, 74, accent);
            c.playAnimation(tier >= 3 ? RiftColossusEntity.ANIM_RIFT_NOVA : RiftColossusEntity.ANIM_ROAR,
                    tier >= 3 ? 58 : 34);
            fx("shake", 22 + tier * 5, 0.65F + tier * 0.32F);
            String message = switch (tier) {
                case 1 -> "Колосс начинает подстраиваться под бой...";
                case 2 -> "Колосс ускоряется! Он уже привык к вашему стилю.";
                case 3 -> "РАЗЛОМ ПЕРЕХОДИТ В OVERDRIVE!";
                default -> "КОЛОСС ДОСТИГ ПРЕДЕЛЬНОЙ ЯРОСТИ!";
            };
            forMembers(p -> p.displayClientMessage(Component.literal(message), true));
        }

        if (rt.stageTick % 20L == 0L) {
            updateEvolutionBar(combatActive);
        }
    }

    private static void sampleColossusAdaptation(RiftColossusEntity c) {
        if (!Config.COLOSSUS_ADAPTATION_ENABLED.get()) {
            rt.adaptationMode = RiftColossusEntity.ADAPT_BALANCED;
            rt.candidateAdaptation = -1;
            rt.candidateSamples = 0;
            return;
        }
        List<ServerPlayer> players = alive();
        if (players.isEmpty()) {
            return;
        }

        double totalDistance = 0.0D;
        int farPlayers = 0;
        int closePlayers = 0;
        int movingPlayers = 0;
        for (ServerPlayer player : players) {
            double dx = player.getX() - c.getX();
            double dz = player.getZ() - c.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            totalDistance += distance;
            if (distance >= 28.0D) farPlayers++;
            if (distance <= 11.0D) closePlayers++;
            if (player.isSprinting() || player.getDeltaMovement().horizontalDistance() >= 0.12D) {
                movingPlayers++;
            }
        }

        double averageDistance = totalDistance / players.size();
        int candidate = RiftColossusEntity.ADAPT_BALANCED;
        if (averageDistance >= 25.0D && farPlayers * 2 >= players.size()) {
            candidate = RiftColossusEntity.ADAPT_RANGED;
        } else if (movingPlayers * 2 >= players.size()) {
            candidate = RiftColossusEntity.ADAPT_MOBILE;
        } else if (averageDistance <= 13.0D && closePlayers * 2 >= players.size()) {
            candidate = RiftColossusEntity.ADAPT_CLOSE;
        }

        if (candidate == rt.adaptationMode) {
            rt.candidateAdaptation = -1;
            rt.candidateSamples = 0;
            return;
        }
        if (rt.candidateAdaptation != candidate) {
            rt.candidateAdaptation = candidate;
            rt.candidateSamples = 1;
            return;
        }
        rt.candidateSamples++;
        if (rt.candidateSamples < 2) {
            return;
        }

        rt.adaptationMode = candidate;
        rt.candidateAdaptation = -1;
        rt.candidateSamples = 0;
        String tactic = switch (candidate) {
            case RiftColossusEntity.ADAPT_RANGED -> "дальние атаки";
            case RiftColossusEntity.ADAPT_CLOSE -> "ближний бой";
            case RiftColossusEntity.ADAPT_MOBILE -> "постоянное движение";
            default -> "сбалансированный бой";
        };
        forMembers(p -> p.displayClientMessage(
                Component.literal("Колосс подстроился: " + tactic + "."), true));
    }

    private static void updateEvolutionBar(boolean combatActive) {
        if (rt == null) {
            return;
        }
        String name = rt.barLabel;
        if (combatActive && Config.COLOSSUS_EVOLUTION_ENABLED.get()) {
            name += "  •  НАКАЛ " + Mth.clamp((int) Math.floor(rt.rage), 0, 100) + "%";
        }
        rt.bar.setName(Component.literal(name));
    }

    private static void updateBar(RiftColossusEntity c) {
        Stage s = rt.stage;
        float p;
        switch (s) {
            case COLOSSUS, FACE, END_OF_WORLD, OBLIVION -> {
                double top = s.hpTop * c.getMaxHealth();
                double floor = s == Stage.OBLIVION ? 1.0D : s.hpFloor * c.getMaxHealth();
                p = (float) Mth.clamp((c.getHealth() - floor) / Math.max(1.0D, top - floor), 0.0D, 1.0D);
            }
            case DOUBLE -> {
                float hp = 0.0F;
                float max = 0.0F;
                for (UUID id : rt.spawned) {
                    Entity e = rt.level.getEntity(id);
                    if (e instanceof LivingEntity le) {
                        hp += le.getHealth();
                        max += le.getMaxHealth();
                    }
                }
                p = max > 0.0F ? hp / max : 0.0F;
            }
            case HEART -> {
                int alive = 0;
                for (UUID id : rt.anchors) {
                    if (id != null && rt.level.getEntity(id) != null) {
                        alive++;
                    }
                }
                p = alive / 4.0F;
            }
            case DECAY -> p = 1.0F - Mth.clamp((float) rt.stageTick / Math.max(1L, rt.decayTotal), 0.0F, 1.0F);
            case ESCAPE -> {
                double span = rt.arena.finish.getX() - rt.arena.start.getX();
                double best = 0.0D;
                for (ServerPlayer pl : alive()) {
                    best = Math.max(best, (pl.getX() - rt.arena.start.getX()) / span);
                }
                p = (float) Mth.clamp(1.0D - best, 0.0D, 1.0D);
            }
            default -> p = Mth.clamp(1.0F - rt.stageTick / 3600.0F, 0.0F, 1.0F);
        }
        rt.bar.setProgress(p);
    }

    // ------------------------------------------------------------------ stage entry

    private static void enterStage(Stage s) {
        rt.stage = s;
        RiftColossusEntity stageBoss = colossus();
        if (stageBoss != null) stageBoss.setBattleVisualStage(s.ordinal());
        rt.stageTick = 0L;
        rt.ready = false;
        rt.wave = 0;
        rt.phase = 0;
        rt.phaseTransitioning = false;
        rt.phaseAt = 0L;
        BattleData d = BattleData.get(rt.level);
        d.stage = s.ordinal();
        d.setDirty();
        clearSpawned();
        switch (s) {
            case WORLDS, ESCAPE, QUIET, FACE, DEAD, END_OF_WORLD, HEART, OBLIVION -> ensureBuilt();
            default -> {
            }
        }
    }

    private static void titleCard(Stage s) {
        stageCard(s);
    }

    private static void arrive(Stage s, String track, int musicMode) {
        titleCard(s);
        if (!track.isEmpty() && musicMode >= 0) {
            music(track, musicMode);
        }
        fx("clear", 25, 1.0F);
    }

    private static void onReady(Stage s) {
        RiftColossusEntity c = colossus();
        Arena a = rt.arena;
        Vec3 fin = Vec3.atBottomCenterOf(a.finish);
        switch (s) {
            case COLOSSUS -> {
                barLook("Колосс", BossEvent.BossBarColor.PURPLE);
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setPassive(true);
                    c.setSmashBlocks(false);
                    c.setAttackScale(0.0F);
                    c.setBattlePhase(1);
                    c.setHoverCenter(null, 0.0D);
                    c.setFormNow(0);
                    c.setYRot(0.0F);
                    c.playAnimation(RiftColossusEntity.ANIM_INTRO, 100);
                    rt.floorHp = Stage.COLOSSUS.hpFloor * c.getMaxHealth();
                }
                arrive(s, s.track, 0);
                say("Колосс", "Ты правда думаешь, что ЭТО — мой настоящий облик?", 100);
            }
            case DOUBLE -> {
                barLook("Двойник", BossEvent.BossBarColor.RED);
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setAttackScale(0.0F);
                    c.setPassive(true);
                    c.roar();
                }
                for (ServerPlayer p : alive()) {
                    spawnDouble(p);
                    giveEffect(p, MobEffects.REGENERATION, 100, 1);
                }
                arrive(s, s.track, 0);
                say("Колосс", "Покажи, на что ты способен... против самого себя.", 100);
            }
            case WORLDS -> {
                barLook("Парад миров", BossEvent.BossBarColor.GREEN);
                Vec3 main = Vec3.atBottomCenterOf(a.main).add(0.0D, 1.0D, 0.0D);
                spreadMembers(main, 4.0D, main.y);
                if (c != null) {
                    c.setPassive(true);
                    c.setInvulnerable(true);
                    c.setSmashBlocks(false);
                    c.setAttackScale(0.0F);
                    c.setFormNow(0);
                    c.teleportTo(main.x, main.y, main.z - 12.0D);
                    c.setYRot(0.0F);
                }
                spawnCameos();
                spawnGuests();
                rt.nextWaveAt = 100L;
                arrive(s, s.track, 0);
                say("Колосс", "Смотри. Это всё — миры, которые я съел. Они пришли на тебя посмотреть.", 120);
            }
            case ESCAPE -> {
                barLook("Колосс настигает", BossEvent.BossBarColor.YELLOW);
                Vec3 st = Vec3.atBottomCenterOf(a.start).add(0.0D, 1.0D, 0.0D);
                spreadMembers(st, 2.5D, st.y);
                rt.wallX = a.start.getX() - 14.0D;
                for (ServerPlayer p : members()) {
                    rt.lastSafe.put(p.getUUID(), st);
                }
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setPassive(false);
                    c.setAttackScale(0.0F);
                    c.setSmashBlocks(false);
                    c.setFormNow(0);
                    c.teleportTo(rt.wallX - 18.0D, a.top + 13.0D, a.start.getZ());
                    c.setForm(1);
                    c.playAnimation(RiftColossusEntity.ANIM_PURSUIT, 100);
                    c.setHoverCenter(new Vec3(rt.wallX - 18.0D, a.top + 13.0D, a.start.getZ()), 0.0D);
                }
                rt.level.setDayTime(18000L);
                rt.level.setWeatherParameters(0, 0, true, true);
                fx("black", 70, 1.0F);
                fx("shake", 75, 2.8F);
                arrive(s, s.track, 0);
                say("Колосс", "БЕГИ. НЕ ОГЛЯДЫВАЙСЯ.", 80);
            }
            case FACE -> {
                barLook("Лицо", BossEvent.BossBarColor.WHITE);
                spreadMembers(fin, 20.0D, a.top + 1.0D);
                if (c != null) {
                    c.setInvulnerable(false);
                    c.setPassive(false);
                    c.setAttackScale(1.0F);
                    c.setSmashBlocks(false);
                    c.setForm(1);
                    c.teleportTo(fin.x, a.top + 1.2D, fin.z);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 1.2D, fin.z), 3.0D);
                    c.roar();
                    rt.floorHp = Stage.FACE.hpFloor * c.getMaxHealth();
                }
                fx("shake", 50, 2.5F);
                arrive(s, s.track, 0);
                say("Колосс", "Достаточно игр. Смотри мне в лицо.", 100);
            }
            case DEAD -> {
                barLook("Парад мёртвых", BossEvent.BossBarColor.BLUE);
                spreadMembers(fin, 6.0D, a.top + 1.0D);
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setAttackScale(0.0F);
                    c.setPassive(false);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 24.0D, fin.z), 2.0D);
                }
                rt.nextWaveAt = 160L;
                arrive(s, s.track, 0);
                say("Колосс", "Каждого, кого ты убил... я помню. Они тоже помнят тебя.", 120);
            }
            case QUIET -> {
                barLook("Тихая комната", BossEvent.BossBarColor.GREEN);
                Vec3 q = Vec3.atBottomCenterOf(a.quiet).add(0.0D, 1.0D, 0.0D);
                spreadMembers(q, 3.0D, q.y);
                if (c != null) {
                    c.setPassive(true);
                    c.setInvulnerable(true);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 40.0D, fin.z), 0.0D);
                }
                forMembers(p -> {
                    p.setHealth(p.getMaxHealth());
                    p.getFoodData().setFoodLevel(20);
                    p.getFoodData().setSaturation(20.0F);
                    giveEffect(p, MobEffects.REGENERATION, 400, 1);
                });
                spawnGift();
                arrive(s, s.track, 0);
            }
            case END_OF_WORLD -> {
                barLook("Конец света", BossEvent.BossBarColor.RED);
                spreadMembers(fin, 16.0D, a.top + 1.0D);
                if (c != null) {
                    c.setInvulnerable(false);
                    c.setPassive(false);
                    c.setSmashBlocks(false);
                    c.setAttackScale(2.2F);
                    c.setForm(1);
                    c.teleportTo(fin.x, a.top + 12.0D, fin.z);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 12.0D, fin.z), 10.0D);
                    c.roar();
                    rt.floorHp = Stage.END_OF_WORLD.hpFloor * c.getMaxHealth();
                }
                rt.shrink = 0;
                spawnHelpers();
                fx("shake", 80, 3.0F);
                arrive(s, s.track, 0);
                say("Колосс", "ЭТО — КОНЕЦ СВЕТА.", 80);
            }
            case HEART -> {
                barLook("Якоря разлома", BossEvent.BossBarColor.PURPLE);
                spreadMembers(fin, 10.0D, a.top + 1.0D);
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setPassive(false);
                    c.setAttackScale(1.4F);
                    c.teleportTo(fin.x, a.top + 20.0D, fin.z);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 20.0D, fin.z), 6.0D);
                    c.roar();
                }
                spawnAnchors();
                rt.firstAnchorTick = 0L;
                arrive(s, s.track, -1);
                say("Колосс", "Мои якоря... Вы не посмеете их тронуть!", 100);
                forMembers(p -> p.displayClientMessage(Component.literal("Разбейте все 4 якоря за 5 секунд!"), true));
            }
            case OBLIVION -> {
                barLook("Забвение", BossEvent.BossBarColor.WHITE);
                spreadMembers(fin, 8.0D, a.top + 1.0D);
                if (c != null) {
                    c.setInvulnerable(false);
                    c.setPassive(false);
                    c.setAttackScale(2.0F);
                    c.teleportTo(fin.x, a.top + 10.0D, fin.z);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 10.0D, fin.z), 8.0D);
                    c.roar();
                    rt.floorHp = 1.0D;
                    c.setHealth((float) Math.min(c.getHealth(), Stage.OBLIVION.hpTop * c.getMaxHealth()));
                }
                rt.oblivionStarted = true;
                arrive(s, s.track, -1);
                say("Колосс", "Забудь. Всё. Забудь.", 100);
            }
            case FNF -> {
                barLook("Колосс", BossEvent.BossBarColor.PURPLE);
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setAttackScale(0.0F);
                    c.setPassive(true);
                    c.setHealth(1.0F);
                }
                rt.fnfSent = false;
                rt.fnfDone = false;
                music("", 3);
                forMembers(p -> {
                    giveEffect(p, MobEffects.DAMAGE_RESISTANCE, 20 * 120, 4);
                    giveEffect(p, MobEffects.REGENERATION, 20 * 120, 2);
                });
                clearHostiles();
                fx("clear", 10, 1.0F);
                stageCard(Stage.FNF);
                say("Колосс", "Я НЕ СДАМСЯ ТАК ПРОСТО!", 90);
            }
            case SECRET -> {
                barLook(rt.secretVariant >= 2 ? "Обещание Охотника" : "Тихий разлом", BossEvent.BossBarColor.WHITE);
                spreadMembers(fin, 5.0D, a.top + 1.0D);
                if (c != null) {
                    c.setInvulnerable(true);
                    c.setPassive(true);
                    c.setAttackScale(0.0F);
                    c.setSmashBlocks(false);
                    c.setForm(1);
                    c.teleportTo(fin.x, a.top + 12.0D, fin.z);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 12.0D, fin.z), 0.0D);
                    c.playAnimation(RiftColossusEntity.ANIM_COLLAPSE, 180);
                }
                arrive(s, "", -1);
                say(rt.secretVariant >= 2 ? "Охотник" : "Колосс",
                        rt.secretVariant >= 2 ? "На этот раз петля закончится. Я обещаю." : "Ты мог уничтожить меня... но выбрал услышать.",
                        120);
            }
            case DECAY -> {
                barLook("Колосс распадается", BossEvent.BossBarColor.GREEN);
                if (c != null) {
                    c.setBattleControlled(true);
                    c.setInvulnerable(true);
                    c.setPassive(false);
                    c.setForm(1);
                    c.setAttackScale(0.5F);
                    c.setHoverCenter(new Vec3(fin.x, a.top + 9.0D, fin.z), 4.0D);
                }
                rt.decayTotal = Config.SURVIVE_SECONDS.get() * 20L;
                rt.grabHits = 0;
                List<ServerPlayer> alive = alive();
                rt.grabbed = alive.isEmpty() ? null : alive.get(rt.random.nextInt(alive.size())).getUUID();
                rt.shrink = 0;
                music("", 3);
                arrive(s, "", -1);
                say("Колосс", "Если я исчезну... ты исчезнешь вместе со мной!", 100);
            }
            case SILENCE -> SilenceEnding.begin(rt.level);
            default -> {
            }
        }
        if (c != null) {
            int animation = switch (s) {
                case DOUBLE -> RiftColossusEntity.ANIM_MIRROR;
                case WORLDS -> RiftColossusEntity.ANIM_WORLD_FEAST;
                case ESCAPE -> RiftColossusEntity.ANIM_PURSUIT;
                case FACE -> RiftColossusEntity.ANIM_FACE_REVEAL;
                case DEAD -> RiftColossusEntity.ANIM_SOUL_CALL;
                case QUIET -> RiftColossusEntity.ANIM_REST;
                case END_OF_WORLD -> RiftColossusEntity.ANIM_APOCALYPSE;
                case HEART -> RiftColossusEntity.ANIM_HEARTBEAT;
                case OBLIVION -> RiftColossusEntity.ANIM_OBLIVION;
                case DECAY -> RiftColossusEntity.ANIM_COLLAPSE;
                default -> RiftColossusEntity.ANIM_NONE;
            };
            int duration = switch (s) {
                case DOUBLE, FACE, HEART -> 100;
                case WORLDS, DEAD, END_OF_WORLD, OBLIVION -> 120;
                case ESCAPE -> 72;
                case QUIET -> 80;
                case DECAY -> 180;
                default -> 1;
            };
            if (animation != RiftColossusEntity.ANIM_NONE) c.playAnimation(animation, duration);
        }
    }

    // ------------------------------------------------------------------ stage logic

    private static void tickColossus(RiftColossusEntity c) {
        if (c == null || rt.pending != null) {
            return;
        }
        if (rt.phase == 0) {
            double emergence = Mth.clamp(rt.stageTick / 100.0D, 0.0D, 1.0D);
            c.teleportTo(rt.ground.getX() + 0.5D, rt.ground.getY() + 1.0D,
                    rt.ground.getZ() - 12.0D + emergence * 6.0D);
            if (rt.stageTick % 3L == 0L) {
                double ring = 4.0D + emergence * 8.0D;
                for (int i = 0; i < 16; i++) {
                    double angle = i * Math.PI * 2.0D / 16.0D + rt.stageTick * 0.035D;
                    double x = rt.ground.getX() + 0.5D + Math.cos(angle) * ring;
                    double z = rt.ground.getZ() - 12.0D + Math.sin(angle) * ring * 0.22D;
                    rt.level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, rt.ground.getY() + 7.0D,
                            z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
                rt.level.sendParticles(ParticleTypes.ASH, c.getX(), c.getY() + 5.0D, c.getZ(),
                        12, 3.0D, 4.0D, 2.0D, 0.015D);
            }
            if (rt.stageTick >= 100L) {
                rt.phase = 1;
                if (rt.battlePortal != null) {
                    Entity portal = rt.level.getEntity(rt.battlePortal);
                    if (portal instanceof GiantRiftEntity rift) {
                        rift.shatter();
                    }
                    rt.battlePortal = null;
                }
                fx("shake", 48, 2.8F);
                fx("flash", 10, 0.7F);
                c.setBattlePhase(1);
                c.setInvulnerable(false);
                c.setPassive(false);
                c.setSmashBlocks(true);
                c.setAttackScale(1.0F);
                c.playAnimation(RiftColossusEntity.ANIM_APOCALYPSE, 55);
                say("Колосс", "Теперь посмотрим, сколько продержится твой мир.", 90);
            }
            return;
        }
        if (rt.phaseTransitioning) {
            if (rt.stageTick < rt.phaseAt) {
                return;
            }
            rt.phaseTransitioning = false;
            c.setInvulnerable(false);
            c.setPassive(false);
            c.setSmashBlocks(true);
            c.setAttackScale(rt.phase == 2 ? 1.3F : 1.65F);
            c.roar();
            return;
        }
        if (c.getHealth() <= rt.floorHp + 1.0F) {
            c.roar();
            c.setInvulnerable(true);
            fx("shake", 60, 3.0F);
            say("Колосс", "Хорошо. Тогда позови... своё отражение.", 80);
            goTo(Stage.DOUBLE);
            return;
        }
        float hp = c.getHealth() / c.getMaxHealth();
        int nextPhase = hp <= 0.81F ? 3 : (hp <= 0.90F ? 2 : 1);
        if (nextPhase > rt.phase) {
            rt.phase = nextPhase;
            rt.phaseTransitioning = true;
            rt.phaseAt = rt.stageTick + 55L;
            c.setBattlePhase(nextPhase);
            c.setInvulnerable(true);
            c.setPassive(true);
            c.setSmashBlocks(false);
            c.setAttackScale(0.0F);
            c.playAnimation(RiftColossusEntity.ANIM_PHASE_SHIFT, 55);
            fx("shake", 55, nextPhase == 3 ? 3.0F : 2.0F);
            fx("flash", 12, 0.55F);
            if (nextPhase == 2) {
                cinematic("СТАДИЯ 1|ФАЗА II · РАЗЛОМ", "РАЗЛОМ ИЗУЧАЕТ ТВОИ ХОДЫ", 80, 0xFFB070FF);
                say("Колосс", "Ты заставляешь меня менять правила.", 90);
            } else {
                cinematic("СТАДИЯ 1|ФАЗА III · ВОЗНЕСЕНИЕ", "НЕБО СГИБАЕТСЯ ПО МОЕЙ ВОЛЕ", 80, 0xFFFF5E9A);
                say("Колосс", "ХВАТИТ. Теперь я покажу настоящую катастрофу!", 100);
            }
        }
    }

    private static void spawnDouble(ServerPlayer p) {
        ShadowDoubleEntity d = ModEntities.SHADOW_DOUBLE.get().create(rt.level);
        if (d == null) {
            return;
        }
        double ang = rt.random.nextDouble() * Math.PI * 2.0D;
        double x = p.getX() + Math.cos(ang) * 9.0D;
        double z = p.getZ() + Math.sin(ang) * 9.0D;
        double y = rt.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(x), Mth.floor(z));
        d.moveTo(x, y, z, 0.0F, 0.0F);
        d.copyFrom(p);
        rt.level.addFreshEntity(d);
        rt.spawned.add(d.getUUID());
        rt.level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 1.0D, z, 40, 0.4D, 0.9D, 0.4D, 0.05D);
    }

    public static void onDoubleDied(ServerLevel level, ShadowDoubleEntity d) {
        if (rt != null) {
            rt.spawned.remove(d.getUUID());
        }
    }

    private static void tickDouble(RiftColossusEntity c) {
        pruneSpawned();
        if (rt.stageTick > 40 && rt.spawned.isEmpty() && rt.pending == null) {
            say("Колосс", "...Неплохо. Но это были лишь тени. Смотри шире.", 80);
            goTo(Stage.WORLDS);
        }
        if (rt.stageTick % 200 == 0 && c != null && rt.stageTick > 0) {
            c.roar();
        }
    }

    // -- waves

    private static void pruneSpawned() {
        rt.spawned.removeIf(id -> {
            Entity e = rt.level.getEntity(id);
            return e == null || !e.isAlive();
        });
    }

    private static void clearSpawned() {
        for (UUID id : rt.spawned) {
            Entity e = rt.level.getEntity(id);
            if (e != null && !(e instanceof RiftColossusEntity)) {
                e.discard();
            }
        }
        rt.spawned.clear();
        for (UUID id : rt.cameos) {
            Entity e = rt.level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
        rt.cameos.clear();
        for (UUID id : rt.anchors) {
            if (id != null) {
                Entity e = rt.level.getEntity(id);
                if (e != null) {
                    e.discard();
                }
            }
        }
        java.util.Arrays.fill(rt.anchors, null);
    }

    private static void clearHostiles() {
        AABB box = new AABB(Vec3.atCenterOf(rt.arena.finish).add(-70.0D, -40.0D, -70.0D), Vec3.atCenterOf(rt.arena.finish).add(70.0D, 60.0D, 70.0D));
        for (Mob m : rt.level.getEntitiesOfClass(Mob.class, box, m -> !(m instanceof RiftColossusEntity) && !(m instanceof VisitorEntity)
                && !rt.helpers.contains(m.getUUID()))) {
            m.discard();
        }
        for (LargeFireball f : rt.level.getEntitiesOfClass(LargeFireball.class, box)) {
            f.discard();
        }
    }

    private static Mob spawnMob(EntityType<?> type, double x, double y, double z, boolean shadow, double buff) {
        Entity e = type.create(rt.level);
        if (!(e instanceof Mob mob)) {
            return null;
        }
        mob.moveTo(x, y, z, rt.random.nextFloat() * 360.0F, 0.0F);
        mob.finalizeSpawn(rt.level, rt.level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null, null);
        mob.setPersistenceRequired();
        if (buff != 1.0D) {
            AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
                hp.setBaseValue(hp.getBaseValue() * buff);
                mob.setHealth(mob.getMaxHealth());
            }
        }
        if (shadow) {
            ServerScoreboard sb = rt.level.getScoreboard();
            PlayerTeam team = sb.getPlayerTeam(SHADOW_TEAM);
            if (team == null) {
                team = sb.addPlayerTeam(SHADOW_TEAM);
                team.setColor(ChatFormatting.GRAY);
            }
            sb.addPlayerToTeam(mob.getScoreboardName(), team);
            mob.setGlowingTag(true);
            mob.getPersistentData().putBoolean("cat_shadow", true);
            mob.setCustomName(Component.literal("Тень"));
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 600, 0, false, false));
        }
        rt.level.addFreshEntity(mob);
        rt.spawned.add(mob.getUUID());
        rt.level.sendParticles(ParticleTypes.SOUL, x, y + 1.0D, z, 8, 0.3D, 0.6D, 0.3D, 0.02D);
        return mob;
    }

    private static Vec3 ringPoint(BlockPos center, double minR, double maxR, double y) {
        double ang = rt.random.nextDouble() * Math.PI * 2.0D;
        double r = minR + rt.random.nextDouble() * (maxR - minR);
        return new Vec3(center.getX() + 0.5D + Math.cos(ang) * r, y, center.getZ() + 0.5D + Math.sin(ang) * r);
    }

    private static final EntityType<?>[][] WORLD_WAVES = {
            {EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.ZOMBIE,
                    EntityType.SKELETON, EntityType.SKELETON, EntityType.SKELETON, EntityType.SPIDER, EntityType.SPIDER},
            {EntityType.PILLAGER, EntityType.PILLAGER, EntityType.PILLAGER, EntityType.PILLAGER, EntityType.VINDICATOR,
                    EntityType.VINDICATOR, EntityType.VINDICATOR, EntityType.WITCH, EntityType.WITCH},
            {EntityType.BLAZE, EntityType.BLAZE, EntityType.BLAZE, EntityType.WITHER_SKELETON, EntityType.WITHER_SKELETON,
                    EntityType.WITHER_SKELETON, EntityType.WITHER_SKELETON, EntityType.PIGLIN_BRUTE},
            {EntityType.ENDERMAN, EntityType.ENDERMAN, EntityType.ENDERMAN, EntityType.ENDERMAN, EntityType.EVOKER,
                    EntityType.EVOKER, EntityType.RAVAGER, EntityType.VINDICATOR, EntityType.VINDICATOR}};

    private static void spawnCameos() {
        for (String id : Config.CAMEO_ENTITIES.get()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || !ForgeRegistries.ENTITY_TYPES.containsKey(rl)) {
                continue;
            }
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(rl);
            Entity e = type == null ? null : type.create(rt.level);
            if (e == null) {
                continue;
            }
            e.moveTo(rt.arena.main.getX() + 70.0D, rt.arena.main.getY() + 30.0D, rt.arena.main.getZ() + 20.0D, 90.0F, 0.0F);
            if (e instanceof Mob m) {
                m.setNoAi(true);
                m.setPersistenceRequired();
            }
            e.setInvulnerable(true);
            e.setNoGravity(true);
            rt.level.addFreshEntity(e);
            rt.cameos.add(e.getUUID());
        }
    }

    private static void spawnGuests() {
        for (int i = 0; i < 3; i++) {
            VisitorEntity v = ModEntities.VISITOR.get().create(rt.level);
            if (v == null) {
                continue;
            }
            Vec3 p = ringPoint(rt.arena.main, 3.0D, 8.0D, rt.arena.main.getY() + 1.0D);
            v.moveTo(p.x, p.y, p.z, 0.0F, 0.0F);
            v.setInvulnerable(true);
            rt.level.addFreshEntity(v);
            rt.cameos.add(v.getUUID());
        }
    }

    private static void tickWorlds(RiftColossusEntity c) {
        pruneSpawned();
        if (rt.stageTick % 40 == 0) {
            for (ServerPlayer p : alive()) {
                if (p.getY() < rt.arena.top - 14) {
                    p.hurt(rt.level.damageSources().fall(), 4.0F);
                    Vec3 m = Vec3.atBottomCenterOf(rt.arena.main).add(0.0D, 1.0D, 0.0D);
                    tp(p, m.x, m.y, m.z + 2.0D);
                }
            }
        }
        if (rt.pending != null) {
            return;
        }
        if (rt.wave < WORLD_WAVES.length) {
            if (rt.spawned.isEmpty() && rt.stageTick >= rt.nextWaveAt) {
                for (EntityType<?> type : WORLD_WAVES[rt.wave]) {
                    Vec3 p = ringPoint(rt.arena.main, 9.0D, 13.0D, rt.arena.main.getY() + 1.0D);
                    spawnMob(type, p.x, p.y, p.z, false, 1.5D);
                }
                rt.wave++;
                forMembers(p -> p.displayClientMessage(Component.literal("Волна " + rt.wave + " из " + WORLD_WAVES.length), true));
                rt.nextWaveAt = rt.stageTick + 120;
            }
        } else if (rt.spawned.isEmpty()) {
            say("Колосс", "Вам не убежать. Я иду.", 60);
            goTo(Stage.ESCAPE);
        }
        if (rt.stageTick > 20 * 60 * 6 && rt.pending == null) {
            goTo(Stage.ESCAPE);
        }
    }

    private static final DustParticleOptions CHAIN_DUST = new DustParticleOptions(new Vector3f(0.58F, 0.58F, 0.62F), 1.6F);

    /** The chase look: a white halo around the Colossus and grey chains that sway ahead of him towards the runners. */
    private static void chaseAura(RiftColossusEntity c) {
        double cx = c.getX();
        double cy = c.getY() + 4.0D;
        double cz = c.getZ();
        for (int i = 0; i < 8; i++) {
            double a = rt.random.nextDouble() * Math.PI * 2.0D;
            double r = 6.0D + rt.random.nextDouble() * 2.0D;
            rt.level.sendParticles(ParticleTypes.END_ROD, cx + Math.cos(a) * r, cy + Math.sin(a) * r * 0.9D, cz + (rt.random.nextDouble() - 0.5D) * 3.0D,
                    1, 0.0D, 0.0D, 0.0D, 0.01D);
        }
        double tick = rt.stageTick;
        for (int k = 0; k < 4; k++) {
            double len = 16.0D + 6.0D * Math.sin(tick * 0.05D + k);
            for (int i = 1; i <= 9; i++) {
                double f = i / 9.0D;
                double x = cx + 4.0D + f * len;
                double y = cy - 2.0D - Math.sin(f * Math.PI) * 3.5D + Math.sin(tick * 0.11D + k + f * 4.0D) * 1.4D * f;
                double z = cz + (k - 1.5D) * 3.0D + Math.sin(tick * 0.07D + k * 2.0D + f * 3.0D) * 2.2D * f;
                rt.level.sendParticles(CHAIN_DUST, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    private static void tickEscape(RiftColossusEntity c) {
        Arena a = rt.arena;
        double span = a.finish.getX() - a.start.getX();
        double best = 0.0D;
        for (ServerPlayer p : alive()) {
            best = Math.max(best, (p.getX() - a.start.getX()) / span);
        }
        double speed = 0.16D + 0.10D * Mth.clamp(best, 0.0D, 1.0D);
        if (rt.stageTick < 100) {
            speed = 0.0D;
        }
        rt.wallX += speed;
        if (c != null) {
            c.setHoverCenter(new Vec3(rt.wallX - 12.0D, a.top + 11.0D, a.start.getZ()), 0.0D);
        }
        int wx = Mth.floor(rt.wallX);
        for (int dz = -9; dz <= 9; dz += 1) {
            for (int dy = -5; dy <= 6; dy++) {
                BlockPos bp = new BlockPos(wx, a.top + dy, a.start.getZ() + dz);
                if (!rt.level.getBlockState(bp).isAir() && rt.level.getBlockState(bp).getBlock() != Blocks.BEDROCK) {
                    rt.level.setBlock(bp, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        if (rt.stageTick % 2 == 0) {
            rt.level.sendParticles(ParticleTypes.REVERSE_PORTAL, rt.wallX, a.top + 2.0D, a.start.getZ(),
                    90, 0.5D, 5.0D, 9.0D, 0.28D);
            rt.level.sendParticles(ParticleTypes.SQUID_INK, rt.wallX, a.top + 2.0D, a.start.getZ(),
                    55, 0.5D, 5.0D, 9.0D, 0.025D);
            rt.level.sendParticles(ParticleTypes.ASH, rt.wallX - 2.0D, a.top + 3.0D, a.start.getZ(),
                    35, 2.0D, 5.0D, 9.0D, 0.012D);
        }
        if (c != null && rt.stageTick % 4L == 0L) {
            chaseAura(c);
        }
        if (rt.stageTick % 12L == 0L) {
            ServerPlayer target = alive().stream().findFirst().orElse(null);
            if (target != null) {
                rt.level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        target.getX() - 8.0D, a.top + 1.0D, target.getZ(),
                        22, 5.0D, 1.0D, 5.0D, 0.015D);
            }
        }
        if (rt.stageTick % 8L == 0L) {
            int crumbleX = wx - 3;
            for (int dx = -2; dx <= 1; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    for (int dy = -1; dy <= 0; dy++) {
                        BlockPos broken = new BlockPos(crumbleX + dx, a.top + dy, a.start.getZ() + dz);
                        if (!rt.level.getBlockState(broken).isAir()
                                && rt.level.getBlockState(broken).getBlock() != Blocks.BEDROCK) {
                            rt.level.setBlock(broken, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
        boolean allFinished = !alive().isEmpty();
        for (ServerPlayer p : alive()) {
            if (p.getX() < rt.wallX + 1.0D) {
                if (p.tickCount % 10 == 0) {
                    p.hurt(rt.level.damageSources().magic(), 5.0F);
                }
                giveEffect(p, MobEffects.MOVEMENT_SLOWDOWN, 40, 1);
            } else if (p.onGround() && rt.stageTick % 5 == 0) {
                rt.lastSafe.put(p.getUUID(), p.position());
            }
            if (p.getY() < a.top - 15) {
                Vec3 target = a.start.getX() > 0 ? safePlatform(rt.wallX + 8.0D, p) : p.position();
                p.hurt(rt.level.damageSources().fall(), 2.0F);
                tp(p, target.x, target.y, target.z);
            }
            if (p.getX() < a.finish.getX() - 22.0D) {
                allFinished = false;
            }
        }
        if (allFinished && rt.pending == null) {
            music("escape", 2);
            say("Колосс", "...Ты быстрый. Но дальше бежать некуда.", 80);
            goTo(Stage.FACE);
        }
        if (rt.stageTick > 20 * 420 && rt.pending == null) {
            goTo(Stage.FACE);
        }
    }

    private static Vec3 safePlatform(double minX, ServerPlayer p) {
        for (BlockPos bp : rt.arena.platforms) {
            if (bp.getX() >= minX) {
                return new Vec3(bp.getX() + 0.5D, bp.getY() + 1.0D, bp.getZ() + 0.5D);
            }
        }
        return Vec3.atBottomCenterOf(rt.arena.finish).add(0.0D, 1.0D, 0.0D);
    }

    private static void tickFace(RiftColossusEntity c) {
        if (c == null) {
            return;
        }
        keepOnPlatform();
        if (c.getHealth() <= rt.floorHp + 1.0F && rt.pending == null) {
            c.roar();
            c.setInvulnerable(true);
            say("Колосс", "Нет... Я не позволю! ВСТАВАЙТЕ! Все, кого он убил!", 100);
            goTo(Stage.DEAD);
        }
    }

    private static void keepOnPlatform() {
        if (rt.stageTick % 20 != 0) {
            return;
        }
        for (ServerPlayer p : alive()) {
            if (p.getY() < rt.arena.top - 25) {
                Vec3 f = Vec3.atBottomCenterOf(rt.arena.finish).add(0.0D, 2.0D, 0.0D);
                tp(p, f.x + 6.0D, f.y, f.z);
                p.hurt(rt.level.damageSources().fall(), 3.0F);
            }
        }
    }

    // -- parade of the dead

    private static EntityType<?> pickDeadType() {
        BattleData d = BattleData.get(rt.level);
        List<EntityType<?>> pool = new ArrayList<>();
        for (Map.Entry<String, Integer> e : d.kills.entrySet()) {
            ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
            if (rl == null || !ForgeRegistries.ENTITY_TYPES.containsKey(rl)) {
                continue;
            }
            EntityType<?> t = ForgeRegistries.ENTITY_TYPES.getValue(rl);
            if (t == null || t == EntityType.PLAYER || t.is(Tags.EntityTypes.BOSSES) || t.getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
                continue;
            }
            int weight = Math.min(8, 1 + (int) Math.sqrt(e.getValue()));
            for (int i = 0; i < weight; i++) {
                pool.add(t);
            }
        }
        if (pool.isEmpty()) {
            return new EntityType<?>[] {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER,
                    EntityType.ENDERMAN, EntityType.WITCH, EntityType.PILLAGER}[rt.random.nextInt(7)];
        }
        return pool.get(rt.random.nextInt(pool.size()));
    }

    private static final int[] DEAD_WAVES = {6, 9, 12, 16, 22};

    private static void tickDead(RiftColossusEntity c) {
        pruneSpawned();
        keepOnPlatform();
        if (rt.phase == 0) {
            if (rt.wave < DEAD_WAVES.length) {
                if (rt.spawned.isEmpty() && rt.stageTick >= rt.nextWaveAt) {
                    int n = DEAD_WAVES[rt.wave];
                    for (int i = 0; i < n; i++) {
                        Vec3 p = ringPoint(rt.arena.finish, 16.0D, 24.0D, rt.arena.top + 1.0D);
                        spawnMob(pickDeadType(), p.x, p.y, p.z, true, 1.0D);
                    }
                    rt.wave++;
                    int w = rt.wave;
                    forMembers(pl -> pl.displayClientMessage(Component.literal("Тени: волна " + w + " из " + DEAD_WAVES.length), true));
                    rt.nextWaveAt = rt.stageTick + 140;
                }
            } else if (rt.spawned.isEmpty()) {
                rt.phase = 1;
                rt.phaseAt = rt.stageTick;
                music("dead", 2);
                say("Колосс", "...Они устали. А ты?", 80);
                forMembers(pl -> {
                    giveEffect(pl, MobEffects.REGENERATION, 400, 1);
                    pl.getFoodData().setFoodLevel(20);
                });
            }
        } else if (rt.phase == 1) {
            if (rt.stageTick - rt.phaseAt == 20 * 26) {
                rt.phase = 2;
                for (int i = 0; i < 3; i++) {
                    Vec3 p = ringPoint(rt.arena.finish, 14.0D, 20.0D, rt.arena.top + 1.0D);
                    spawnMob(i == 0 ? EntityType.RAVAGER : EntityType.IRON_GOLEM, p.x, p.y, p.z, true, 2.0D);
                }
                say("Колосс", "Последние. Самые громкие.", 60);
                fx("shake", 40, 1.5F);
            }
        } else if (rt.phase == 2 && rt.stageTick - rt.phaseAt >= 20 * 49 && rt.pending == null) {
            goTo(Stage.QUIET);
        }
    }

    // -- quiet room

    private static void spawnGift() {
        Vec3 q = Vec3.atBottomCenterOf(rt.arena.quiet).add(0.0D, 1.0D, 0.0D);
        for (int i = 0; i < 2; i++) {
            VisitorEntity v = ModEntities.VISITOR.get().create(rt.level);
            if (v != null) {
                v.moveTo(q.x + (i == 0 ? -3.5D : 3.5D), q.y, q.z + 3.0D, i == 0 ? 30.0F : -30.0F, 0.0F);
                v.setInvulnerable(true);
                rt.level.addFreshEntity(v);
                rt.cameos.add(v.getUUID());
            }
        }
    }

    private static void tickQuiet(RiftColossusEntity c) {
        Arena a = rt.arena;
        if (rt.stageTick == 100) {
            say("Гость", "Передохни. Ты хорошо держался. Мы кое-что для тебя припасли.", 120);
        }
        if (rt.stageTick == 260) {
            Vec3 q = Vec3.atBottomCenterOf(a.quiet).add(0.0D, 1.5D, 0.0D);
            drop(new ItemStack(ModItems.STABILITY_CHARM.get()), q);
            drop(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2), q);
            drop(new ItemStack(Items.TOTEM_OF_UNDYING, 2), q);
            drop(new ItemStack(Items.GOLDEN_CARROT, 16), q);
            drop(new ItemStack(Items.ARROW, 64), q);
            say("Гость", "Берите. Дальше будет только хуже.", 100);
            rt.level.playSound(null, q.x, q.y, q.z, SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 2.0F, 0.8F);
        }
        if (rt.stageTick % 100 == 0) {
            forMembers(p -> {
                giveEffect(p, MobEffects.REGENERATION, 200, 1);
                p.getFoodData().setFoodLevel(20);
            });
        }
        if (rt.stageTick == 20 * 62) {
            rt.arena.openDoor(rt.bg);
            music("quiet", 2);
            say("Гость", "Дверь открыта. Он ждёт вас снаружи.", 100);
        }
        if (rt.stageTick > 20 * 64 && rt.pending == null) {
            boolean out = false;
            for (ServerPlayer p : alive()) {
                if (p.getZ() < a.doorCenter().getZ() - 1.0D) {
                    out = true;
                }
            }
            if (out || rt.stageTick > 20 * 150) {
                goTo(Stage.END_OF_WORLD);
            }
        }
    }

    private static void drop(ItemStack stack, Vec3 pos) {
        ItemEntity item = new ItemEntity(rt.level, pos.x, pos.y, pos.z, stack);
        item.setDeltaMovement((rt.random.nextDouble() - 0.5D) * 0.2D, 0.25D, (rt.random.nextDouble() - 0.5D) * 0.2D);
        rt.level.addFreshEntity(item);
    }

    // -- end of the world

    private static void meteor(LivingEntity target, RiftColossusEntity c) {
        double ox = (rt.random.nextDouble() - 0.5D) * 24.0D;
        double oz = (rt.random.nextDouble() - 0.5D) * 24.0D;
        Vec3 from = target.position().add(ox, 38.0D + rt.random.nextInt(10), oz);
        Vec3 dir = target.position().add((rt.random.nextDouble() - 0.5D) * 4.0D, 0.0D, (rt.random.nextDouble() - 0.5D) * 4.0D).subtract(from).normalize();
        LargeFireball fb = new LargeFireball(rt.level, c != null ? c : target, dir.x, dir.y, dir.z, 2);
        fb.setPos(from.x, from.y, from.z);
        rt.level.addFreshEntity(fb);
    }

    private static void tickEndOfWorld(RiftColossusEntity c) {
        if (c == null) {
            return;
        }
        keepOnPlatform();
        List<ServerPlayer> alive = alive();
        if (!alive.isEmpty() && rt.stageTick % 16 == 0) {
            meteor(alive.get(rt.random.nextInt(alive.size())), c);
        }
        if (rt.stageTick % 700 == 600 && rt.shrink < 2) {
            double rOut = rt.shrink == 0 ? 28.0D : 25.0D;
            double rIn = rt.shrink == 0 ? 24.0D : 21.0D;
            rt.arena.removeRing(rt.bg, rIn, rOut);
            rt.shrink++;
            fx("shake", 40, 2.0F);
        }
        if (rt.stageTick % 260 == 120) {
            spawnCosmicAnomaly();
        }
        helperTick(c);
        if (c.getHealth() <= rt.floorHp + 1.0F && rt.pending == null) {
            c.roar();
            c.setInvulnerable(true);
            say("Колосс", "Мои... МОИ ЯКОРЯ!", 80);
            goTo(Stage.HEART);
        }
    }

    // -- heart of the rift

    private static void spawnCosmicAnomaly() {
        int nearby = rt.level.getEntitiesOfClass(SmallRiftEntity.class,
                new AABB(rt.arena.finish).inflate(52.0D, 36.0D, 52.0D)).size();
        if (nearby >= 8) {
            return;
        }
        for (int i = 0; i < 2 && nearby + i < 8; i++) {
            Vec3 pos = ringPoint(rt.arena.finish, 18.0D, 30.0D, rt.arena.top + 1.0D);
            SmallRiftEntity.spawn(rt.level, pos, 360, 1 + rt.random.nextInt(3));
        }
        rt.level.setWeatherParameters(0, 20 * 45, true, true);
        fx("shake", 24, 1.1F);
    }

    private static void spawnAnchors() {
        for (int i = 0; i < 4; i++) {
            if (rt.anchors[i] != null && rt.level.getEntity(rt.anchors[i]) != null) {
                continue;
            }
            BlockPos base = rt.arena.pillarBase(i).above(10);
            RiftAnchorEntity anchor = ModEntities.RIFT_ANCHOR.get().create(rt.level);
            if (anchor == null) {
                continue;
            }
            anchor.moveTo(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D, 0.0F, 0.0F);
            rt.level.addFreshEntity(anchor);
            rt.anchors[i] = anchor.getUUID();
        }
    }

    public static void onAnchorDied(ServerLevel level, RiftAnchorEntity anchor) {
        if (rt == null || rt.stage != Stage.HEART) {
            return;
        }
        if (rt.firstAnchorTick == 0L) {
            rt.firstAnchorTick = Math.max(1L, rt.stageTick);
            forMembers(p -> p.displayClientMessage(Component.literal("Первый якорь разбит! У вас 5 секунд!"), true));
        }
    }

    private static void tickHeart(RiftColossusEntity c) {
        keepOnPlatform();
        List<ServerPlayer> alive = alive();
        if (!alive.isEmpty() && rt.stageTick % 30 == 0 && c != null) {
            meteor(alive.get(rt.random.nextInt(alive.size())), c);
        }
        int living = 0;
        for (int i = 0; i < 4; i++) {
            UUID id = rt.anchors[i];
            Entity e = id == null ? null : rt.level.getEntity(id);
            if (e != null && e.isAlive()) {
                living++;
            }
        }
        if (rt.firstAnchorTick > 0L) {
            if (living == 0 && rt.pending == null) {
                fx("flash", 30, 1.0F);
                say("Колосс", "НЕТ...!", 60);
                if (c != null) {
                    c.roar();
                }
                rt.firstAnchorTick = 0L;
                goTo(Stage.OBLIVION);
            } else if (rt.stageTick - rt.firstAnchorTick > 100L) {
                rt.firstAnchorTick = 0L;
                for (UUID id : rt.anchors) {
                    Entity e = id == null ? null : rt.level.getEntity(id);
                    if (e instanceof LivingEntity le && le.isAlive()) {
                        le.setHealth(le.getMaxHealth());
                    }
                }
                spawnAnchors();
                fx("shake", 40, 3.0F);
                for (ServerPlayer p : alive) {
                    p.hurt(rt.level.damageSources().magic(), 8.0F);
                }
                forMembers(p -> p.displayClientMessage(Component.literal("Якоря восстановились! Бейте все четыре одновременно!"), true));
                say("Колосс", "Ха-ха! Поздно!", 50);
            }
        }
        if (rt.stageTick % 40 == 0 && c != null) {
            for (UUID id : rt.anchors) {
                Entity e = id == null ? null : rt.level.getEntity(id);
                if (e != null) {
                    Vec3 from = e.position().add(0.0D, 1.5D, 0.0D);
                    Vec3 to = c.position().add(0.0D, 9.0D, 0.0D);
                    for (int i = 0; i < 20; i++) {
                        Vec3 pt = from.lerp(to, i / 20.0D);
                        rt.level.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                    }
                }
            }
        }
        helperTick(c);
    }

    // -- oblivion

    private static void applyHpLoss(ServerPlayer p) {
        AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) {
            return;
        }
        inst.removeModifier(HP_MOD);
        double loss = Math.min(rt.hpSteps * 2.0D, Math.max(0.0D, inst.getBaseValue() - 6.0D));
        if (loss > 0.0D) {
            inst.addTransientModifier(new AttributeModifier(HP_MOD, "oblivion", -loss, AttributeModifier.Operation.ADDITION));
        }
        if (p.getHealth() > p.getMaxHealth()) {
            p.setHealth(p.getMaxHealth());
        }
    }

    private static void forgetSlot(ServerPlayer p) {
        Inventory inv = p.getInventory();
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            if (!inv.getItem(i).is(ModItems.FORGOTTEN.get()) && i != inv.selected) {
                candidates.add(i);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        int slot = candidates.get(rt.random.nextInt(candidates.size()));
        ItemStack stack = inv.getItem(slot);
        if (!stack.isEmpty()) {
            BattleData d = BattleData.get(rt.level);
            String key = p.getUUID().toString();
            ListTag list = d.stash.getList(key, 10);
            CompoundTag t = new CompoundTag();
            t.putInt("Slot", slot);
            t.put("Item", stack.save(new CompoundTag()));
            list.add(t);
            d.stash.put(key, list);
            d.setDirty();
        }
        inv.setItem(slot, new ItemStack(ModItems.FORGOTTEN.get()));
        p.displayClientMessage(Component.literal("Ты забываешь, что лежало в одной из ячеек..."), true);
    }

    static void restoreForgotten(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.FORGOTTEN.get())) {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        BattleData d = BattleData.get(p.serverLevel());
        String key = p.getUUID().toString();
        if (d.stash.contains(key)) {
            ListTag list = d.stash.getList(key, 10);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                ItemStack stack = ItemStack.of(t.getCompound("Item"));
                int slot = t.getInt("Slot");
                if (slot >= 0 && slot < 36 && inv.getItem(slot).isEmpty()) {
                    inv.setItem(slot, stack);
                } else if (!inv.add(stack)) {
                    p.drop(stack, false);
                }
            }
            d.stash.remove(key);
            d.setDirty();
        }
        AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
        if (inst != null) {
            inst.removeModifier(HP_MOD);
        }
    }

    public static void onLogin(ServerPlayer p) {
        if (rt == null) {
            restoreForgotten(p);
        }
    }

    private static void tickOblivion(RiftColossusEntity c) {
        if (c == null) {
            return;
        }
        keepOnPlatform();
        List<ServerPlayer> alive = alive();
        if (!alive.isEmpty() && rt.stageTick % 14 == 0) {
            meteor(alive.get(rt.random.nextInt(alive.size())), c);
        }
        if (rt.stageTick % 260 == 130) {
            rt.hpSteps = Math.min(rt.hpSteps + 1, 7);
            for (ServerPlayer p : alive) {
                applyHpLoss(p);
            }
            fx("shake", 30, 1.5F);
        }
        if (rt.stageTick % 300 == 150) {
            for (ServerPlayer p : alive) {
                forgetSlot(p);
            }
        }
        if (rt.stageTick % 900 == 800 && rt.shrink < 5) {
            double rOut = 24.0D - rt.shrink * 2.5D;
            rt.arena.removeRing(rt.bg, rOut - 3.0D, rOut + 6.0D);
            rt.shrink++;
        }
        helperTick(c);
        if (rt.secondRun && !rt.hunterSaid && rt.stageTick > 20 * 40) {
            hunterSacrifice();
        }
        if (c.getHealth() <= 2.0F && rt.pending == null) {
            goTo(Stage.FNF);
        }
    }

    // -- helpers (second run after the rollback)

    private static void spawnHelpers() {
        if (!rt.secondRun) {
            return;
        }
        for (String id : Config.HELPER_ENTITIES.get()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || !ForgeRegistries.ENTITY_TYPES.containsKey(rl)) {
                continue;
            }
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(rl);
            Entity e = type == null ? null : type.create(rt.level);
            if (e == null) {
                continue;
            }
            Vec3 p = ringPoint(rt.arena.finish, 4.0D, 8.0D, rt.arena.top + 1.0D);
            e.moveTo(p.x, p.y, p.z, 0.0F, 0.0F);
            if (e instanceof Mob m) {
                m.setPersistenceRequired();
            }
            rt.level.addFreshEntity(e);
            rt.helpers.add(e.getUUID());
            rt.level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y + 1.0D, p.z, 40, 0.4D, 0.9D, 0.4D, 0.2D);
        }
        if (!rt.helpers.isEmpty()) {
            say("Охотник", "Я пришёл, чтобы закончить это. Вместе.", 100);
        }
    }

    private static void helperTick(RiftColossusEntity c) {
        if (rt.helpers.isEmpty() || c == null) {
            return;
        }
        rt.helpers.removeIf(id -> {
            Entity e = rt.level.getEntity(id);
            return e == null || !e.isAlive();
        });
        if (rt.stageTick % 20 == 0) {
            for (UUID id : rt.helpers) {
                Entity e = rt.level.getEntity(id);
                if (e instanceof Mob m) {
                    m.setTarget(c);
                }
            }
        }
    }

    private static void hunterSacrifice() {
        rt.hunterSaid = true;
        if (rt.helpers.isEmpty()) {
            return;
        }
        say("Охотник", "Это... всё, что я могу. Живите.", 120);
        fx("flash", 40, 0.8F);
        for (UUID id : new ArrayList<>(rt.helpers)) {
            Entity e = rt.level.getEntity(id);
            if (e instanceof LivingEntity le) {
                rt.level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, le.getX(), le.getY() + 1.0D, le.getZ(), 80, 0.5D, 1.0D, 0.5D, 0.1D);
                RiftColossusEntity c = colossus();
                if (c != null) {
                    c.hurt(rt.level.damageSources().magic(), 40.0F);
                }
                le.discard();
            }
        }
        rt.helpers.clear();
    }

    // -- finale

    private static void tickFnf(RiftColossusEntity c) {
        if (!rt.fnfSent && rt.stageTick == 90) {
            rt.fnfSent = true;
            forMembers(p -> {
                if (!p.isSpectator()) {
                    ModNetwork.send(p, new Packets.FnfStart(true));
                }
            });
        }
        if (rt.fnfSent && !rt.fnfDone && rt.stageTick > 90 + 20 * 100) {
            onFnfDone(false, "C", 0, 1, 0);
        }
    }

    public static void onFnfResult(ServerPlayer player, boolean win, String rank, int accuracy, int misses, int maxCombo) {
        if (rt == null || rt.stage != Stage.FNF || rt.fnfDone || !rt.members.contains(player.getUUID())) {
            return;
        }
        onFnfDone(win, rank, accuracy, misses, maxCombo);
    }

    private static void onFnfDone(boolean win, String rank, int accuracy, int misses, int maxCombo) {
        rt.fnfDone = true;
        RiftColossusEntity c = colossus();
        boolean perfect = win && "S".equals(rank) && accuracy >= 95 && misses == 0;
        rt.secretVariant = perfect ? (rt.secondRun && maxCombo >= 40 ? 2 : 1) : 0;
        if (perfect) {
            say("Колосс", "...Ты услышал каждую ноту. Даже ту, которую я хотел скрыть.", 100);
            goTo(Stage.SECRET);
        } else if (win) {
            say("Колосс", "...Нет...", 60);
            goTo(Stage.DECAY);
        } else {
            if (c != null) {
                c.setHealth((float) Math.min(c.getMaxHealth() * Stage.OBLIVION.hpTop, 1.0D + c.getMaxHealth() * 0.2D));
            }
            say("Колосс", "Ха-ха-ха! Слишком слабо!", 80);
            fx("shake", 40, 2.0F);
            goTo(Stage.OBLIVION);
        }
    }

    // -- secret endings

    private static void tickSecret(RiftColossusEntity c) {
        if (c == null) {
            return;
        }
        if (rt.stageTick == 80L) {
            if (rt.secretVariant >= 2) {
                say("Охотник", "Первый мир я не смог спасти. Этот — смогу.", 100);
            } else {
                say("Колосс", "Разлом не исчезнет бесследно. Но теперь он больше не зовёт меня.", 100);
            }
            fx("flash", 20, 0.45F);
        }
        if (rt.stageTick >= 200L) {
            endSecret(c);
        }
    }

    // -- good ending

    private static void tickDecay(RiftColossusEntity c) {
        Arena a = rt.arena;
        if (c == null) {
            return;
        }
        if (rt.stageTick % 4 == 0) {
            rt.level.sendParticles(ParticleTypes.SQUID_INK, c.getX() + (rt.random.nextDouble() - 0.5D) * 14.0D,
                    c.getY() + rt.random.nextDouble() * 16.0D, c.getZ() + (rt.random.nextDouble() - 0.5D) * 14.0D, 6, 0.5D, 0.5D, 0.5D, 0.02D);
            rt.level.sendParticles(ParticleTypes.END_ROD, c.getX() + (rt.random.nextDouble() - 0.5D) * 14.0D,
                    c.getY() + rt.random.nextDouble() * 16.0D, c.getZ() + (rt.random.nextDouble() - 0.5D) * 14.0D, 2, 0.2D, 0.2D, 0.2D, 0.05D);
        }
        if (rt.grabbed != null) {
            ServerPlayer victim = rt.level.getServer().getPlayerList().getPlayer(rt.grabbed);
            if (victim == null || !victim.isAlive() || victim.isSpectator()) {
                rt.grabbed = null;
            } else {
                Vec3 hand = c.position().add(0.0D, 6.0D, 0.0D);
                victim.teleportTo(rt.level, hand.x, hand.y, hand.z, victim.getYRot(), victim.getXRot());
                victim.setDeltaMovement(Vec3.ZERO);
                victim.fallDistance = 0.0F;
                if (rt.stageTick % 20 == 0) {
                    float dmg = victim.getHealth() > 5.0F ? 1.0F : 0.0F;
                    if (dmg > 0.0F) {
                        victim.hurt(rt.level.damageSources().magic(), dmg);
                    }
                    victim.displayClientMessage(Component.literal("Бей по пальцам, чтобы вырваться! (" + rt.grabHits + "/12)"), true);
                }
            }
        }
        List<ServerPlayer> alive = alive();
        if (!alive.isEmpty() && rt.stageTick % 70 == 0) {
            meteor(alive.get(rt.random.nextInt(alive.size())), c);
        }
        if (rt.stageTick % 1100 == 900 && rt.shrink < 4) {
            double rOut = 27.0D - rt.shrink * 3.0D;
            rt.arena.removeRing(rt.bg, rOut - 3.0D, rOut + 6.0D);
            rt.shrink++;
            fx("shake", 40, 1.5F);
        }
        c.setHealth((float) Math.max(2.0D, c.getMaxHealth() * (1.0D - (double) rt.stageTick / rt.decayTotal)));
        if (rt.stageTick >= rt.decayTotal) {
            endGood(c);
        }
    }

    public static void onPlayerAttack(ServerPlayer player, Entity target) {
        if (rt == null || rt.stage != Stage.DECAY || !(target instanceof RiftColossusEntity)
                || rt.grabbed == null || !rt.grabbed.equals(player.getUUID())) {
            return;
        }
        rt.grabHits++;
        if (rt.grabHits >= 12) {
            rt.grabbed = null;
            Vec3 away = player.position().subtract(target.position()).normalize();
            player.setDeltaMovement(away.x * 1.4D, 0.6D, away.z * 1.4D);
            player.hurtMarked = true;
            fx("flash", 12, 0.6F);
            say("Колосс", "НЕТ! ВЕРНИСЬ!", 60);
            forMembers(p -> p.displayClientMessage(Component.literal("Ты вырвался! Продержись, пока он не исчезнет!"), true));
        }
    }

    private static void endGood(RiftColossusEntity c) {
        completeEnding(c, false);
    }

    private static void endSecret(RiftColossusEntity c) {
        completeEnding(c, true);
    }

    private static void completeEnding(RiftColossusEntity c, boolean secret) {
        State s = rt;
        ServerLevel battleLevel = s.level;
        ServerLevel returnLevel = s.returnLevel;
        BlockPos returnGround = s.returnGround;
        c.setBattleControlled(false);
        c.setInvulnerable(false);
        c.setNoAi(false);
        c.hurt(battleLevel.damageSources().genericKill(), Float.MAX_VALUE);
        fx("white_hold", 10, 1.0F);
        long day = returnLevel.getDayTime() / 24000L;
        returnLevel.setDayTime((day + 1L) * 24000L + 100L);

        for (GiantRiftEntity rift : battleLevel.getEntitiesOfClass(GiantRiftEntity.class,
                new AABB(s.ground).inflate(600.0D, 400.0D, 600.0D))) {
            rift.discard();
        }
        for (ServerPlayer p : members()) {
            restoreForgotten(p);
            if (p.isSpectator()) {
                GameType prev = s.prevMode.getOrDefault(p.getUUID(), GameType.SURVIVAL);
                p.setGameMode(prev);
            }
            p.setHealth(p.getMaxHealth());
            Vec3 home = s.originPositions.getOrDefault(p.getUUID(),
                    Vec3.atBottomCenterOf(returnGround).add(0.5D, 1.0D, 0.5D));
            float yaw = s.originYaw.getOrDefault(p.getUUID(), p.getYRot());
            float pitch = s.originPitch.getOrDefault(p.getUUID(), p.getXRot());
            p.teleportTo(returnLevel, home.x, home.y, home.z, yaw, pitch);
            p.removeAllEffects();
            p.giveExperienceLevels(10);
        }

        ItemEntity heart = new ItemEntity(returnLevel, returnGround.getX() + 0.5D,
                returnGround.getY() + 1.0D, returnGround.getZ() + 0.5D,
                new ItemStack(ModItems.RIFT_HEART.get()));
        returnLevel.addFreshEntity(heart);
        if (secret) {
            ItemEntity star = new ItemEntity(returnLevel, returnGround.getX() + 1.5D,
                    returnGround.getY() + 1.0D, returnGround.getZ() + 0.5D,
                    new ItemStack(Items.NETHER_STAR));
            returnLevel.addFreshEntity(star);
            Messages.title(returnLevel, Component.literal(s.secretVariant >= 2 ? "ОБЕЩАНИЕ ОХОТНИКА" : "ТИХИЙ РАЗЛОМ")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    Component.literal(s.secretVariant >= 2 ? "На этот раз ни один мир не будет забыт." : "Даже катастрофа может закончиться иначе."));
        } else {
            Messages.title(returnLevel, Component.literal("РАЗЛОМ ЗАКРЫТ").withStyle(ChatFormatting.GOLD),
                    Component.literal("Солнце снова встаёт. Острова остались в небе."));
        }
        for (UUID id : s.members) {
            ServerPlayer player = battleLevel.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
                ModNetwork.send(player, new Packets.Fx("clear", 80, 1.0F));
            }
        }
        cleanup(false);
    }

    // ------------------------------------------------------------------ events from outside

    public static void onPlayerDeath(ServerPlayer player) {
        if (rt == null || !rt.members.contains(player.getUUID())) {
            return;
        }
        rt.prevMode.putIfAbsent(player.getUUID(), GameType.SURVIVAL);
        Stage s = rt.stage;
        if (s.isHard() || s == Stage.DECAY) {
            rt.dead.add(player.getUUID());
            boolean any = false;
            for (UUID id : rt.members) {
                if (!rt.dead.contains(id)) {
                    any = true;
                }
            }
            if (!any) {
                rt.phaseAt = rt.stageTick;
                startSilence();
            }
        } else {
            rt.respawnAt.put(player.getUUID(), rt.stageTick + 80L);
        }
    }

    public static void onPlayerRespawn(ServerPlayer player) {
        if (rt == null || !rt.members.contains(player.getUUID())) {
            return;
        }
        if (rt.dead.contains(player.getUUID()) && rt.stage != Stage.SILENCE) {
            player.setGameMode(GameType.SPECTATOR);
            Vec3 f = Vec3.atBottomCenterOf(rt.arena.finish).add(0.0D, 12.0D, 0.0D);
            tp(player, f.x, f.y, f.z);
        } else if (rt.stage == Stage.SILENCE) {
            SilenceEnding.onRespawn(player);
        } else {
            rt.respawnAt.put(player.getUUID(), rt.stageTick + 40L);
        }
    }

    private static void returnPlayer(ServerPlayer p) {
        if (rt == null) {
            return;
        }
        Arena a = rt.arena;
        Vec3 pos;
        switch (rt.stage) {
            case COLOSSUS, DOUBLE -> pos = new Vec3(rt.ground.getX() + 0.5D, rt.ground.getY() + 1.0D, rt.ground.getZ() + 0.5D + 8.0D);
            case WORLDS -> pos = Vec3.atBottomCenterOf(a.main).add(0.0D, 1.0D, 3.0D);
            case ESCAPE -> pos = safePlatform(rt.wallX + 8.0D, p);
            case QUIET -> pos = Vec3.atBottomCenterOf(a.quiet).add(0.0D, 1.0D, 0.0D);
            default -> pos = Vec3.atBottomCenterOf(a.finish).add(8.0D, 1.0D, 0.0D);
        }
        tp(p, pos.x, pos.y, pos.z);
        giveEffect(p, MobEffects.DAMAGE_RESISTANCE, 100, 3);
    }

    public static void onKill(ServerLevel level, LivingEntity victim, Entity killer) {
        if (!(killer instanceof ServerPlayer) || victim instanceof net.minecraft.world.entity.player.Player) {
            return;
        }
        if (victim.getPersistentData().getBoolean("cat_shadow")) {
            return;
        }
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
        if (key != null && !CatastrophesIds.isOurs(key)) {
            BattleData.get(level).addKill(key.toString());
        }
    }

    public static void clampColossusDamage(RiftColossusEntity c, net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (rt == null || !c.isBattleControlled()) {
            return;
        }
        double floor = rt.floorHp;
        if (rt.stage == Stage.COLOSSUS && !rt.phaseTransitioning) {
            if (rt.phase <= 1) {
                floor = Math.max(floor, c.getMaxHealth() * 0.90D);
            } else if (rt.phase == 2) {
                floor = Math.max(floor, c.getMaxHealth() * 0.81D);
            }
        }
        double room = c.getHealth() - floor;
        if (room <= 0.0D) {
            event.setCanceled(true);
            return;
        } else if (event.getAmount() > room) {
            event.setAmount((float) room);
        }

        if (!event.isCanceled() && event.getAmount() > 0.0F
                && event.getSource().getEntity() instanceof ServerPlayer attacker
                && rt.members.contains(attacker.getUUID())) {
            rt.rage = Math.min(100.0D, rt.rage + Math.min(0.75D, event.getAmount() * 0.018D));
            c.setEvolutionState(Mth.clamp((int) Math.floor(rt.rage), 0, 100),
                    isEvolutionCombatStage() && Config.COLOSSUS_ADAPTATION_ENABLED.get()
                            ? rt.adaptationMode : RiftColossusEntity.ADAPT_BALANCED);
        }
    }

    // ------------------------------------------------------------------ endings

    static void startSilence() {
        if (rt == null || rt.stage == Stage.SILENCE) {
            return;
        }
        rt.pending = null;
        enterStage(Stage.SILENCE);
    }

    public static void onChoice(ServerPlayer player, String key, boolean yes) {
        SilenceEnding.onChoice(player, key, yes);
    }

    static State state() {
        return rt;
    }

    /** Ends the battle. */
    static void cleanup(boolean removeBoss) {
        if (rt == null) {
            return;
        }
        State s = rt;
        for (UUID id : new HashSet<>(s.members)) {
            ServerPlayer player = s.level.getServer().getPlayerList().getPlayer(id);
            if (player == null) continue;
            s.bar.removePlayer(player);
            AttributeInstance inst = player.getAttribute(Attributes.MAX_HEALTH);
            if (inst != null) {
                inst.removeModifier(HP_MOD);
            }
            if (player.level() == s.level && s.returnLevel != s.level) {
                Vec3 home = s.originPositions.getOrDefault(id,
                        Vec3.atBottomCenterOf(s.returnGround).add(0.5D, 1.0D, 0.5D));
                float yaw = s.originYaw.getOrDefault(id, player.getYRot());
                float pitch = s.originPitch.getOrDefault(id, player.getXRot());
                player.teleportTo(s.returnLevel, home.x, home.y, home.z, yaw, pitch);
            }
        }
        s.bar.removeAllPlayers();
        s.queue.clear();
        clearSpawned();
        for (UUID id : s.helpers) {
            Entity e = s.level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
        RiftColossusEntity c = colossus();
        if (c != null) {
            c.setBattleControlled(false);
            c.setEvolutionState(0, RiftColossusEntity.ADAPT_BALANCED);
            c.setInvulnerable(false);
            c.setPassive(false);
            c.setNoAi(false);
            c.setHoverCenter(null, 0.0D);
            if (removeBoss) {
                c.discard();
            }
        }
        BattleData d = BattleData.get(s.level);
        d.active = false;
        d.setDirty();
        rt = null;
    }

    public static int restoreErased(ServerLevel level) {
        return SilenceEnding.restoreErased(level);
    }

    public static void onServerStopped() {
        rt = null;
    }

    private static final class CatastrophesIds {
        static boolean isOurs(ResourceLocation key) {
            return "catastrophes".equals(key.getNamespace());
        }
    }
}
