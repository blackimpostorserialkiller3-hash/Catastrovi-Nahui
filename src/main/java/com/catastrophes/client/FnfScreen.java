package com.catastrophes.client;

import com.catastrophes.ClientConfig;
import com.catastrophes.entity.RiftColossusEntity;
import com.catastrophes.net.ModNetwork;
import com.catastrophes.net.Packets;
import com.catastrophes.registry.ModEntities;
import com.catastrophes.registry.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * The Colossus' last stand: a Friday-Night-Funkin' style song duel. The Colossus (left, autoplay, black notes with a shaking
 * white star) and the player (right, own skin, classic arrows). Both are real 3D models.
 */
public class FnfScreen extends Screen {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int[] LANE_COLOR = {0xC24B99, 0x00FFFF, 0x12FA05, 0xF9393F};
    private static final double WINDOW_SHIT = 160.0D;
    private static final double LEAD_IN_MS = 3600.0D;

    private final boolean wantOverlay;
    private double openedAtMs;
    private FnfChart chart;
    private long startAt;
    private boolean audioStarted;
    private SoundInstance song;
    private boolean finished;
    private long finishedAt;
    private boolean finalWin;
    private boolean resultSent;
    private String chartError;
    private boolean puppetRenderFailureLogged;
    private int hitLane = -1;
    private int fnfPhase = -1;
    private double phaseChangedAt = -99999.0D;
    private double lastPlayerHitAt = -99999.0D;
    private double lastPlayerMissAt = -99999.0D;
    private double lastOpponentHitAt = -99999.0D;
    private double lastOpponentMissAt = -99999.0D;
    private int playerActionLane = -1;
    private int opponentActionLane = -1;
    private double cameraKickAt = -99999.0D;
    private float cameraKickStrength;
    private long openedAtNanos;

    private final boolean[] down = new boolean[4];
    private final double[] playerHoldStart = {-1.0D, -1.0D, -1.0D, -1.0D};
    private final double[] playerHoldEnd = {-1.0D, -1.0D, -1.0D, -1.0D};
    private final double[] opponentHoldStart = {-1.0D, -1.0D, -1.0D, -1.0D};
    private final double[] opponentHoldEnd = {-1.0D, -1.0D, -1.0D, -1.0D};
    private final long[] pressFlash = new long[4];
    private final double[] oppLit = new double[4];

    private float health = 0.55F;
    private int score;
    private int combo;
    private int maxCombo;
    private int misses;
    private int judged;
    private double accuracyPoints;
    private String judge = "";
    private int judgeColor = 0xFFFFFF;
    private double judgeAt = -99999.0D;

    private double oppUntil = -1.0D;
    private int oppLane = -1;
    private double plUntil = -1.0D;
    private int plLane = -1;
    private double plMissUntil = -1.0D;

    private FnfOverlay overlay;
    private RiftColossusEntity colossus;
    private RemotePlayer puppet;

    public FnfScreen(boolean overlay) {
        super(Component.literal("Colossus"));
        this.wantOverlay = overlay;
    }

