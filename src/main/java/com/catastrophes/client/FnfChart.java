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
 * A Codename Engine chart (the friend's chart): strumLine 0 is the opponent (the Colossus, autoplay), strumLine 1 is the player.
 * An override can be dropped into config/catastrophes/fnf-chart.json, it wins over the bundled one.
 */
public final class FnfChart {
    private static final Logger LOG = LogUtils.getLogger();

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
        FnfChart chart = new FnfChart();
        String text = null;
        try {
            Path override = FMLPaths.CONFIGDIR.get().resolve("catastrophes").resolve("fnf-chart.json");
            if (Files.exists(override)) {
                text = Files.readString(override, StandardCharsets.UTF_8);
                chart.source = "config override";
            }
        } catch (Exception e) {
            LOG.warn("Cannot read the chart override", e);
        }
        if (text == null) {
            try (InputStream in = Minecraft.getInstance().getResourceManager()
                    .open(new ResourceLocation("catastrophes", "fnf/chart.json"));
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                text = sb.toString();
                chart.source = "bundled";
            } catch (Exception e) {
                LOG.error("Cannot read the bundled chart", e);
                return chart;
            }
        }
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            if (root.has("scrollSpeed")) {
                chart.scrollSpeed = root.get("scrollSpeed").getAsDouble();
            }
            JsonArray lines = root.getAsJsonArray("strumLines");
            for (int i = 0; i < lines.size() && i < 2; i++) {
                JsonObject line = lines.get(i).getAsJsonObject();
                List<Note> target = i == 0 ? chart.opponent : chart.player;
                for (JsonElement el : line.getAsJsonArray("notes")) {
                    JsonObject n = el.getAsJsonObject();
                    int id = n.get("id").getAsInt();
                    if (id < 0 || id > 3) {
                        continue;
                    }
                    double len = n.has("sLen") ? n.get("sLen").getAsDouble() : 0.0D;
                    target.add(new Note(id, n.get("time").getAsDouble(), len < 60.0D ? 0.0D : len));
                }
            }
        } catch (Exception e) {
            LOG.error("Cannot parse the chart", e);
        }
        Comparator<Note> byTime = Comparator.comparingDouble(n -> n.time);
        chart.opponent.sort(byTime);
        chart.player.sort(byTime);
        for (Note n : chart.opponent) {
            chart.endTime = Math.max(chart.endTime, n.time + n.len);
        }
        for (Note n : chart.player) {
            chart.endTime = Math.max(chart.endTime, n.time + n.len);
        }
        return chart;
    }
}
