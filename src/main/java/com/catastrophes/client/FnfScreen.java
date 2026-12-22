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
    private double vortexAngle;
    private double vortexLastT = Double.NaN;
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
            colossus.puppetTick(oppUntil > t, oppLane);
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
            if (colossus != null) {
                colossus.setForm(next == 3 ? 1 : 0);
            }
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
        if ((lastPlayerMissAt > lastPlayerHitAt && t - lastPlayerMissAt < 620.0D) || health < 0.24F) return 2;
        if (t - lastPlayerHitAt < 280.0D || health > 0.76F) return 0;
        return 1;
    }

    /** Draw a live Minecraft model in a framed 3D portrait, restoring its battle pose afterwards. */
    private void drawModelPortrait(GuiGraphics g, LivingEntity entity, int centerX, int centerY,
                                   int size, boolean boss, int expression, float reveal, double clock) {
        if (entity == null) {
            drawPixelIcon(g, centerX, centerY, size, boss, expression, reveal);
            return;
        }
        int half = size / 2;
        int border = boss ? 0xFFB56CFF : 0xFF62E9FF;
        int panelTop = boss ? 0xFF160B27 : 0xFF071824;
        int panelBottom = boss ? 0xFF29113E : 0xFF0B3040;
        g.fill(centerX - half - 4, centerY - half - 4, centerX + half + 4, centerY + half + 4, 0xFF02030A);
        g.fill(centerX - half - 2, centerY - half - 2, centerX + half + 2, centerY + half + 2, border);
        g.fillGradient(centerX - half, centerY - half, centerX + half, centerY + half, panelTop, panelBottom);
        float pulse = 0.5F + 0.5F * (float) Math.sin(clock * 0.006D + (boss ? 0.0D : Math.PI));
        int shine = (int) ((35.0F + pulse * 65.0F) * reveal);
        g.fill(centerX - half + 2, centerY - half + 2, centerX + half - 2, centerY - half + 4,
                (shine << 24) | 0x00FFFFFF);
        float oldBody = entity.yBodyRot, oldBodyO = entity.yBodyRotO;
        float oldYaw = entity.getYRot(), oldYawO = entity.yRotO;
        float oldHead = entity.yHeadRot, oldHeadO = entity.yHeadRotO;
        float oldPitch = entity.getXRot(), oldPitchO = entity.xRotO;
        float oldAttack = entity.attackAnim, oldOAttack = entity.oAttackAnim;
        int oldHurt = entity.hurtTime;
        int oldMood = entity instanceof RiftColossusEntity c ? c.getPuppetMood() : 1;
        try {
            float yaw = (boss ? 202.0F : 158.0F) + (float) Math.sin(clock * 0.0018D) * 2.8F;
            float tilt = expression == 0 ? -0.10F : (expression == 2 ? 0.20F : 0.0F);
            entity.yBodyRot = yaw; entity.yBodyRotO = yaw;
            entity.setYRot(yaw); entity.yRotO = yaw;
            entity.yHeadRot = yaw; entity.yHeadRotO = yaw;
            entity.setXRot(tilt); entity.xRotO = tilt;
            if (entity instanceof RiftColossusEntity c) c.setPuppetMood(expression);
            else {
                entity.attackAnim = expression == 0 ? 0.38F : 0.0F;
                entity.oAttackAnim = entity.attackAnim;
                entity.hurtTime = expression == 2 ? 6 : 0;
            }
            Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI)
                    .rotateZ((float) Math.sin(clock * 0.003D) * 0.035F);
            int modelScale = boss ? Math.max(2, (int) (size / 11.5F)) : Math.max(2, (int) (size / 1.8F));
            InventoryScreen.renderEntityInInventory(g, centerX, centerY + half - 1, modelScale, pose, null, entity);
        } finally {
            entity.yBodyRot = oldBody; entity.yBodyRotO = oldBodyO;
            entity.setYRot(oldYaw); entity.yRotO = oldYawO;
            entity.yHeadRot = oldHead; entity.yHeadRotO = oldHeadO;
            entity.setXRot(oldPitch); entity.xRotO = oldPitchO;
            entity.attackAnim = oldAttack; entity.oAttackAnim = oldOAttack; entity.hurtTime = oldHurt;
            if (entity instanceof RiftColossusEntity c) c.setPuppetMood(oldMood);
        }
        int edge = ((int) (150.0F + pulse * 75.0F) << 24) | (border & 0x00FFFFFF);
        g.fill(centerX - half, centerY + half - 2, centerX + half, centerY + half, edge);
        g.fill(centerX - half, centerY - half, centerX - half + 2, centerY + half, edge);
        g.fill(centerX + half - 2, centerY - half, centerX + half, centerY + half, edge);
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
        if (colossus != null) {
            colossus.setPuppetMood(win ? 2 : 0);
            colossus.setForm(1);
        }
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
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
    }

    /** Same as begin(), but light adds up instead of covering: glows, rays, sparks. */
    private static BufferBuilder beginAdditive() {
        BufferBuilder bb = begin();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        return bb;
    }

    private static void triC(BufferBuilder bb, Matrix4f m, float x1, float y1, int c1, float x2, float y2, int c2,
                             float x3, float y3, int c3) {
        vtx(bb, m, x1, y1, c1);
        vtx(bb, m, x2, y2, c2);
        vtx(bb, m, x3, y3, c3);
    }

    /** A straight, thick, quad-built line segment. */
    private static void seg(BufferBuilder bb, Matrix4f m, float x0, float y0, float x1, float y1, float thick, int argb) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.001F) {
            return;
        }
        float nx = -dy / len * thick * 0.5F;
        float ny = dx / len * thick * 0.5F;
        tri(bb, m, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, argb);
        tri(bb, m, x0 - nx, y0 - ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, argb);
    }

    private static float hash01(int n) {
        int h = n * 374761393 + 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777215.0F;
    }

    private static float decay(double age, double length) {
        if (age < 0.0D || age >= length) {
            return 0.0F;
        }
        float k = (float) (1.0D - age / length);
        return k * k;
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
        float center = this.width * (opp ? 0.70F : 0.30F);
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
        drawArenaFrame(g, t);
        if (finished) {
            drawResults(g);
            if ((System.nanoTime() - finishedAt) / 1.0E6D > 4200.0D) {
                closeAndReport();
            }
            return;
        }
        float shake = cameraShake(t);
        g.pose().pushPose();
        try {
            g.pose().translate(shake * (float) Math.sin(t * 0.19D), shake * (float) Math.cos(t * 0.23D), 0.0F);
            drawPuppets(g, t);
        } catch (Throwable e) {
            if (!puppetRenderFailureLogged) {
                LOG.error("FNF character rendering failed; keeping the rhythm battle alive without the 3D puppets", e);
                puppetRenderFailureLogged = true;
            }
            closeOverlay(true);
            colossus = null;
            puppet = null;
        } finally {
            g.pose().popPose();
        }

        // Flush all 3D character work before switching to the rhythm-game foreground.
        // The lanes intentionally stay still while the arena and characters react to hits.
        g.flush();
        RenderSystem.disableDepthTest();
        try {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 1800.0F);
            drawNoteLanes(g, t);
            drawNotes(g, t);
            drawStrums(g, t);
            drawHud(g, t);
            // Portraits in the health bar use the entity renderer; restore the overlay depth state afterwards.
            RenderSystem.disableDepthTest();
            drawPhaseBanner(g, t);
            drawTopLabels(g, t);
            if (!audioStarted && t < -500.0D) {
                String text = t < -2200.0D ? "SOMETHING IS CLIMBING OUT..." : "GET READY";
                g.drawCenteredString(this.font, text, this.width / 2, this.height / 2 - 4, 0xFFE0D0FF);
            }
            g.pose().popPose();
            g.flush();
        } finally {
            RenderSystem.enableDepthTest();
        }
        // Gameplay has stopped while the results card is displayed.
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
        float portraitSlide = (1.0F - reveal) * 52.0F;
        drawModelPortrait(g, puppet, (int) (left + 76 - portraitSlide), top + 82, 58,
                false, finalWin ? 0 : 2, reveal, elapsed);
        drawModelPortrait(g, colossus, (int) (left + panelWidth - 76 + portraitSlide), top + 82, 58,
                true, finalWin ? 2 : 0, reveal, elapsed);
        String verdict = finalWin ? "PLAYER VICTORY" : "COLOSSUS VICTORY";
        g.drawCenteredString(this.font, verdict, this.width / 2, top + 48,
                (alpha << 24) | (finalWin ? 0xFF8DEBFF : 0xFFFF718A));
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
        g.drawCenteredString(this.font, "THE RIFT WILL REMEMBER THIS PERFORMANCE", this.width / 2, top + panelHeight - 24,
                (alpha << 24) | 0xA79BBF);
    }

    private float cameraShake(double t) {
        double elapsed = t - cameraKickAt;
        if (elapsed < 0.0D || elapsed > 260.0D) {
            return 0.0F;
        }
        float envelope = (float) (1.0D - elapsed / 260.0D);
        return cameraKickStrength * envelope * envelope * ClientConfig.SCREEN_SHAKE.get().floatValue();
    }

    // Palette of the three song phases: navy sky + pink planet (the hand drawn concept), then the sky bleeds violet and finally red.
    private static final int[] SKY_TOP = {0xFF020A52, 0xFF08063F, 0xFF12020F};
    private static final int[] SKY_LOW = {0xFF0A1680, 0xFF2A0F6E, 0xFF45082F};
    private static final int[] GROUND_TOP = {0xFFFF4466, 0xFFE63564, 0xFFB81B3E};
    private static final int[] GROUND_LOW = {0xFFC02850, 0xFF8C1C4C, 0xFF4A0A22};
    private static final int[] ARC_COLOR = {0xFFFFFFFF, 0xFFD6F3FF, 0xFFFFB6CF};
    // The horizon of the planet, left to right (fraction of the screen height); the hill slopes down towards the boss side.
    private static final float[] HORIZON = {0.33F, 0.322F, 0.318F, 0.326F, 0.346F, 0.378F, 0.43F, 0.505F, 0.60F, 0.70F, 0.79F};

    private int phaseIndex() {
        return Mth.clamp(fnfPhase, 1, 3) - 1;
    }

    private static int mix(int c0, int c1, float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        int a = (int) Mth.lerp(k, (c0 >>> 24) & 255, (c1 >>> 24) & 255);
        int r = (int) Mth.lerp(k, (c0 >> 16) & 255, (c1 >> 16) & 255);
        int gr = (int) Mth.lerp(k, (c0 >> 8) & 255, (c1 >> 8) & 255);
        int b = (int) Mth.lerp(k, c0 & 255, c1 & 255);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private float horizonY(float x) {
        float u = Mth.clamp(x / Math.max(1.0F, this.width), 0.0F, 1.0F) * (HORIZON.length - 1);
        int i = Math.min(HORIZON.length - 2, (int) u);
        float f = u - i;
        f = f * f * (3.0F - 2.0F * f);
        return Mth.lerp(f, HORIZON[i], HORIZON[i + 1]) * this.height;
    }

    private void drawBackdrop(GuiGraphics g, double t) {
        int accent = phaseAccent();
        int ph = phaseIndex();
        int horizonLow = (int) (this.height * 0.80F);
        g.fillGradient(0, 0, this.width, horizonLow, SKY_TOP[ph], SKY_LOW[ph]);
        g.fill(0, horizonLow, this.width, this.height, SKY_LOW[ph]);
        float beat = 0.5F + 0.5F * (float) Math.sin(t * 0.012D);
        drawVortex(g, t, beat);
        // Sparse stars, seeded by index so they do not shimmer randomly between frames.
        for (int i = 0; i < 64; i++) {
            float baseX = (i * 131 % 997) / 997.0F;
            float baseY = (i * 79 % 613) / 613.0F * 0.62F;
            float x = baseX * this.width;
            float y = baseY * this.height;
            float twinkle = 0.45F + 0.55F * (float) Math.sin(t * 0.003D + i * 1.7D);
            int size = i % 11 == 0 ? 3 : (i % 3 == 0 ? 2 : 1);
            int alpha = (int) (40 + twinkle * (i % 11 == 0 ? 150 : 95));
            g.fill((int) x, (int) y, (int) x + size, (int) y + size, (alpha << 24) | 0xE9DFFF);
        }
        // Distant rift rings around the central star.
        drawOrbitRing(g, this.width * 0.50F, this.height * VORTEX_CY, this.height * (0.20F + beat * 0.02F),
                t * 0.0002D, (fnfPhase == 3 ? 0x66FF5E9A : 0x447F9CFF));
        drawOrbitRing(g, this.width * 0.50F, this.height * VORTEX_CY, this.height * 0.29F, -t * 0.00028D, 0x33FFFFFF);
        // The glow of the atmosphere behind the horizon.
        int glow = (int) ((fnfPhase == 3 ? 50 : 30) + beat * (fnfPhase == 3 ? 60 : 36));
        g.fillGradient(0, (int) (this.height * 0.10F), this.width, (int) (this.height * 0.46F),
                0x00000000, (glow << 24) | (accent & 0x00FFFFFF));
    }

    private static final float VORTEX_CY = 0.27F;
    private static final int VORTEX_ARMS = 5;
    private static final int[] VORTEX_INNER = {0xFFE2D0FF, 0xFFD4F6FF, 0xFFFFE0EA};
    private static final int[] VORTEX_OUTER = {0xFF4B2BD6, 0xFF2F6BFF, 0xFFE02060};

    /** The big spinning rift behind the stage: spiral arms, debris being swallowed, an accretion ring around a dark eye. */
    private void drawVortex(GuiGraphics g, double t, float beat) {
        int w = this.width;
        int h = this.height;
        int ph = phaseIndex();
        double dt = Double.isNaN(vortexLastT) ? 16.0D : Mth.clamp((float) (t - vortexLastT), 0.0F, 60.0F);
        vortexLastT = t;
        float flare = decay(t - phaseChangedAt, 1500.0D);
        float surge = Math.max(decay(t - lastOpponentHitAt, 380.0D), decay(t - lastPlayerHitAt, 300.0D) * 0.7F);
        vortexAngle += dt * 0.00032D * (1.0D + ph * 0.55D + surge * 1.8D + flare * 3.2D);
        float cx = w * 0.5F;
        float cy = h * VORTEX_CY;
        float radius = h * (0.80F + beat * 0.03F + flare * 0.12F + surge * 0.03F);
        float eye = h * (0.062F + beat * 0.004F);
        float flat = 0.62F;
        int inner = VORTEX_INNER[ph];
        int outer = VORTEX_OUTER[ph];
        float spin = (float) vortexAngle;
        g.flush();

        BufferBuilder bb = beginAdditive();
        Matrix4f m = g.pose().last().pose();
        // god rays
        for (int i = 0; i < 7; i++) {
            float a = spin * 0.35F + i * Mth.TWO_PI / 7.0F;
            float half = 0.07F + 0.03F * (float) Math.sin(t * 0.0013D + i);
            float len = radius * 1.35F;
            int c0 = ((int) (44 + surge * 40 + flare * 50) << 24) | (inner & 0x00FFFFFF);
            int c1 = inner & 0x00FFFFFF;
            triC(bb, m, cx, cy, c0,
                    cx + Mth.cos(a - half) * len, cy + Mth.sin(a - half) * len * flat, c1,
                    cx + Mth.cos(a + half) * len, cy + Mth.sin(a + half) * len * flat, c1);
        }
        // spiral arms; the outer half is also drawn twice, slightly rotated, to give the arms a soft body
        int points = 120;
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < VORTEX_ARMS; k++) {
                float base = k * Mth.TWO_PI / VORTEX_ARMS + spin + (pass == 0 ? 0.0F : 0.12F);
                for (int i = 2; i <= points; i += pass == 0 ? 1 : 2) {
                    float sFrac = i / (float) points;
                    float rr = eye * 1.15F + (radius - eye * 1.15F) * (float) Math.pow(sFrac, 1.25D);
                    float ang = base + 5.4F * (float) Math.pow(1.0F - sFrac, 0.85D);
                    float x = cx + Mth.cos(ang) * rr;
                    float y = cy + Mth.sin(ang) * rr * flat;
                    float shimmer = 0.55F + 0.45F * (float) Math.sin(sFrac * 38.0F - t * 0.004D + k * 1.7D);
                    float size = 2.5F + 12.0F * (float) Math.pow(sFrac, 0.8D) * (pass == 0 ? 1.0F : 1.6F);
                    int alpha = (int) ((pass == 0 ? 120.0F : 46.0F) * (float) Math.pow(1.0F - sFrac, 0.7D) * (0.55F + 0.45F * shimmer)
                            * (1.0F + surge * 0.8F + flare * 0.8F));
                    int color = (Mth.clamp(alpha, 0, 255) << 24) | (mix(inner, outer, sFrac) & 0x00FFFFFF);
                    rect(bb, m, x - size, y - size * 0.7F, x + size, y + size * 0.7F, color);
                }
            }
        }
        // chunks of the world being swallowed
        int debris = 40;
        for (int i = 0; i < debris; i++) {
            float life = (float) ((t * 0.000045D * (1.0D + ph * 0.4D) + i / (float) debris + hash01(i) * 0.37D) % 1.0D);
            if (life < 0.0F) {
                life += 1.0F;
            }
            float sFrac = 1.0F - life;
            float rr = eye * 1.2F + (radius * 1.02F - eye * 1.2F) * (float) Math.pow(sFrac, 1.15D);
            float ang = i * 2.39996F + spin * 1.35F + 5.4F * (float) Math.pow(1.0F - sFrac, 0.85D);
            float x = cx + Mth.cos(ang) * rr;
            float y = cy + Mth.sin(ang) * rr * flat;
            float size = (2.0F + 8.0F * sFrac) * (0.8F + 0.5F * hash01(i + 77));
            float fade = Math.min(1.0F, life * 6.0F) * Math.min(1.0F, (1.0F - life) * 5.0F);
            rect(bb, m, x - size, y - size, x + size, y + size, ((int) (170 * fade) << 24) | 0xFFE8F4);
        }
        // shockwaves from the hits
        shockwave(bb, m, t - lastOpponentHitAt, w * 0.88F, h * 0.56F, h, inner);
        shockwave(bb, m, t - lastPlayerHitAt, w * 0.14F, h * 0.60F, h * 0.7F, 0xFF7CF5FF);
        // lightning from the eye to the ground in the later songs
        if (ph >= 1) {
            long bucket = (long) (t / 120.0D);
            float chance = ph == 1 ? 0.45F : 0.80F;
            if (hash01((int) bucket) < chance) {
                float a0 = hash01((int) bucket + 11) * Mth.TWO_PI;
                float x0 = cx + Mth.cos(a0) * radius * 0.55F;
                float y0 = cy + Mth.sin(a0) * radius * 0.55F * flat;
                float x1 = w * (0.1F + 0.8F * hash01((int) bucket + 29));
                float y1 = horizonY(x1);
                float px = x0;
                float py = y0;
                int steps = 11;
                for (int i = 1; i <= steps; i++) {
                    float k = i / (float) steps;
                    float nx = Mth.lerp(k, x0, x1) + (hash01((int) bucket * 31 + i) - 0.5F) * 46.0F * (1.0F - Math.abs(k - 0.5F));
                    float ny = Mth.lerp(k, y0, y1);
                    seg(bb, m, px, py, nx, ny, 7.0F, 0x30000000 | (inner & 0x00FFFFFF));
                    seg(bb, m, px, py, nx, ny, 2.0F, 0xDDFFFFFF);
                    px = nx;
                    py = ny;
                }
            }
        }
        end(bb);

        // the dark eye, with a hot accretion ring around it
        BufferBuilder disc = begin();
        Matrix4f m2 = g.pose().last().pose();
        int discSegs = 30;
        for (int i = 0; i < discSegs; i++) {
            float a0 = i * Mth.TWO_PI / discSegs;
            float a1 = (i + 1) * Mth.TWO_PI / discSegs;
            tri(disc, m2, cx, cy, cx + Mth.cos(a0) * eye, cy + Mth.sin(a0) * eye * flat,
                    cx + Mth.cos(a1) * eye, cy + Mth.sin(a1) * eye * flat, 0xF2000000);
        }
        end(disc);
        BufferBuilder ring = beginAdditive();
        Matrix4f m3 = g.pose().last().pose();
        int rseg = 72;
        for (int i = 0; i < rseg; i++) {
            float a0 = i * Mth.TWO_PI / rseg;
            float a1 = (i + 1) * Mth.TWO_PI / rseg;
            float am = (a0 + a1) * 0.5F;
            float doppler = Math.max(0.0F, Mth.cos(am - 0.6F - spin * 0.4F));
            int alpha = (int) (70.0F + 170.0F * doppler + surge * 60.0F);
            int color = (Mth.clamp(alpha, 0, 255) << 24) | (mix(inner, 0xFFFFFFFF, doppler) & 0x00FFFFFF);
            float r0 = eye * 1.0F;
            float r1 = eye * (1.20F + 0.08F * beat);
            triC(ring, m3, cx + Mth.cos(a0) * r0, cy + Mth.sin(a0) * r0 * flat, color,
                    cx + Mth.cos(a0) * r1, cy + Mth.sin(a0) * r1 * flat, color & 0x00FFFFFF,
                    cx + Mth.cos(a1) * r1, cy + Mth.sin(a1) * r1 * flat, color & 0x00FFFFFF);
            triC(ring, m3, cx + Mth.cos(a0) * r0, cy + Mth.sin(a0) * r0 * flat, color,
                    cx + Mth.cos(a1) * r1, cy + Mth.sin(a1) * r1 * flat, color & 0x00FFFFFF,
                    cx + Mth.cos(a1) * r0, cy + Mth.sin(a1) * r0 * flat, color);
        }
        end(ring);
    }

    private static void shockwave(BufferBuilder bb, Matrix4f m, double age, float cx, float cy, float maxR, int color) {
        if (age < 0.0D || age > 520.0D) {
            return;
        }
        float k = (float) (age / 520.0D);
        float r = maxR * 0.55F * (1.0F - (1.0F - k) * (1.0F - k));
        int alpha = (int) (150.0F * (1.0F - k));
        int segs = 44;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            seg(bb, m, cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r * 0.62F,
                    cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r * 0.62F, 4.0F * (1.0F - k) + 1.0F,
                    (alpha << 24) | (color & 0x00FFFFFF));
        }
    }

    /** Dark frame around the stage: pulls the eye to the vortex and the lanes. */
    private void drawVignette(GuiGraphics g) {
        int w = this.width;
        int h = this.height;
        g.fillGradient(0, 0, w, (int) (h * 0.12F), 0x88000000, 0x00000000);
        g.fillGradient(0, (int) (h * 0.86F), w, h, 0x00000000, 0xAA000000);
        int side = (int) (w * 0.16F);
        int n = 16;
        for (int i = 0; i < n; i++) {
            float k = 1.0F - i / (float) n;
            int alpha = (int) (110 * k * k);
            int x0 = i * side / n;
            int x1 = (i + 1) * side / n;
            g.fill(x0, 0, x1, h, alpha << 24);
            g.fill(w - x1, 0, w - x0, h, alpha << 24);
        }
    }

    private void drawOrbitRing(GuiGraphics g, float cx, float cy, float radius, double rotation, int color) {
        for (int i = 0; i < 56; i++) {
            double angle = rotation + i * Math.PI * 2.0D / 56.0D;
            float x = cx + (float) Math.cos(angle) * radius;
            float y = cy + (float) Math.sin(angle) * radius * 0.62F;
            int dot = i % 7 == 0 ? 4 : 2;
            g.fill((int) x, (int) y, (int) x + dot, (int) y + dot, color);
        }
    }

    private void drawArenaFrame(GuiGraphics g, double t) {
        int accent = phaseAccent();
        int ph = phaseIndex();
        int w = this.width;
        int h = this.height;
        float beat = 0.5F + 0.5F * (float) Math.sin(t * 0.008D);
        int col = 4;
        int gTop = GROUND_TOP[ph];
        int gLow = GROUND_LOW[ph];
        int y0 = (int) (h * 0.30F);
        // The planet: a huge curved pink ground with a thick black rim, just like the drawing.
        for (int x = 0; x < w; x += col) {
            int yh = (int) horizonY(x + col * 0.5F);
            int yNext = (int) horizonY(x + col * 1.5F);
            float k0 = (yh - y0) / (float) Math.max(1, h - y0);
            int c0 = mix(gTop, gLow, k0);
            g.fillGradient(x, yh, x + col, h, c0, gLow);
            int rimTop = Math.min(yh, yNext) - 4;
            int rimBottom = Math.max(yh, yNext) + 2;
            g.fill(x, rimTop, x + col, rimBottom, 0xFF000000);
            int haloAlpha = (int) (34 + beat * 30 + (fnfPhase - 1) * 14);
            g.fillGradient(x, rimTop - 22, x + col, rimTop, 0x00000000, (haloAlpha << 24) | (accent & 0x00FFFFFF));
        }
        // White running-track arcs. They are drawn only where they are on the ground.
        int arc = ARC_COLOR[ph];
        drawTrackArc(g, 0.0F, h * 1.12F, w * 0.80F, h * 0.64F, arc, 4);
        drawTrackArc(g, -w * 0.10F, h * 1.20F, w * 0.42F, h * 0.56F, arc, 4);
        drawTrackArc(g, 0.0F, h * 1.12F, w * 1.00F, h * 0.82F, (0x66 << 24) | (arc & 0x00FFFFFF), 2);
        if (fnfPhase >= 3) {
            // the ground cracks open in the last song
            for (int i = 0; i < 9; i++) {
                float cx = w * (0.08F + i * 0.105F);
                float cy = horizonY(cx) + (h - horizonY(cx)) * (0.25F + ((i * 37) % 10) * 0.06F);
                int len = (int) (h * (0.06F + (i % 3) * 0.03F));
                int a2 = (int) (80 + beat * 110);
                g.fill((int) cx, (int) cy, (int) cx + 2, (int) cy + len, (a2 << 24) | 0xFFD0D8);
                g.fill((int) cx - 6, (int) cy + len / 2, (int) cx + 8, (int) cy + len / 2 + 2, (a2 << 24) | 0xFFD0D8);
            }
        }
        drawRiftGate(g, t, accent);
        // A few distant monoliths standing on the rim of the planet, on the boss side.
        for (int i = 0; i < 5; i++) {
            float x = w * (0.60F + i * 0.085F);
            float yh = horizonY(x);
            float mh = h * (0.05F + (i % 3) * 0.025F);
            int mw = Math.max(8, w / 90);
            g.fill((int) x, (int) (yh - mh), (int) x + mw, (int) yh, 0xFF000000);
            g.fill((int) x + 2, (int) (yh - mh) + 2, (int) x + mw - 2, (int) yh - 4,
                    (0xB0 << 24) | (accent & 0x00FFFFFF));
        }
        drawVignette(g);
        // Thin scanlines give the stage a deliberate arcade-display texture.
        for (int y = 0; y < h; y += 5) {
            g.fill(0, y, w, y + 1, 0x08000000);
        }
    }

    /** Top-right quarter of an ellipse around (cx, cy); stays inside the screen. */
    private void drawTrackArc(GuiGraphics g, float cx, float cy, float rx, float ry, int color, int thick) {
        int half = thick / 2;
        int steps = 260;
        for (int i = 0; i <= steps; i++) {
            double ang = -Math.PI / 2.0D + (Math.PI / 2.0D) * i / steps;
            float x = cx + (float) Math.cos(ang) * rx;
            float y = cy + (float) Math.sin(ang) * ry;
            if (x < 0 || x > this.width || y < 0 || y > this.height) {
                continue;
            }
            if (y < horizonY(x) + 6) {
                continue;
            }
            g.fill((int) x - half, (int) y - half, (int) x - half + thick, (int) y - half + thick, color);
        }
    }

    private void drawRiftGate(GuiGraphics g, double t, int accent) {
        float cx = this.width * 0.5F;
        float cy = this.height * VORTEX_CY;
        float pulse = 0.5F + 0.5F * (float) Math.sin(t * (0.0035D + Math.max(0, fnfPhase - 1) * 0.001D));
        float radius = this.height * (0.115F + pulse * 0.012F + Math.max(0, fnfPhase - 1) * 0.02F);
        int outline = 0xFF000000;
        int fill = fnfPhase >= 3 ? 0xFFFFE3EC : 0xFFFFFFFF;
        g.flush();
        BufferBuilder bb = begin();
        Matrix4f matrix = g.pose().last().pose();
        sparkle(bb, matrix, cx, cy, radius * 1.10F, outline);
        sparkle(bb, matrix, cx, cy, radius, fill);
        end(bb);
        int alpha = (int) (22 + pulse * 30 + Math.max(0, fnfPhase - 1) * 12);
        g.fillGradient((int) (cx - radius * 0.5F), (int) (cy - radius * 1.2F),
                (int) (cx + radius * 0.5F), (int) (cy + radius * 1.2F),
                (alpha << 24) | (accent & 0x00FFFFFF), 0x00030716);
        for (int i = 0; i < 6; i++) {
            float a = (float) (t * 0.0007D + i * Math.PI / 3.0D);
            float orbit = radius * (1.55F + (i % 2) * 0.22F);
            float x = cx + (float) Math.cos(a) * orbit;
            float y = cy + (float) Math.sin(a) * orbit * 0.62F;
            int size = i % 2 == 0 ? 4 : 2;
            g.fill((int) x - size, (int) y - size, (int) x + size, (int) y + size,
                    (0xAA000000) | (accent & 0x00FFFFFF));
        }
    }

    /** Four pointed sparkle (long vertical points, short horizontal ones), the head of the star Colossus. */
    private static void sparkle(BufferBuilder bb, Matrix4f m, float cx, float cy, float r, int argb) {
        float[][] p = {
                {0.0F, -1.0F}, {0.16F, -0.2F}, {0.58F, 0.0F}, {0.16F, 0.2F},
                {0.0F, 1.0F}, {-0.16F, 0.2F}, {-0.58F, 0.0F}, {-0.16F, -0.2F}};
        for (int i = 0; i < p.length; i++) {
            float[] a = p[i];
            float[] b = p[(i + 1) % p.length];
            tri(bb, m, cx, cy, cx + a[0] * r, cy + a[1] * r, cx + b[0] * r, cy + b[1] * r, argb);
        }
    }

    private void drawNoteLanes(GuiGraphics g, double t) {
        int h = this.height;
        float size = laneSize();
        int top = 62;
        int bottom = h - 32;
        for (int side = 0; side < 2; side++) {
            boolean opponent = side == 1;
            float center = laneX(opponent, 1);
            int half = (int) (size * 2.18F);
            int left = (int) (center - half);
            int right = (int) (center + half);
            int accent = opponent ? 0xFFB879FF : 0xFF5CEBFF;
            int panel = opponent ? 0xB5100A20 : 0xB509111D;
            g.fillGradient(left, top, right, bottom,
                    panel, opponent ? 0xC6080612 : 0xC6050C16);
            g.fill(left, top, left + 2, bottom, 0xBB000000 | (accent & 0x00FFFFFF));
            g.fill(right - 2, top, right, bottom, 0xBB000000 | (accent & 0x00FFFFFF));
            g.fill(left + 2, top, right - 2, top + 2, 0xAAFFFFFF);
            g.fill(left + 2, bottom - 2, right - 2, bottom, 0xAAFFFFFF);
            for (int lane = 0; lane < 4; lane++) {
                float x = laneX(opponent, lane);
                g.fill((int) x, top + 6, (int) x + 1, bottom - 6, 0x18FFFFFF);
            }
            for (int y = top + 30; y < bottom; y += 48) {
                g.fill(left + 5, y, right - 5, y + 1, 0x16FFFFFF);
            }
            float beat = 0.5F + 0.5F * (float) Math.sin(t * 0.012D + side);
            int glow = (int) (28 + beat * 30);
            g.fill(left + 3, top + 4, right - 3, top + 6, (glow << 24) | (accent & 0x00FFFFFF));
        }
    }

    private void drawTopLabels(GuiGraphics g, double t) {
        int accent = phaseAccent();
        g.fill(0, 0, this.width, 25, 0x9A05030D);
        g.fill(0, 24, this.width, 26, (0xAA000000) | (accent & 0x00FFFFFF));
        g.drawString(this.font, "CATASTROPHES // FINAL SHOWDOWN", 12, 8, 0xFFE9DDFF, false);
        String phase = phaseName();
        g.drawCenteredString(this.font, phase, this.width / 2, 8, accent);
        String playerLabel = "PLAYER  //  VOCALS";
        g.drawString(this.font, playerLabel, 22, 34, 0xFF9DEEFF);
        String bossLabel = "THE COLOSSUS  //  VOCALS";
        g.drawString(this.font, bossLabel, this.width - this.font.width(bossLabel) - 22, 34, 0xFFD2B6FF);
        g.drawString(this.font, "RIFT SYNC  " + (fnfPhase <= 0 ? "--" : "PHASE 0" + fnfPhase),
                this.width - this.font.width("RIFT SYNC  PHASE 03") - 12, 8, 0xFFB7C5D8, false);
    }

    private void drawPhaseBanner(GuiGraphics g, double t) {
        if (fnfPhase <= 0 || t - phaseChangedAt < 0.0D || t - phaseChangedAt > 1900.0D) {
            return;
        }
        float elapsed = (float) (t - phaseChangedAt);
        float fadeIn = Mth.clamp(elapsed / 180.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((1900.0F - elapsed) / 360.0F, 0.0F, 1.0F);
        float a = Math.min(fadeIn, fadeOut);
        int alpha = (int) (205.0F * a);
        int w = (int) (this.width * 0.50F);
        int x = (this.width - w) / 2;
        int y = (int) (this.height * 0.31F + (1.0F - fadeIn) * 24.0F);
        int accent = phaseAccent();
        g.fill(x, y, x + w, y + 48, (alpha << 24) | 0x070611);
        g.fill(x, y, x + w, y + 2, (alpha << 24) | (accent & 0x00FFFFFF));
        g.fill(x, y + 46, x + w, y + 48, (alpha << 24) | (accent & 0x00FFFFFF));
        g.drawCenteredString(this.font, "— " + phaseName() + " —", this.width / 2, y + 9,
                (alpha << 24) | (accent & 0x00FFFFFF));
        String sub = fnfPhase == 1 ? "THE COLOSSUS IS TESTING YOUR RHYTHM"
                : (fnfPhase == 2 ? "REALITY IS STARTING TO COME APART" : "NO MORE MERCY. NO MORE SECOND CHANCES.");
        g.drawCenteredString(this.font, sub, this.width / 2, y + 25, (alpha << 24) | 0xFFE8E0F4);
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
        float idle = (float) Math.sin(t * 0.0038D);
        float phaseHeat = fnfPhase == 3 ? 1.0F : (fnfPhase == 2 ? 0.55F : 0.0F);

        if (colossus != null) {
            if (overlay != null && overlay.isOpen()) {
                final double tt = t;
                final float r = rise;
                overlay.frame(og -> {
                    drawActorAura(og, overlay.unitsW() * 0.76F, overlay.unitsH() * 0.55F,
                            overlay.unitsH() * 0.22F, tt, true, fnfPhase);
                    drawColossus(og, overlay.unitsW(), overlay.unitsH(), tt, 1.0F, true, 0.76F);
                }, r);
            }
            drawActorAura(g, this.width * 0.88F, this.height * 0.57F,
                    this.height * (0.17F + phaseHeat * 0.025F), t, true, fnfPhase);
            drawColossus(g, this.width, this.height, t, rise, intro < 0.7F, 0.88F);
        }

        if (puppet != null) {
            int scale = Math.max(4, (int) (this.height * 0.56F / 1.8F));
            float enter = Mth.clamp((float) ((System.nanoTime() - openedAtNanos) / 1.0E9D / 1.35D), 0.0F, 1.0F);
            enter = enter * enter * (3.0F - 2.0F * enter);
            int x = (int) (this.width * (0.025F + enter * 0.115F));
            int y = (int) (this.height * 0.985F);
            double hitAge = t - lastPlayerHitAt;
            double missAge = t - lastPlayerMissAt;
            float sing = hitAge >= 0.0D && hitAge < 300.0D
                    ? (float) Math.sin(Math.PI * Mth.clamp((float) (hitAge / 300.0D), 0.0F, 1.0F)) : 0.0F;
            float hurt = missAge >= 0.0D && missAge < 620.0D
                    ? (float) Math.sin(Math.PI * Mth.clamp((float) (missAge / 620.0D), 0.0F, 1.0F)) : 0.0F;
            float bob = idle * 2.8F + (float) Math.sin(t * 0.013D) * 1.2F;
            y -= (int) (bob + sing * 18.0F - hurt * 10.0F);
            float yaw = 158.0F + (float) Math.sin(t * 0.0017D) * 3.0F;
            float roll = (float) Math.sin(t * 0.0021D) * 0.018F;
            float pitch = 0.0F;
            puppet.setPose(Pose.STANDING);
            puppet.setShiftKeyDown(false);
            puppet.hurtTime = 0;
            puppet.attackAnim = 0.0F;
            puppet.oAttackAnim = 0.0F;
            puppet.setXRot(0.0F);
            puppet.xRotO = 0.0F;
            if (hitAge >= 0.0D && hitAge < 300.0D) {
                switch (playerActionLane) {
                    case 0 -> {
                        yaw += 48.0F * sing;
                        roll -= 0.16F * sing;
                        puppet.attackAnim = 0.72F * sing;
                    }
                    case 1 -> {
                        puppet.setPose(Pose.CROUCHING);
                        puppet.setShiftKeyDown(true);
                        pitch = 18.0F * sing;
                        puppet.attackAnim = 0.45F * sing;
                    }
                    case 2 -> {
                        pitch = -38.0F * sing;
                        y -= (int) (this.height * 0.035F * sing);
                        puppet.attackAnim = 0.9F * sing;
                    }
                    case 3 -> {
                        yaw -= 44.0F * sing;
                        roll += 0.15F * sing;
                        puppet.attackAnim = 0.72F * sing;
                    }
                    default -> {
                    }
                }
            }
            if (missAge >= 0.0D && missAge < 620.0D) {
                yaw += (playerActionLane == 0 ? -18.0F : 18.0F) * hurt;
                roll += (float) Math.sin(missAge * 0.05D) * 0.10F * hurt;
                pitch += 22.0F * hurt;
                puppet.hurtTime = Math.max(1, (int) ((1.0D - missAge / 620.0D) * 10.0D));
                puppet.hurtDuration = 10;
            }
            puppet.oAttackAnim = puppet.attackAnim;
            puppet.setXRot(pitch);
            puppet.xRotO = pitch;
            drawActorAura(g, this.width * 0.14F, this.height * 0.62F, this.height * 0.16F, t, false, fnfPhase);
            drawLiving(g, puppet, x, y, scale, yaw, roll);
        }
    }

    private void drawActorAura(GuiGraphics g, float cx, float cy, float radius, double t, boolean boss, int phase) {
        int color = boss ? 0xFFB05CFF : 0xFF5CEBFF;
        float pulse = 0.5F + 0.5F * (float) Math.sin(t * (0.004D + phase * 0.001D));
        for (int i = 0; i < 3; i++) {
            float r = radius * (0.72F + i * 0.16F + pulse * 0.035F);
            for (int j = 0; j < 32; j++) {
                double a = j * Math.PI * 2.0D / 32.0D + t * (boss ? 0.00045D : -0.00055D);
                float x = cx + (float) Math.cos(a) * r;
                float y = cy + (float) Math.sin(a) * r * 0.48F;
                int alpha = 18 + (int) (pulse * 30.0F) + (i == 0 ? 16 : 0);
                int size = j % 4 == 0 ? 4 : 2;
                g.fill((int) x, (int) y, (int) x + size, (int) y + size,
                        (alpha << 24) | (color & 0x00FFFFFF));
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = t * 0.0011D + i * Math.PI / 4.0D;
            float r = radius * (0.62F + (float) Math.sin(t * 0.002D + i) * 0.04F);
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r * 0.48F;
            g.fill((int) x - 2, (int) y - 2, (int) x + 3, (int) y + 3, 0xAAFFFFFF);
        }
    }

    private void drawColossus(GuiGraphics g, float w, float h, double t, float rise, boolean hands, float xFrac) {
        int scale = Math.max(4, (int) (h * (0.66F + Math.max(0, fnfPhase - 1) * 0.03F) / 11.5F));
        int x = (int) (w * (xFrac + (1.0F - rise) * 0.14F));
        int baseY = (int) (h * 0.98F);
        double oppAge = t - lastOpponentHitAt;
        double missAge = t - lastOpponentMissAt;
        float sing = oppAge >= 0.0D && oppAge < 280.0D
                ? (float) Math.sin(Math.PI * Mth.clamp((float) (oppAge / 280.0D), 0.0F, 1.0F)) : 0.0F;
        float recoil = missAge >= 0.0D && missAge < 600.0D
                ? (float) Math.sin(Math.PI * Mth.clamp((float) (missAge / 600.0D), 0.0F, 1.0F)) : 0.0F;
        float idle = (float) Math.sin(t * 0.0028D);
        float phaseHeat = fnfPhase == 3 ? 1.0F : (fnfPhase == 2 ? 0.55F : 0.0F);
        float lunge = sing * (fnfPhase == 3 ? 38.0F : 24.0F);
        int y = baseY + (int) ((1.0F - rise) * h * 0.9F + idle * 2.5F - lunge + recoil * 12.0F);
        float roll = idle * 0.022F + (float) Math.sin(t * 0.009D) * 0.01F;
        float yaw = 202.0F + 22.0F * sing;
        if (oppAge >= 0.0D && oppAge < 280.0D) {
            if (opponentActionLane == 0) roll += 0.18F * sing;
            if (opponentActionLane == 3) roll -= 0.18F * sing;
            if (opponentActionLane == 1) y += (int) (h * 0.025F * sing);
            if (opponentActionLane == 2) y -= (int) (h * 0.035F * sing);
        }
        if (recoil > 0.0F) {
            yaw += 16.0F * recoil;
            roll += (float) Math.sin(missAge * 0.05D) * 0.07F * recoil;
        }
        drawLiving(g, colossus, x, y, scale, yaw, roll);
        if (hands) {
            drawHands(g, x, (int) w, (int) h, rise < 0.99F ? rise * 0.7F : 1.0F);
        }
        float phasePulse = 1.0F + phaseHeat * 0.2F;
        if (phasePulse > 1.0F) {
            drawOrbitRing(g, x, h * 0.57F, h * 0.25F * phasePulse, t * 0.0011D, 0x55B85CFF);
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
        int phase = phaseAccent();
        for (int lane = 0; lane < 4; lane++) {
            float ox = laneX(true, lane);
            boolean lit = oppLit[lane] > t;
            int laneTone = lane == 0 ? 0xFFB85CFF : (lane == 1 ? 0xFF9A5DFF : (lane == 2 ? 0xFFE09BFF : 0xFFFF5DB0));
            rect(bb, m, ox - s * 0.62F, y - s * 0.70F, ox + s * 0.62F, y + s * 0.70F,
                    lit ? 0x443C1B69 : 0x24180F2A);
            arrow(bb, m, ox, y, s * 1.20F, lane, lit ? 0xAA9C5CFF : 0x663D2A59);
            arrow(bb, m, ox, y, s * 1.08F, lane, lit ? laneTone : 0xFF4C336B);
            arrow(bb, m, ox, y, s * 0.92F, lane, lit ? 0xFF100A1D : 0xCC100A1D);
            float px = laneX(false, lane);
            boolean pressed = down[lane] || (ns - pressFlash[lane]) < 90_000_000L;
            rect(bb, m, px - s * 0.62F, y - s * 0.70F, px + s * 0.62F, y + s * 0.70F,
                    pressed ? 0x5545D6FF : 0x22121C2B);
            arrow(bb, m, px, y, s * 1.20F, lane, pressed ? 0xAA5CEBFF : 0x665A6879);
            arrow(bb, m, px, y, s * 1.08F, lane, pressed ? 0xFF7CF5FF : 0xFF76879B);
            arrow(bb, m, px, y, s * 0.92F, lane, pressed ? (0xFF000000 | LANE_COLOR[lane]) : 0xDD10151E);
            if (pressed) {
                star(bb, m, px, y, s * 0.16F, (float) (t * 0.009D), 0xAAFFFFFF);
            }
        }
        end(bb);

        for (int lane = 0; lane < 4; lane++) {
            boolean playerHold = down[lane] && playerHoldEnd[lane] > t;
            boolean opponentHold = opponentHoldEnd[lane] > t && opponentHoldStart[lane] >= 0.0D;
            if (playerHold) {
                drawHoldCover(g, laneX(false, lane), y, s, lane, t, false);
            }
            if (opponentHold) {
                drawHoldCover(g, laneX(true, lane), y, s, lane, t, true);
            }
        }
    }

    /** Procedural V-Slice-inspired hold cover: a framed receptor cap that pulses while a sustain is held. */
    private void drawHoldCover(GuiGraphics g, float cx, float cy, float size, int lane, double t, boolean opponent) {
        double start = opponent ? opponentHoldStart[lane] : playerHoldStart[lane];
        double end = opponent ? opponentHoldEnd[lane] : playerHoldEnd[lane];
        float held = (float) Mth.clamp((t - start) / Math.max(1.0D, end - start), 0.0D, 1.0D);
        float pulse = 0.5F + 0.5F * (float) Math.sin(t * 0.018D + lane);
        int accent = opponent ? 0xFFB26CFF : 0xFF68EAFF;
        int outer = (int) (100 + pulse * 95);
        int color = (outer << 24) | (accent & 0x00FFFFFF);
        float w = size * (0.78F + pulse * 0.08F);
        float h = size * 0.73F;
        g.fill((int) (cx - w), (int) (cy - h), (int) (cx + w), (int) (cy + h), 0x88070412);
        g.fill((int) (cx - w), (int) (cy - h), (int) (cx + w), (int) (cy - h + 3), color);
        g.fill((int) (cx - w), (int) (cy + h - 3), (int) (cx + w), (int) (cy + h), color);
        g.fill((int) (cx - w), (int) (cy - h), (int) (cx - w + 3), (int) (cy + h), color);
        g.fill((int) (cx + w - 3), (int) (cy - h), (int) (cx + w), (int) (cy + h), color);
        int sweepX = (int) (cx - w + (w * 2.0F) * held);
        g.fill(sweepX - 2, (int) (cy - h + 5), sweepX + 2, (int) (cy + h - 5), 0xCCFFFFFF);
        g.fill((int) (cx - size * 0.42F), (int) (cy - 2), (int) (cx + size * 0.42F), (int) (cy + 2),
                (0xAA << 24) | (accent & 0x00FFFFFF));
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
                float w = s * 0.20F;
                float top = Math.min(y0, y1);
                float bottom = Math.max(y0, y1);
                int color = opp ? 0xFF7544B4 : LANE_COLOR[n.lane];
                rect(bb, m, x - w * 1.75F, top, x + w * 1.75F, bottom,
                        opp ? 0x335C38A8 : 0x332FE4FF);
                rect(bb, m, x - w, top, x + w, bottom,
                        (opp ? 0xDD1B1031 : 0xDD0D1B27));
                rect(bb, m, x - w * 0.38F, top + 2.0F, x + w * 0.38F, bottom - 2.0F,
                        (opp ? 0xCCB67BFF : 0xCC7CF5FF));
                rect(bb, m, x - w, top, x + w, top + Math.max(4.0F, s * 0.12F),
                        opp ? 0xFFB67BFF : 0xFF7CF5FF);
                rect(bb, m, x - w, bottom - Math.max(4.0F, s * 0.12F), x + w, bottom,
                        opp ? 0xFF7544B4 : 0xFF3AA9E5);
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
                    arrow(bb, m, x + jx * 0.4F, y + jy * 0.4F, s * 1.30F, n.lane, 0x557A2BD6);
                    arrow(bb, m, x + jx * 0.4F, y + jy * 0.4F, s * 1.08F, n.lane, 0xFFB879FF);
                    arrow(bb, m, x + jx * 0.4F, y + jy * 0.4F, s * 0.94F, n.lane, 0xFF080412);
                } else {
                    int a = n.state == 2 ? 0x60000000 : 0xFF000000;
                    arrow(bb, m, x, y, s * 1.28F, n.lane, 0x554CEBFF);
                    arrow(bb, m, x, y, s * 1.08F, n.lane, 0xFFF0F5FF);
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

    private float iconSizeForBar() {
        return Math.min(31.0F, this.height * 0.045F);
    }

    private void drawHud(GuiGraphics g, double t) {
        int w = this.width;
        int h = this.height;
        boolean down = ClientConfig.FNF_DOWNSCROLL.get();
        int barY = 40;
        int x0 = (int) (w * 0.27F);
        int x1 = (int) (w * 0.73F);
        int barW = x1 - x0;
        float healthValue = Mth.clamp(health, 0.0F, 1.0F);
        int split = x0 + (int) (healthValue * barW);
        int accent = phaseAccent();

        g.fill(x0 - 3, barY - 3, x1 + 3, barY + 15, 0xFF02030A);
        g.fill(x0 - 1, barY - 1, x1 + 1, barY + 13, 0xFF7B5A9A);
        g.fill(x0, barY, x1, barY + 12, 0xFF12101E);
        g.fill(x0, barY, split, barY + 12, 0xFF37BFD9);
        g.fill(split, barY, x1, barY + 12, 0xFF8B43C8);
        g.fill(x0, barY, split, barY + 2, 0xFF9BFFFF);
        g.fill(split, barY, x1, barY + 2, 0xFFC78DFF);
        for (int i = 1; i < 24; i++) {
            int x = x0 + i * barW / 24;
            g.fill(x, barY + 1, x + 1, barY + 11, 0x44303050);
        }
        float iconXPlayer = Mth.clamp(split - iconSizeForBar() * 0.78F, x0 + 16.0F, x1 - 16.0F);
        float iconXBoss = Mth.clamp(split + iconSizeForBar() * 0.78F, x0 + 16.0F, x1 - 16.0F);
        int portraitY = barY + 6;
        float iconSize = iconSizeForBar();
        drawModelPortrait(g, colossus, (int) iconXBoss, portraitY, (int) iconSize,
                true, colossusExpression(t), 0.35F + (1.0F - healthValue) * 0.6F, t);
        drawModelPortrait(g, puppet, (int) iconXPlayer, portraitY, (int) iconSize,
                false, playerExpression(t), 0.35F + healthValue * 0.6F, t);
        g.fill(0, h - 4, (int) (w * Mth.clamp(t / Math.max(1.0D, chart.endTime), 0.0D, 1.0D)),
                h, (0xCC000000) | (accent & 0x00FFFFFF));

        String info = "SCORE  " + score + "    COMBO  " + combo + "    MISSES  " + misses;
        g.fill((int) (w * 0.28F), h - 23, (int) (w * 0.72F), h - 5, 0x99070612);
        g.drawCenteredString(this.font, info, w / 2, h - 19, 0xFFE8E0F4);
        String accText = accuracyPercent() + "%  ACC";
        g.drawString(this.font, accText, 12, down ? h - 20 : h - 19, 0xFFB7F7FF);
        g.drawString(this.font, rank() + " RANK", w - this.font.width(rank() + " RANK") - 12,
                down ? h - 20 : h - 19, accent);

        if (hitLane >= 0 && t - judgeAt < 360.0D) {
            float pulse = 1.0F - (float) (t - judgeAt) / 360.0F;
            BufferBuilder burst = begin();
            Matrix4f matrix = g.pose().last().pose();
            float radius = laneSize() * (0.32F + (1.0F - pulse) * 0.72F);
            star(burst, matrix, laneX(false, hitLane), strumY(), radius,
                    (float) (t * 0.006D), ((int) (pulse * 220.0F) << 24) | (judgeColor & 0x00FFFFFF));
            end(burst);
        }
        if (t - judgeAt < 700.0D && !judge.isEmpty()) {
            float fade = (float) (1.0D - (t - judgeAt) / 700.0D);
            int a = (int) (255 * Mth.clamp(fade * 2.0F, 0.0F, 1.0F));
            g.pose().pushPose();
            g.pose().translate(laneX(false, 1) + laneSize() * 0.6F, h * 0.50F - (float) (t - judgeAt) * 0.02F, 0.0F);
            g.pose().scale(2.25F, 2.25F, 1.0F);
            g.drawCenteredString(this.font, judge, 0, 0, (a << 24) | judgeColor);
            g.pose().popPose();
        }
        if (plMissUntil > t) {
            int flash = (int) (75.0D * Mth.clamp((plMissUntil - t) / 420.0D, 0.0D, 1.0D));
            int red = (flash << 24) | 0xFF2020;
            g.fill(0, 0, w, 4, red);
            g.fill(0, h - 4, w, h, red);
        }
        if (maxCombo >= 10 && combo >= 10 && t - judgeAt < 700.0D) {
            float scale = combo >= 50 ? 1.85F : (combo >= 25 ? 1.5F : 1.15F);
            g.pose().pushPose();
            g.pose().translate(laneX(false, 1), h / 2.0F + 28.0F, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            int glow = combo >= 50 ? 0xFFFFD078 : (combo >= 25 ? 0xFF8EFFFF : 0xFFFFFFFF);
            g.drawCenteredString(this.font, combo + "x COMBO", 0, 0, glow);
            g.pose().popPose();
        }
    }

    private int colossusExpression(double t) {
        if (health < 0.24F) return 0;
        if (health > 0.76F || t - lastOpponentMissAt < 560.0D) return 2;
        return 1;
    }
}