    @Override
    protected void init() {
        if (chart != null) {
            return;
        }
        chart = FnfChart.load();
        openedAtNanos = System.nanoTime();
        startAt = openedAtNanos + (long) (LEAD_IN_MS * 1.0E6D);
        if (chart.opponent.isEmpty() || chart.player.isEmpty() || chart.endTime <= 0.0D) {
            chartError = "FNF chart is missing or invalid. Check latest.log.";
            finished = true;
            finalWin = false;
            finishedAt = System.nanoTime();
            LOG.error("FNF finale cannot start: no playable chart was loaded (source='{}')", chart.source);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.level != null && mc.player != null) {
                colossus = ModEntities.COLOSSUS.get().create(mc.level);
                if (colossus != null) {
                    colossus.setFormNow(0);
                }
                puppet = new RemotePlayer(mc.level, mc.player.getGameProfile());
            }
        } catch (Exception e) {
            colossus = null;
            puppet = null;
        }
        if (wantOverlay && colossus != null && ClientConfig.DESKTOP_OVERLAY.get() && FnfOverlay.supported()) {
            FnfOverlay o = new FnfOverlay();
            if (o.open()) {
                overlay = o;
            }
        }
    }

    // ------------------------------------------------------------------ clock

    private double now() {
        return (System.nanoTime() - startAt) / 1.0E6D + ClientConfig.FNF_OFFSET_MS.get();
    }

    // ------------------------------------------------------------------ input

    private static int laneOf(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> 0;
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> 1;
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> 2;
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> 3;
            default -> -1;
        };
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_F10) {
            closeOverlay(true);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            closeOverlay(false);
            finish(false);
            return true;
        }
        int lane = laneOf(key);
        if (lane < 0 || finished) {
            return super.keyPressed(key, scan, mods);
        }
        if (!down[lane]) {
            down[lane] = true;
            press(lane);
        }
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        int lane = laneOf(key);
        if (lane >= 0) {
            down[lane] = false;
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    private void press(int lane) {
        double t = now();
        pressFlash[lane] = System.nanoTime();
        plLane = lane;
        plUntil = t + 260.0D;
        if (!audioStarted) {
            return;
        }
        FnfChart.Note best = null;
        double bestDt = WINDOW_SHIT + 1.0D;
        for (FnfChart.Note n : chart.player) {
            if (n.state != 0 || n.lane != lane) {
                continue;
            }
            double dt = Math.abs(n.time - t);
            if (n.time - t > WINDOW_SHIT) {
                break;
            }
            if (dt < bestDt) {
                bestDt = dt;
                best = n;
            }
        }
        if (best == null) {
            return; // ghost tap
        }
        best.state = 1;
        best.headHit = true;
        best.holding = best.len > 0.0D;
        hitLane = lane;
        playerActionLane = lane;
        lastPlayerHitAt = t;
        if (best.len > 0.0D) {
            playerHoldStart[lane] = t;
            playerHoldEnd[lane] = best.time + best.len;
        } else {
            playerHoldStart[lane] = -1.0D;
            playerHoldEnd[lane] = -1.0D;
        }
        cameraKickAt = t;
        cameraKickStrength = bestDt <= 45.0D ? 1.15F : 0.55F;
        if (bestDt <= 45.0D) {
            rate("SICK!!", 0x7FFFFF, 350, 1.0D, 0.05F);
        } else if (bestDt <= 90.0D) {
            rate("GOOD", 0x7FFF7F, 200, 0.8D, 0.035F);
        } else if (bestDt <= 135.0D) {
            rate("BAD", 0xFFB060, 100, 0.5D, 0.012F);
        } else {
            rate("SHIT", 0xFF6060, 50, 0.25D, -0.01F);
        }
    }

    private void rate(String text, int color, int points, double acc, float hp) {
        judge = text;
        judgeColor = color;
        judgeAt = now();
        score += points + combo;
        combo++;
        maxCombo = Math.max(maxCombo, combo);
        judged++;
        accuracyPoints += acc;
        health = Math.min(1.0F, health + hp);
    }

    private void miss(FnfChart.Note n) {
        n.state = 2;
        hitLane = -1;
        playerActionLane = n.lane;
        lastPlayerMissAt = now();
        playerHoldStart[n.lane] = -1.0D;
        playerHoldEnd[n.lane] = -1.0D;
        cameraKickAt = now();
        cameraKickStrength = 1.8F;
        combo = 0;
        misses++;
        judged++;
        health -= 0.055F;
        judge = "MISS";
        judgeColor = 0xFF4040;
        judgeAt = now();
        plMissUntil = now() + 420.0D;
        plLane = n.lane;
        plUntil = plMissUntil;
    }

    // ------------------------------------------------------------------ logic

    @Override
    public void tick() {
        if (colossus != null) {
            double t = now();
            colossus.puppetTick(oppUntil > t);
        }
        if (puppet != null) {
            puppet.tickCount++;
        }
    }

    private void startAudio() {
        if (audioStarted) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            var holder = ModSounds.MUSIC.get("fnf");
            if (holder == null) {
                throw new IllegalStateException("The FNF sound event was not registered");
            }
            SoundEvent event = holder.get();
            song = new SimpleSoundInstance(event.getLocation(), SoundSource.MUSIC,
                    (float) (double) ClientConfig.FNF_VOLUME.get(), 1.0F,
                    SoundInstance.createUnseededRandom(), false, 0,
                    SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true);
            mc.getSoundManager().play(song);
        } catch (RuntimeException e) {
            song = null;
            LOG.error("Could not start the FNF soundtrack; continuing in silent mode", e);
        } finally {
            // A missing/failed sound must not freeze note timing or the battle screen.
            audioStarted = true;
        }
    }

    private void update(double t) {
        if (!audioStarted && t >= 0.0D) {
            startAudio();
        }
        if (!audioStarted || finished) {
            return;
        }
        updateFNFPhase(t);
        for (FnfChart.Note n : chart.opponent) {
            if (n.state == 0 && n.time <= t) {
                n.state = 1;
                oppLane = n.lane;
                opponentActionLane = n.lane;
                lastOpponentHitAt = n.time;
                double end = n.time + Math.max(n.len, 190.0D);
                oppUntil = Math.max(oppUntil, end);
                oppLit[n.lane] = end;
                if (n.len > 0.0D) {
                    opponentHoldStart[n.lane] = n.time;
                    opponentHoldEnd[n.lane] = n.time + n.len;
                }
            } else if (n.time > t) {
                break;
            }
        }
        for (FnfChart.Note n : chart.player) {
            if (n.state == 0 && t - n.time > WINDOW_SHIT) {
                miss(n);
            } else if (n.state == 1 && n.holding) {
                double end = n.time + n.len;
                if (t >= end - 20.0D) {
                    n.holding = false;
                    playerHoldStart[n.lane] = -1.0D;
                    playerHoldEnd[n.lane] = -1.0D;
                    health = Math.min(1.0F, health + 0.03F);
                    plUntil = Math.max(plUntil, t + 120.0D);
                } else if (!down[n.lane]) {
                    n.holding = false;
                    playerHoldStart[n.lane] = -1.0D;
                    playerHoldEnd[n.lane] = -1.0D;
                    health -= 0.025F;
                    combo = 0;
                    lastPlayerMissAt = t;
                } else {
                    plLane = n.lane;
                    plUntil = Math.max(plUntil, t + 120.0D);
                }
            } else if (n.time - t > 2000.0D) {
                break;
            }
        }
        if (health <= 0.0F) {
            health = 0.0F;
            finish(false);
        } else if (t > chart.endTime + 1800.0D) {
            finish(true);
        }
    }

    private void updateFNFPhase(double t) {
        int next;
        if (t < 0.0D) {
            next = 0;
        } else {
            double progress = Mth.clamp(t / Math.max(1.0D, chart.endTime), 0.0D, 1.0D);
            next = progress < 0.34D ? 1 : (progress < 0.70D ? 2 : 3);
        }
        if (next != fnfPhase) {
            fnfPhase = next;
            phaseChangedAt = t;
            cameraKickAt = t;
            cameraKickStrength = next == 3 ? 3.2F : (next == 2 ? 2.2F : 1.5F);
        }
    }

    private float phaseProgress(double t) {
        double start = fnfPhase == 1 ? 0.0D : fnfPhase == 2 ? chart.endTime * 0.34D : chart.endTime * 0.70D;
        double end = fnfPhase == 1 ? chart.endTime * 0.34D : fnfPhase == 2 ? chart.endTime * 0.70D : chart.endTime;
        return (float) Mth.clamp((t - start) / Math.max(1.0D, end - start), 0.0D, 1.0D);
    }

    private String phaseName() {
        return switch (fnfPhase) {
            case 1 -> "RIFT AWAKENING";
            case 2 -> "REALITY FRACTURE";
            case 3 -> "LAST RESONANCE";
            default -> "THE LAST SONG";
        };
    }

    private int phaseAccent() {
        return switch (fnfPhase) {
            case 1 -> 0xFFB078FF;
            case 2 -> 0xFF59D7FF;
            case 3 -> 0xFFFF5E9A;
            default -> 0xFFB078FF;
        };
    }

    private void drawPixelIcon(GuiGraphics g, int centerX, int centerY, int size, boolean colossusSide, int expression, float intensity) {
        int half = Math.max(9, size / 2);
        int x = centerX - half;
        int y = centerY - half;
        int border = colossusSide ? 0xFF9A55FF : 0xFF64E9FF;
        int panel = colossusSide ? 0xFF170D2A : 0xFF071A28;
        g.fill(x - 3, y - 3, x + half * 2 + 3, y + half * 2 + 3, 0xFF03030A);
        g.fill(x - 2, y - 2, x + half * 2 + 2, y + half * 2 + 2, border);
        g.fill(x, y, x + half * 2, y + half * 2, panel);
        if (colossusSide) {
            int face = 0xFF332047;
            int horn = expression == 2 ? 0xFF4D86A8 : 0xFF8E54C9;
            g.fill(x + half / 2, y + 3, x + half * 3 / 2, y + half * 2 - 3, face);
            g.fill(x + 3, y + 3, x + half / 2 + 2, y + half / 2, horn);
            g.fill(x + half * 3 / 2 - 2, y + 3, x + half * 2 - 3, y + half / 2, horn);
            g.fill(x + half / 2, y + 1, x + half, y + half + 2, 0xFF080610);
            int eye = expression == 2 ? 0xFF69DFFF : (expression == 0 ? 0xFFFFB7FF : 0xFFFF4C8E);
            int eyeY = y + half / 2;
            if (expression == 1) {
                g.fill(x + half / 2 - 2, eyeY, x + half / 2 + 5, eyeY + 2, eye);
                g.fill(x + half + 3, eyeY, x + half + 10, eyeY + 2, eye);
            } else {
                g.fill(x + half / 2 - 1, eyeY, x + half / 2 + 5, eyeY + 4, eye);
                g.fill(x + half + 3, eyeY, x + half + 9, eyeY + 4, eye);
            }
            if (expression == 0) {
                g.fill(x + half - 4, y + half + 6, x + half + 5, y + half + 9, 0xFFFF82D4);
                g.fill(x + half - 2, y + half + 5, x + half + 3, y + half + 7, 0xFFFFFFFF);
            } else if (expression == 2) {
                g.fill(x + half - 5, y + half + 7, x + half + 6, y + half + 9, 0xFF66D7FF);
            } else {
                g.fill(x + half - 3, y + half + 6, x + half + 4, y + half + 8, 0xFFBC75FF);
            }
            g.fill(x + 1, y + half, x + 4, y + half + 5, 0xFF0A0710);
            g.fill(x + half * 2 - 4, y + half, x + half * 2 - 1, y + half + 5, 0xFF0A0710);
        } else {
            g.fill(x + half / 2 - 2, y + 2, x + half * 3 / 2 + 2, y + half * 2 - 2, 0xFFB67C59);
            g.fill(x + half / 2 - 2, y + 2, x + half * 3 / 2 + 2, y + half / 2 + 1, 0xFF332A43);
            g.fill(x + half / 2 - 4, y + 1, x + half / 2 + 3, y + half, 0xFF332A43);
            g.fill(x + half + 2, y + 1, x + half * 3 / 2 + 4, y + half / 2, 0xFF332A43);
            int eye = expression == 2 ? 0xFF243A58 : 0xFF151323;
            if (expression == 2) {
                g.fill(x + half / 2 - 1, y + half / 2 + 1, x + half / 2 + 6, y + half / 2 + 3, eye);
                g.fill(x + half + 2, y + half / 2 + 1, x + half + 9, y + half / 2 + 3, eye);
            } else {
                g.fill(x + half / 2, y + half / 2 - 1, x + half / 2 + 5, y + half / 2 + 4, eye);
                g.fill(x + half + 3, y + half / 2 - 1, x + half + 8, y + half / 2 + 4, eye);
            }
            if (expression == 0) {
                g.fill(x + half - 3, y + half + 6, x + half + 4, y + half + 8, 0xFF592C40);
                g.fill(x + half - 1, y + half + 8, x + half + 2, y + half + 9, 0xFFFFFFFF);
            } else if (expression == 2) {
                g.fill(x + half - 2, y + half + 5, x + half + 3, y + half + 10, 0xFF341B34);
            } else {
                g.fill(x + half - 2, y + half + 7, x + half + 3, y + half + 9, 0xFF5E3347);
            }
        }
        if (intensity > 0.05F) {
            int glowAlpha = (int) (intensity * 65.0F);
            g.fill(x - 1, y - 1, x + half * 2 + 1, y + 1, (glowAlpha << 24) | (border & 0x00FFFFFF));
        }
    }

    private int playerExpression(double t) {
        if (lastPlayerMissAt > lastPlayerHitAt && t - lastPlayerMissAt < 620.0D) return 2;
        if (t - lastPlayerHitAt < 280.0D) return 0;
        return 1;
    }

    private int colossusExpression(double t) {
        if (lastOpponentMissAt > lastOpponentHitAt && t - lastOpponentHitAt < 280.0D) return 0;
        return 1;
    }

    private int accuracyPercent() {
        return judged <= 0 ? 0 : Mth.clamp((int) Math.round(accuracyPoints / judged * 100.0D), 0, 100);
    }

    private String rank() {
        int accuracy = accuracyPercent();
        if (accuracy >= 95) return "S";
        if (accuracy >= 90) return "A";
        if (accuracy >= 80) return "B";
        return "C";
    }

    private void finish(boolean win) {
        if (finished) {
            return;
        }
        finished = true;
        finalWin = win;
        finishedAt = System.nanoTime();
        if (song != null) {
            Minecraft.getInstance().getSoundManager().stop(song);
        }
        closeOverlay(false);
    }

    private void closeAndReport() {
        if (!resultSent) {
            resultSent = true;
            ModNetwork.sendToServer(new Packets.FnfResult(finalWin, rank(), accuracyPercent(), misses, maxCombo));
        }
        this.onClose();
    }

    private void closeOverlay(boolean forever) {
        if (overlay != null) {
            overlay.close();
            overlay = null;
        }
        if (forever) {
            FnfOverlay.disable();
        }
    }

    @Override
    public void removed() {
        closeOverlay(false);
        if (song != null) {
            Minecraft.getInstance().getSoundManager().stop(song);
        }
        if (!resultSent) {
            resultSent = true;
            ModNetwork.sendToServer(new Packets.FnfResult(false, rank(), accuracyPercent(), misses, maxCombo));
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ drawing primitives

    private static BufferBuilder begin() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        return bb;
    }

    private static void end(BufferBuilder bb) {
        BufferUploader.drawWithShader(bb.end());
        RenderSystem.enableCull();
    }

    private static void vtx(BufferBuilder bb, Matrix4f m, float x, float y, int argb) {
        bb.vertex(m, x, y, 0.0F).color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255).endVertex();
    }

    private static void tri(BufferBuilder bb, Matrix4f m, float x1, float y1, float x2, float y2, float x3, float y3, int argb) {
        vtx(bb, m, x1, y1, argb);
        vtx(bb, m, x2, y2, argb);
        vtx(bb, m, x3, y3, argb);
    }

    private static final float[][] ARROW_TRIS = {
            {0.0F, -0.5F, 0.5F, 0.05F, -0.5F, 0.05F},
            {-0.2F, 0.05F, 0.2F, 0.05F, 0.2F, 0.5F},
            {-0.2F, 0.05F, 0.2F, 0.5F, -0.2F, 0.5F}};

    private static void arrow(BufferBuilder bb, Matrix4f m, float cx, float cy, float s, int lane, int argb) {
        double ang = switch (lane) {
            case 0 -> Math.PI * 1.5D;
            case 1 -> Math.PI;
            case 2 -> 0.0D;
            default -> Math.PI * 0.5D;
        };
        float c = (float) Math.cos(ang);
        float sn = (float) Math.sin(ang);
        for (float[] t : ARROW_TRIS) {
            float[] o = new float[6];
            for (int i = 0; i < 3; i++) {
                float u = t[i * 2];
                float v = t[i * 2 + 1];
                o[i * 2] = cx + s * (u * c - v * sn);
                o[i * 2 + 1] = cy + s * (u * sn + v * c);
            }
            tri(bb, m, o[0], o[1], o[2], o[3], o[4], o[5], argb);
        }
    }

    private static void star(BufferBuilder bb, Matrix4f m, float cx, float cy, float r, float rot, int argb) {
        for (int i = 0; i < 10; i++) {
            double a0 = rot + i * Math.PI / 5.0D - Math.PI / 2.0D;
            double a1 = rot + (i + 1) * Math.PI / 5.0D - Math.PI / 2.0D;
            float r0 = i % 2 == 0 ? r : r * 0.42F;
            float r1 = (i + 1) % 2 == 0 ? r : r * 0.42F;
            tri(bb, m, cx, cy, cx + (float) Math.cos(a0) * r0, cy + (float) Math.sin(a0) * r0,
                    cx + (float) Math.cos(a1) * r1, cy + (float) Math.sin(a1) * r1, argb);
        }
    }

    private static void rect(BufferBuilder bb, Matrix4f m, float x0, float y0, float x1, float y1, int argb) {
        tri(bb, m, x0, y0, x1, y0, x1, y1, argb);
        tri(bb, m, x0, y0, x1, y1, x0, y1, argb);
    }

    // ------------------------------------------------------------------ rendering

    private float pxPerMs() {
        return (float) (0.45D * chart.scrollSpeed * this.height / 720.0D);
    }

    private float laneSize() {
        return Math.min(this.height * 0.13F, 56.0F);
    }

    private float laneX(boolean opp, int lane) {
        float s = laneSize() * 1.18F;
        float center = this.width * (opp ? 0.3F : 0.72F);
        return center + (lane - 1.5F) * s;
    }

    private float strumY() {
        return ClientConfig.FNF_DOWNSCROLL.get() ? this.height * 0.84F : this.height * 0.16F;
    }

    private float noteY(double time, double now) {
        float dy = (float) ((time - now) * pxPerMs());
        return ClientConfig.FNF_DOWNSCROLL.get() ? strumY() - dy : strumY() + dy;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (chart == null) {
            return;
        }
        if (chartError != null) {
            g.fillGradient(0, 0, this.width, this.height, 0xFF0A0614, 0xFF1B0F2B);
            g.drawCenteredString(this.font, "FNF CHART ERROR", this.width / 2, this.height / 2 - 18, 0xFFFF6060);
            g.drawCenteredString(this.font, chartError, this.width / 2, this.height / 2 + 4, 0xFFE0D8FF);
            if ((System.nanoTime() - finishedAt) / 1.0E6D > 2200.0D) {
                closeAndReport();
            }
            return;
        }
        double t = now();
        update(t);
        g.fillGradient(0, 0, this.width, this.height, 0xFF0A0614, 0xFF1B0F2B);
        drawBackdrop(g, t);
        if (finished) {
            drawResults(g);
            if ((System.nanoTime() - finishedAt) / 1.0E6D > 4200.0D) {
                closeAndReport();
            }
            return;
        }
        try {
            drawPuppets(g, t);
        } catch (Throwable e) {
            if (!puppetRenderFailureLogged) {
                LOG.error("FNF character rendering failed; keeping the rhythm battle alive without the 3D puppets", e);
                puppetRenderFailureLogged = true;
            }
            closeOverlay(true);
            colossus = null;
            puppet = null;
        }
        drawStrums(g, t);
        drawNotes(g, t);
        drawHud(g, t);
        if (!finished && t < -500.0D) {
            String text = t < -2200.0D ? "Он выбирается наружу..." : "Готовься!";
            g.drawCenteredString(this.font, text, this.width / 2, this.height / 2 - 4, 0xFFE0D0FF);
        }
        // Results are rendered in a dedicated path above; gameplay rendering has stopped.
    }

    private void drawResults(GuiGraphics g) {
        int elapsed = (int) ((System.nanoTime() - finishedAt) / 1_000_000L);
        float reveal = Mth.clamp(elapsed / 500.0F, 0.0F, 1.0F);
        int alpha = (int) (235.0F * reveal);
        int panelWidth = Math.min(this.width - 32, 520);
        int panelHeight = Math.min(this.height - 32, 310);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;
        int shade = ((int) (145.0F * reveal) << 24);
        g.fill(0, 0, this.width, this.height, shade);
        g.fill(left, top, left + panelWidth, top + panelHeight, (alpha << 24) | 0x0D0918);
        int accent = rank().equals("S") ? 0xFF8CFFFF : (rank().equals("A") ? 0xFF90FFB0
                : (rank().equals("B") ? 0xFFFFD078 : 0xFFFF7777));
        g.fill(left, top, left + panelWidth, top + 3, accent);
        g.drawCenteredString(this.font, "FNF — RESULTS", this.width / 2, top + 17, (alpha << 24) | 0xFFFFFF);
        g.pose().pushPose();
        g.pose().translate(this.width / 2.0F, top + 92.0F, 0.0F);
        g.pose().scale(4.0F, 4.0F, 1.0F);
        g.drawCenteredString(this.font, rank(), 0, -8, accent);
        g.pose().popPose();
        int accuracy = accuracyPercent();
        g.drawCenteredString(this.font, accuracy + "% ACCURACY", this.width / 2, top + 125, (alpha << 24) | 0xE8E0FF);
        int rowY = top + 158;
        g.drawCenteredString(this.font, "SCORE  " + score, this.width / 2, rowY, (alpha << 24) | 0xFFFFFF);
        g.drawCenteredString(this.font, "MAX COMBO  " + maxCombo + "      MISSES  " + misses,
                this.width / 2, rowY + 20, (alpha << 24) | 0xD4C9F2);
        String outcome = finalWin ? (rank().equals("S") && misses == 0 ? "PERFECT — SECRET PATH UNLOCKED" : "THE COLOSSUS IS FALLING")
                : "THE COLOSSUS SURVIVES";
        g.drawCenteredString(this.font, outcome, this.width / 2, rowY + 52, (alpha << 24) | (finalWin ? 0xFFB8C8 : 0xFFFF7777));
        g.drawCenteredString(this.font, "Returning to the battle...", this.width / 2, top + panelHeight - 24,
                (alpha << 24) | 0xA79BBF);
    }

    private void drawBackdrop(GuiGraphics g, double t) {
        for (int i = 0; i < 40; i++) {
            float x = (i * 97 % 211) / 211.0F * this.width;
            float y = (i * 53 % 173) / 173.0F * this.height;
            float tw = 0.5F + 0.5F * (float) Math.sin(t * 0.002D + i);
            int a = (int) (30 + 60 * tw);
            g.fill((int) x, (int) y, (int) x + 2, (int) y + 2, (a << 24) | 0xC8B4FF);
        }
    }

    private void drawLiving(GuiGraphics g, LivingEntity e, int x, int y, int scale, float yaw, float roll) {
        e.yBodyRot = yaw;
        e.yBodyRotO = yaw;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.yHeadRot = yaw;
        e.yHeadRotO = yaw;
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).rotateZ(roll);
        InventoryScreen.renderEntityInInventory(g, x, y, scale, pose, null, e);
    }

    private void drawPuppets(GuiGraphics g, double t) {
        float intro = (float) Mth.clamp((t + LEAD_IN_MS) / 2600.0D, 0.0D, 1.0D);
        float rise = 1.0F - (1.0F - intro) * (1.0F - intro);
        if (colossus != null) {
            if (overlay != null && overlay.isOpen()) {
                final double tt = t;
                final float r = rise;
                overlay.frame(og -> drawColossus(og, overlay.unitsW(), overlay.unitsH(), tt, 1.0F, true, 0.5F), r);
            } else {
                drawColossus(g, this.width, this.height, t, rise, intro < 0.7F, 0.09F);
            }
        }
        if (puppet != null) {
            int scale = Math.max(4, (int) (this.height * 0.40F / 1.8F));
            int x = (int) (this.width * 0.91F);
            int y = (int) (this.height * 0.95F);
            float yaw = 180.0F + 20.0F;
            float roll = 0.0F;
            puppet.setPose(Pose.STANDING);
            puppet.setShiftKeyDown(false);
            puppet.hurtTime = 0;
            puppet.attackAnim = 0.0F;
            puppet.oAttackAnim = 0.0F;
            puppet.setXRot(0.0F);
            puppet.xRotO = 0.0F;
            boolean missed = plMissUntil > t;
            if (plUntil > t) {
                switch (plLane) {
                    case 0 -> {
                        yaw = 180.0F + 62.0F;
                        roll = -0.1F;
                        puppet.attackAnim = 0.35F;
                        puppet.oAttackAnim = 0.35F;
                    }
                    case 1 -> {
                        puppet.setPose(Pose.CROUCHING);
                        puppet.setShiftKeyDown(true);
                        puppet.attackAnim = 0.2F;
                        puppet.oAttackAnim = 0.2F;
                    }
                    case 2 -> {
                        y -= (int) (this.height * 0.035F);
                        puppet.setXRot(-35.0F);
                        puppet.xRotO = -35.0F;
                        puppet.attackAnim = 0.5F;
                        puppet.oAttackAnim = 0.5F;
                    }
                    default -> {
                        yaw = 180.0F - 30.0F;
                        roll = 0.1F;
                        puppet.attackAnim = 0.35F;
                        puppet.oAttackAnim = 0.35F;
                    }
                }
            }
            if (missed) {
                puppet.hurtTime = 10;
                puppet.hurtDuration = 10;
                roll += (float) Math.sin(t * 0.06D) * 0.05F;
            }
            drawLiving(g, puppet, x, y, scale, yaw, roll);
        }
    }

    private void drawColossus(GuiGraphics g, float w, float h, double t, float rise, boolean hands, float xFrac) {
        int scale = Math.max(4, (int) (h * 0.60F / 11.5F));
        int x = (int) (w * xFrac);
        int baseY = (int) (h * 0.97F);
        int y = baseY + (int) ((1.0F - rise) * h * 0.9F);
        float roll = 0.0F;
        float yaw = 180.0F - 22.0F;
        if (oppUntil > t) {
            roll = (oppLane == 0 ? 0.12F : oppLane == 3 ? -0.12F : 0.0F) + (float) Math.sin(t * 0.09D) * 0.03F;
            if (oppLane == 1) {
                y += (int) (h * 0.03F);
            }
            if (oppLane == 2) {
                y -= (int) (h * 0.03F);
            }
        } else {
            roll = (float) Math.sin(t * 0.004D) * 0.015F;
        }
        drawLiving(g, colossus, x, y, scale, yaw, roll);
        if (hands) {
            drawHands(g, x, (int) w, (int) h, rise < 0.99F ? rise * 0.7F : 1.0F);
        }
    }

    /** The two hands the Colossus grabs the edge of the window with, before he pulls himself in. */
    private void drawHands(GuiGraphics g, int centerX, int w, int h, float intro) {
        if (intro >= 0.7F) {
            return;
        }
        int slide = (int) ((1.0F - Math.min(1.0F, intro * 4.0F)) * 40.0F);
        for (int side = -1; side <= 1; side += 2) {
            int hx = centerX + side * (int) (h * 0.14F);
            int top = h - 34 + slide;
            g.fill(hx - 28, top, hx + 28, h + 4, 0xFF050008);
            for (int f = 0; f < 4; f++) {
                int fx = hx - 27 + f * 14;
                int fh = 26 + (f == 1 || f == 2 ? 6 : 0);
                g.fill(fx, top - fh, fx + 11, top + 2, 0xFF050008);
                g.fill(fx, top - fh, fx + 11, top - fh + 2, 0xFF7A2BD6);
            }
            g.fill(hx + side * 26, top - 4, hx + side * 38, top + 14, 0xFF050008);
            g.fill(hx - 28, top, hx + 28, top + 2, 0xFF7A2BD6);
        }
    }

    private void drawStrums(GuiGraphics g, double t) {
        BufferBuilder bb = begin();
        Matrix4f m = g.pose().last().pose();
        float s = laneSize();
        float y = strumY();
        long ns = System.nanoTime();
        for (int lane = 0; lane < 4; lane++) {
            float ox = laneX(true, lane);
            boolean lit = oppLit[lane] > t;
            arrow(bb, m, ox, y, s * 1.08F, lane, lit ? 0xFF7A2BD6 : 0xFF3A2A55);
            arrow(bb, m, ox, y, s * 0.94F, lane, lit ? 0xFF140822 : 0x90100818);
            float px = laneX(false, lane);
            boolean pressed = down[lane] || (ns - pressFlash[lane]) < 90_000_000L;
            arrow(bb, m, px, y, s * 1.08F, lane, 0xFF8A8A9A);
            arrow(bb, m, px, y, s * 0.94F, lane, pressed ? 0xFF000000 | LANE_COLOR[lane] : 0xA0181820);
        }
        end(bb);
    }

    private void drawNotes(GuiGraphics g, double t) {
        BufferBuilder bb = begin();
        Matrix4f m = g.pose().last().pose();
        float s = laneSize();
        float strum = strumY();
        float limit = ClientConfig.FNF_DOWNSCROLL.get() ? -s * 2.0F : this.height + s * 2.0F;
        long frame = System.nanoTime() / 33_000_000L;
        // sustain bodies first
        for (int side = 0; side < 2; side++) {
            boolean opp = side == 0;
            for (FnfChart.Note n : opp ? chart.opponent : chart.player) {
                if (n.len <= 0.0D || (opp && n.state == 1 && n.time + n.len < t)) {
                    continue;
                }
                if (n.time - t > 2200.0D) {
                    break;
                }
                if (!opp && n.state == 1 && !n.holding && n.time + n.len < t + 60.0D) {
                    continue;
                }
                double startT = Math.max(n.time, n.state == 1 ? t : n.time);
                float y0 = noteY(startT, t);
                float y1 = noteY(n.time + n.len, t);
                if (Math.max(y0, y1) < -s || Math.min(y0, y1) > this.height + s) {
                    continue;
                }
                float x = laneX(opp, n.lane);
                float w = s * 0.18F;
                int color;
                if (opp) {
                    color = 0xFF2A1048;
                } else {
                    color = (n.state == 2 ? 0x70000000 : 0xFF000000) | LANE_COLOR[n.lane];
                }
                rect(bb, m, x - w, Math.min(y0, y1), x + w, Math.max(y0, y1), color);
            }
        }
        // note heads
        for (int side = 0; side < 2; side++) {
            boolean opp = side == 0;
            for (FnfChart.Note n : opp ? chart.opponent : chart.player) {
                if (n.time - t > 2200.0D) {
                    break;
                }
                if (n.state == 1 && (opp || !n.holding)) {
                    continue;
                }
                if (n.time < t - 400.0D && n.state != 0 && !n.holding) {
                    continue;
                }
                float x = laneX(opp, n.lane);
                float y = n.state == 1 && n.holding ? strum : noteY(n.time, t);
                if (ClientConfig.FNF_DOWNSCROLL.get() ? y < limit : y > limit) {
                    continue;
                }
                if (opp) {
                    float jx = (float) (((n.hashCode() ^ frame * 31) & 7) - 3.5F) * 0.5F;
                    float jy = (float) ((((n.hashCode() >> 3) ^ frame * 17) & 7) - 3.5F) * 0.5F;
                    arrow(bb, m, x + jx * 0.4F, y + jy * 0.4F, s * 1.08F, n.lane, 0xFF7A2BD6);
                    arrow(bb, m, x + jx * 0.4F, y + jy * 0.4F, s * 0.94F, n.lane, 0xFF050008);
                } else {
                    int a = n.state == 2 ? 0x60000000 : 0xFF000000;
                    arrow(bb, m, x, y, s * 1.08F, n.lane, a);
                    arrow(bb, m, x, y, s * 0.94F, n.lane, a | LANE_COLOR[n.lane]);
                }
            }
        }
        // white shaking stars on top of the Colossus' notes
        for (FnfChart.Note n : chart.opponent) {
            if (n.time - t > 2200.0D) {
                break;
            }
            if (n.state == 1) {
                continue;
            }
            float x = laneX(true, n.lane);
            float y = noteY(n.time, t);
            if (ClientConfig.FNF_DOWNSCROLL.get() ? y < limit : y > limit) {
                continue;
            }
            int h = n.hashCode();
            float jx = (((h ^ (int) (frame * 31)) & 15) - 7.5F) * 0.55F;
            float jy = ((((h >> 4) ^ (int) (frame * 17)) & 15) - 7.5F) * 0.55F;
            float rot = (((h >> 8) ^ (int) frame) & 7) * 0.06F - 0.2F;
            star(bb, m, x + jx, y + jy + s * 0.04F, s * 0.3F, rot, 0xFFFFFFFF);
        }
        end(bb);
    }

    private void drawHud(GuiGraphics g, double t) {
        int w = this.width;
        int h = this.height;
        boolean down = ClientConfig.FNF_DOWNSCROLL.get();
        int barY = down ? 10 : h - 18;
        int x0 = (int) (w * 0.28F);
        int x1 = (int) (w * 0.72F);
        g.fill(x0 - 2, barY - 2, x1 + 2, barY + 10, 0xFF000000);
        g.fill(x0, barY, x1, barY + 8, 0xFF3A1060);
        int split = x1 - (int) ((x1 - x0) * Mth.clamp(health, 0.0F, 1.0F));
        g.fill(split, barY, x1, barY + 8, 0xFF40E0FF);
        g.fill(x0, barY, split, barY + 8, 0xFF7A2BD6);
        double progress = Mth.clamp(t / (chart.endTime + 1800.0D), 0.0D, 1.0D);
        g.fill(0, down ? h - 3 : 0, (int) (w * progress), down ? h : 3, 0xFFB07CFF);
        int acc = judged == 0 ? 100 : (int) Math.round(accuracyPoints / judged * 100.0D);
        String info = "Счёт: " + score + "   Комбо: " + combo + "   Промахи: " + misses + "   Точность: " + acc + "%";
        g.drawCenteredString(this.font, info, w / 2, barY + (down ? 14 : -12), 0xFFE0D8FF);
        if (hitLane >= 0 && t - judgeAt < 360.0D) {
            float pulse = 1.0F - (float) (t - judgeAt) / 360.0F;
            BufferBuilder burst = begin();
            Matrix4f matrix = g.pose().last().pose();
            float radius = laneSize() * (0.28F + (1.0F - pulse) * 0.45F);
            star(burst, matrix, laneX(false, hitLane), strumY(), radius,
                    (float) (t * 0.006D), ((int) (pulse * 210.0F) << 24) | (judgeColor & 0x00FFFFFF));
            end(burst);
        }
        if (t - judgeAt < 700.0D && !judge.isEmpty()) {
            float fade = (float) (1.0D - (t - judgeAt) / 700.0D);
            int a = (int) (255 * Mth.clamp(fade * 2.0F, 0.0F, 1.0F));
            g.pose().pushPose();
            g.pose().translate(laneX(false, 1) + laneSize() * 0.6F, h * 0.5F - (float) (t - judgeAt) * 0.02F, 0.0F);
            g.pose().scale(2.0F, 2.0F, 1.0F);
            g.drawCenteredString(this.font, judge, 0, 0, (a << 24) | judgeColor);
            g.pose().popPose();
        }
        if (finished) {
            return;
        }
        if (plMissUntil > t) {
            int flash = (int) (55.0D * Mth.clamp((plMissUntil - t) / 420.0D, 0.0D, 1.0D));
            int red = (flash << 24) | 0xFF2020;
            g.fill(0, 0, w, 3, red);
            g.fill(0, h - 3, w, h, red);
        }
        if (maxCombo >= 10 && combo >= 10 && t - judgeAt < 700.0D) {
            float scale = combo >= 50 ? 1.65F : (combo >= 25 ? 1.35F : 1.0F);
            g.pose().pushPose();
            g.pose().translate(laneX(false, 1), h / 2.0F + 26.0F, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            int glow = combo >= 50 ? 0xFFFFD078 : 0xFFFFFFFF;
            g.drawCenteredString(this.font, combo + "x COMBO", 0, 0, glow);
            g.pose().popPose();
        }
    }
}
