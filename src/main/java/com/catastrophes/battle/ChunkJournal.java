package com.catastrophes.battle;

import com.catastrophes.Config;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * Keeps a "day 0" snapshot of every chunk a player has loaded, erases chunks for the bad ending and puts
 * them back on request. Snapshots use the vanilla chunk format so they can also be written straight into region files.
 */
public final class ChunkJournal {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ConcurrentLinkedQueue<Long> LOADED = new ConcurrentLinkedQueue<>();
    private static final Deque<Task> TASKS = new ArrayDeque<>();
    private static int perTick = 4;
    private static int journalCount = -1;

    public record Task(ChunkPos pos, Path file, boolean erase) {
    }

    private ChunkJournal() {
    }

    // ------------------------------------------------------------------ paths

    public static Path root(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("catastrophes_journal");
    }

    public static Path dayZero(ServerLevel level) {
        return root(level).resolve("day0");
    }

    public static Path erased(ServerLevel level) {
        return root(level).resolve("erased");
    }

    private static Path file(Path dir, ChunkPos pos) {
        return dir.resolve("c." + pos.x + "." + pos.z + ".nbt");
    }

    public static List<ChunkPos> list(Path dir) {
        List<ChunkPos> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> s = Files.list(dir)) {
            s.forEach(p -> {
                String n = p.getFileName().toString();
                if (n.startsWith("c.") && n.endsWith(".nbt")) {
                    String[] parts = n.substring(2, n.length() - 4).split("\\.");
                    if (parts.length == 2) {
                        try {
                            out.add(new ChunkPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
                        } catch (NumberFormatException ignored) {
                            // not ours
                        }
                    }
                }
            });
        } catch (IOException e) {
            LOG.warn("Cannot list journal {}", dir, e);
        }
        return out;
    }

    // ------------------------------------------------------------------ recording

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!Config.JOURNAL_ENABLED.get() || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (LOADED.size() < 4096) {
            LOADED.add(event.getChunk().getPos().toLong());
        }
    }

    public static void tickRecording(ServerLevel level) {
        if (BattleManager.isActive() || SilenceEnding.busy()) {
            LOADED.clear();
            return;
        }
        for (int i = 0; i < 3; i++) {
            Long l = LOADED.poll();
            if (l == null) {
                return;
            }
            ChunkPos pos = new ChunkPos(l);
            Path dir = dayZero(level);
            Path f = file(dir, pos);
            if (Files.exists(f)) {
                continue;
            }
            if (journalCount < 0) {
                journalCount = list(dir).size();
            }
            if (journalCount >= Config.JOURNAL_CAP.get()) {
                continue;
            }
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) {
                continue;
            }
            if (write(level, chunk, f)) {
                journalCount++;
            }
        }
    }

    public static boolean write(ServerLevel level, ChunkAccess chunk, Path target) {
        try {
            Files.createDirectories(target.getParent());
            CompoundTag tag = ChunkSerializer.write(level, chunk);
            NbtIo.writeCompressed(tag, target.toFile());
            return true;
        } catch (Exception e) {
            LOG.warn("Cannot snapshot chunk {}", chunk.getPos(), e);
            return false;
        }
    }

    // ------------------------------------------------------------------ erasing

    /** Snapshots the chunk, then replaces all its sections with empty ones and resends it. */
    public static void eraseChunk(ServerLevel level, ChunkPos pos) {
        LevelChunk chunk = level.getChunk(pos.x, pos.z);
        Path f = file(erased(level), pos);
        if (!Files.exists(f)) {
            write(level, chunk, f);
        }
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new LevelChunkSection(biomes);
        }
        for (BlockPos bp : new ArrayList<>(chunk.getBlockEntitiesPos())) {
            chunk.removeBlockEntity(bp);
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
        chunk.setUnsaved(true);
        resend(level, chunk);
    }

    private static void resend(ServerLevel level, LevelChunk chunk) {
        List<ServerPlayer> watchers = level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
        if (watchers.isEmpty()) {
            return;
        }
        ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
        for (ServerPlayer p : watchers) {
            p.connection.send(packet);
        }
    }

    // ------------------------------------------------------------------ restoring

    public static void enqueue(List<Task> tasks, int chunksPerTick) {
        TASKS.addAll(tasks);
        perTick = Math.max(1, chunksPerTick);
    }

    public static int remaining() {
        return TASKS.size();
    }

    public static void clearTasks() {
        TASKS.clear();
    }

    public static void tickTasks(ServerLevel level) {
        for (int i = 0; i < perTick && !TASKS.isEmpty(); i++) {
            Task t = TASKS.poll();
            try {
                if (t.erase()) {
                    eraseChunk(level, t.pos());
                } else {
                    restoreChunk(level, t.pos(), t.file());
                }
            } catch (Exception e) {
                LOG.warn("Journal task failed for {}", t.pos(), e);
            }
        }
    }

    public static List<Task> restoreTasks(ServerLevel level, BlockPos around, boolean dayZeroFirst) {
        List<ChunkPos> day0 = list(dayZero(level));
        List<ChunkPos> gone = list(erased(level));
        List<Task> out = new ArrayList<>();
        Set<ChunkPos> done = new java.util.HashSet<>();
        for (ChunkPos p : day0) {
            if (dayZeroFirst) {
                out.add(new Task(p, file(dayZero(level), p), false));
                done.add(p);
            }
        }
        for (ChunkPos p : gone) {
            if (!done.contains(p)) {
                out.add(new Task(p, file(erased(level), p), false));
            }
        }
        out.sort(Comparator.comparingDouble(t -> {
            double dx = t.pos().getMiddleBlockX() - around.getX();
            double dz = t.pos().getMiddleBlockZ() - around.getZ();
            return dx * dx + dz * dz;
        }));
        return out;
    }

    public static void restoreChunk(ServerLevel level, ChunkPos pos, Path file) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(file.toFile());
        if (tag == null) {
            return;
        }
        LevelChunk live = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (live == null) {
            level.getChunkSource().chunkMap.write(pos, tag);
            return;
        }
        ProtoChunk proto = ChunkSerializer.read(level, level.getPoiManager(), pos, tag);
        LevelChunkSection[] src = proto.getSections();
        LevelChunkSection[] dst = live.getSections();
        for (int i = 0; i < dst.length && i < src.length; i++) {
            dst[i] = src[i];
        }
        for (BlockPos bp : new ArrayList<>(live.getBlockEntitiesPos())) {
            live.removeBlockEntity(bp);
        }
        ListTag bes = tag.getList("block_entities", 10);
        for (int i = 0; i < bes.size(); i++) {
            CompoundTag be = bes.getCompound(i);
            BlockPos bp = new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z"));
            BlockEntity entity = BlockEntity.loadStatic(bp, live.getBlockState(bp), be);
            if (entity != null) {
                live.setBlockEntity(entity);
            }
        }
        Heightmap.primeHeightmaps(live, EnumSet.allOf(Heightmap.Types.class));
        live.setUnsaved(true);
        try {
            level.getChunkSource().getLightEngine().lightChunk(live, false)
                    .thenRun(() -> level.getServer().execute(() -> resend(level, live)));
        } catch (Exception e) {
            resend(level, live);
        }
    }

    public static void deleteDir(Path dir) {
        File[] files = dir.toFile().listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
    }
}
