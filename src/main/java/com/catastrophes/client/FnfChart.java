package com.catastrophes.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * A Codename Engine chart: strumLine 0 is the opponent (autoplay), strumLine 1 is the player.
 * Invalid external overrides fall back to the bundled chart instead of silently starting an empty song.
 */
public final class FnfChart {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_NOTES_PER_LINE = 10000;
    private static final double MAX_NOTE_TIME_MS = 10_000_000.0D;
    private static final double MAX_SUSTAIN_MS = 120_000.0D;

    public static final class Note {
        public final int lane;
        public final double time;
        public final double len;
        public int state; // player: 0 pending, 1 hit, 2 missed. opponent: 0 waiting, 1 fired
        public boolean holding;
        public boolean headHit;

        Note(int lane, double time, double len) {
            this.lane = lane;
            this.time = time;
            this.len = len;
        }
    }

    public final List<Note> opponent = new ArrayList<>();
    public final List<Note> player = new ArrayList<>();
    public double scrollSpeed = 2.0D;
    public double endTime;
    public String source = "";

    public static FnfChart load() {
        Path override = FMLPaths.CONFIGDIR.get().resolve("catastrophes").resolve("fnf-chart.json");
        if (Files.isRegularFile(override)) {
            try {
                return parse(Files.readString(override, StandardCharsets.UTF_8), "config override");
            } catch (Exception e) {
                LOG.warn("The FNF chart override is invalid; falling back to the bundled chart at {}", override, e);
            }
        }
        return loadBundled();
    }

    private static FnfChart loadBundled() {
        try (InputStream in = Minecraft.getInstance().getResourceManager()
                .open(new ResourceLocation("catastrophes", "fnf/chart.json"));
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
            return parse(text.toString(), "bundled");
        } catch (Exception e) {
            LOG.error("Cannot load the bundled FNF chart", e);
            return new FnfChart();
        }
    }

    private static FnfChart parse(String text, String source) {
        JsonElement parsed = JsonParser.parseString(text);
        if (!parsed.isJsonObject()) {
            throw new IllegalArgumentException("Chart root must be a JSON object");
        }

        JsonObject root = parsed.getAsJsonObject();
        JsonElement speedElement = root.get("scrollSpeed");
        double speed = speedElement == null ? 2.0D : speedElement.getAsDouble();
        if (!Double.isFinite(speed) || speed <= 0.0D || speed > 20.0D) {
            throw new IllegalArgumentException("scrollSpeed must be finite and between 0 and 20");
        }

        JsonArray lines = root.getAsJsonArray("strumLines");
        if (lines == null || lines.size() < 2) {
            throw new IllegalArgumentException("Chart must contain opponent and player strumLines");
        }

        FnfChart chart = new FnfChart();
        chart.source = source;
        chart.scrollSpeed = speed;
        int totalNotes = 0;

        for (int i = 0; i < 2; i++) {
            JsonElement lineElement = lines.get(i);
            if (!lineElement.isJsonObject()) {
                throw new IllegalArgumentException("strumLines[" + i + "] must be an object");
            }
            JsonObject line = lineElement.getAsJsonObject();
            JsonArray notes = line.getAsJsonArray("notes");
            if (notes == null) {
                throw new IllegalArgumentException("strumLines[" + i + "] is missing its notes array");
            }
            if (notes.size() > MAX_NOTES_PER_LINE) {
                throw new IllegalArgumentException("strumLines[" + i + "] exceeds " + MAX_NOTES_PER_LINE + " notes");
            }

            List<Note> target = i == 0 ? chart.opponent : chart.player;
            totalNotes += notes.size();
            for (JsonElement element : notes) {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("A note in strumLines[" + i + "] is not an object");
                }
                JsonObject note = element.getAsJsonObject();
                if (!note.has("id") || !note.has("time")) {
                    throw new IllegalArgumentException("A note is missing its id or time");
                }

                int lane = note.get("id").getAsInt();
                double time = note.get("time").getAsDouble();
                double sustain = note.has("sLen") ? note.get("sLen").getAsDouble() : 0.0D;
                if (!Double.isFinite(time) || time < 0.0D || time > MAX_NOTE_TIME_MS) {
                    throw new IllegalArgumentException("Note time is outside the supported range");
                }
                if (!Double.isFinite(sustain) || sustain < 0.0D || sustain > MAX_SUSTAIN_MS) {
                    throw new IllegalArgumentException("Note sustain length is outside the supported range");
                }
                if (lane < 0 || lane > 3) {
                    LOG.warn("Skipping FNF note with unsupported lane id {} in strumLines[{}]", lane, i);
                    continue;
                }
                target.add(new Note(lane, time, sustain < 60.0D ? 0.0D : sustain));
            }
        }

        if (totalNotes == 0 || chart.opponent.isEmpty() || chart.player.isEmpty()) {
            throw new IllegalArgumentException("Chart must have at least one valid note for each side");
        }

        Comparator<Note> byTime = Comparator.comparingDouble(note -> note.time);
        chart.opponent.sort(byTime);
        chart.player.sort(byTime);
        for (Note note : chart.opponent) {
            chart.endTime = Math.max(chart.endTime, note.time + note.len);
        }
        for (Note note : chart.player) {
            chart.endTime = Math.max(chart.endTime, note.time + note.len);
        }
        if (!Double.isFinite(chart.endTime) || chart.endTime <= 0.0D) {
            throw new IllegalArgumentException("Chart has no playable duration");
        }

        LOG.info("Loaded FNF chart from {}: {} opponent notes, {} player notes, {} seconds",
                chart.source, chart.opponent.size(), chart.player.size(), Math.round(chart.endTime / 1000.0D));
        return chart;
    }
}
