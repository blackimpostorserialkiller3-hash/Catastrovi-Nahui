package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.ClientConfig;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;

/**
 * Client side cinematic director. The server sends one {@code Cine} packet per effect; everything here is drawn
 * with plain GUI rectangles so it works with any shader pack or renderer mod.
 *
 * <p>Kinds: glitch, iris, rift, shatter, pulse, drop (arg 0 falls, 1 rises), tv (arg 0 off, 1 on), rewind.
 */
@Mod.EventBusSubscriber(modid = CatastrophesMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CineOverlay {
    /** Ticks of the rewind that move the clock; must match SilenceEnding.REWIND_TICKS. */
    private static final float REWIND_TICKS = 1100.0F;

    private static String kind = "";
    private static int total;
    private static int left;
    private static int accent = 0xFFB070FF;
    private static float arg;
    private static long seed;

    private CineOverlay() {
    }

    public static void start(String k, int ticks, int color, float a) {
        if ("stop".equals(k)) {
            kind = "";
            left = 0;
            return;
        }
        kind = k == null ? "" : k.toLowerCase(Locale.ROOT);
        total = Math.max(2, Math.min(ticks, 20 * 120));
        left = total;
        accent = color | 0xFF000000;
        arg = a;
        seed = System.nanoTime() & 0xFFFFFFL;
    }

    public static boolean active() {
        return left > 0 && !kind.isEmpty();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && left > 0) {
            left--;
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        kind = "";
        left = 0;
    }

    // ------------------------------------------------------------------ camera

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!active() || !event.usedConfiguredFov()) {
            return;
        }
        float p = progress(0.0F);
        float elapsed = total - left;
        switch (kind) {
            case "rewind" -> {
                float warp = Mth.clamp(p * 4.0F, 0.0F, 1.0F);
                float breathe = 0.5F + 0.5F * Mth.sin(elapsed * 0.11F);
                event.setFOV(event.getFOV() * (1.0F - 0.10F * warp * (0.35F + 0.65F * breathe)));
            }
            case "shatter" -> {
                float punch = Mth.clamp(1.0F - Math.abs(p - 0.43F) / 0.07F, 0.0F, 1.0F);
                event.setFOV(event.getFOV() * (1.0F - 0.16F * punch));
            }
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!active()) {
            return;
        }
        float p = progress((float) event.getPartialTick());
        float elapsed = total - left + (float) event.getPartialTick();
        if ("rewind".equals(kind)) {
            float warp = Mth.clamp(p * 4.0F, 0.0F, 1.0F) * (1.0F - Mth.clamp((p - 0.92F) / 0.08F, 0.0F, 1.0F));
            event.setRoll(event.getRoll() - Mth.sin(elapsed * 0.021F) * 5.5F * warp);
        } else if ("glitch".equals(kind)) {
            float c = cover(p);
            Random r = new Random(seed + (long) (elapsed * 0.5F));
            event.setRoll(event.getRoll() + (r.nextFloat() - 0.5F) * 4.0F * c);
        }
    }

    // ------------------------------------------------------------------ render

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!active()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        float partial = event.getPartialTick();
        float p = progress(partial);
        float elapsed = total - left + partial;
        try {
            switch (kind) {
                case "glitch" -> glitch(g, w, h, p, elapsed);
                case "iris" -> iris(g, w, h, p);
                case "rift" -> sweep(g, w, h, p, elapsed, false, false, 52.0F);
                case "drop" -> sweep(g, w, h, p, elapsed, true, arg >= 0.5F, 18.0F);
                case "shatter" -> shatter(g, w, h, p, elapsed);
                case "pulse" -> pulse(g, w, h, p, elapsed);
                case "tv" -> tv(g, w, h, p);
                case "rewind" -> rewind(g, w, h, p, elapsed);
                default -> {
                }
            }
        } catch (RuntimeException e) {
            // a broken effect must never take the game down
            kind = "";
            left = 0;
        }
    }

    private static float progress(float partial) {
        return Mth.clamp((total - left + partial) / (float) total, 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------ helpers

    private static int a(int alpha, int rgb) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int flashAlpha(float alpha) {
        return (int) (alpha * ClientConfig.FLASH_STRENGTH.get().floatValue());
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    /** 0 -> 1 -> hold -> 0: how much of the screen the transition covers at progress p. */
    private static float cover(float p) {
        if (p < 0.40F) {
            return smooth(p / 0.40F);
        }
        if (p < 0.60F) {
            return 1.0F;
        }
        return smooth((1.0F - p) / 0.40F);
    }

    private static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int thick, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        int steps = Math.max(1, (int) (Math.sqrt(dx * dx + dy * dy) / Math.max(1, thick)));
        int half = thick / 2;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = (int) (x0 + dx * t);
            int y = (int) (y0 + dy * t);
            g.fill(x - half, y - half, x - half + thick, y - half + thick, color);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, float radius, int dots, int dot, int color) {
        for (int i = 0; i < dots; i++) {
            float ang = i * Mth.TWO_PI / dots;
            int x = cx + (int) (Mth.cos(ang) * radius);
            int y = cy + (int) (Mth.sin(ang) * radius);
            g.fill(x - dot / 2, y - dot / 2, x - dot / 2 + dot, y - dot / 2 + dot, color);
        }
    }

    private static void bigText(GuiGraphics g, Font font, String text, float cx, float y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawCenteredString(font, text, 0, 0, color);
        g.pose().popPose();
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0F;
    }

    // ------------------------------------------------------------------ transitions

    private static void glitch(GuiGraphics g, int w, int h, float p, float elapsed) {
        float c = cover(p);
        Random r = new Random(seed * 31L + (long) (elapsed * 0.5F));
        int black = (int) (255.0F * Mth.clamp(c * 1.3F - 0.2F, 0.0F, 1.0F));
        if (black > 0) {
            g.fill(0, 0, w, h, a(black, 0x000000));
        }
        int bands = 3 + (int) (c * 26.0F);
        for (int i = 0; i < bands; i++) {
            int y = r.nextInt(Math.max(1, h));
            int bh = 1 + r.nextInt(2 + (int) (c * 22.0F));
            int x0 = r.nextInt(Math.max(1, w / 2));
            int x1 = x0 + w / 4 + r.nextInt(Math.max(1, w / 2));
            int off = (int) ((r.nextFloat() - 0.5F) * 46.0F * c);
            int col = switch (r.nextInt(3)) {
                case 0 -> 0xFF2E5C;
                case 1 -> 0x00E5FF;
                default -> accent & 0xFFFFFF;
            };
            g.fill(x0 + off, y, x1 + off, y + bh, a(60 + r.nextInt(130), col));
            g.fill(x0 - off, y, x1 - off, y + Math.max(1, bh / 2), a(46, 0xFFFFFF));
        }
        if (r.nextFloat() < 0.12F * c) {
            g.fill(0, 0, w, h, a(flashAlpha(70.0F), 0xFFFFFF));
        }
        int scan = (int) (50.0F * c);
        if (scan > 0) {
            for (int y = 0; y < h; y += 3) {
                g.fill(0, y, w, y + 1, a(scan, 0x000000));
            }
        }
    }

    private static void iris(GuiGraphics g, int w, int h, float p) {
        float c = cover(p);
        float maxR = (float) Math.hypot(w, h) / 2.0F + 8.0F;
        float rad = maxR * (1.0F - c);
        int cx = w / 2;
        int cy = h / 2;
        int step = 2;
        for (int y = 0; y < h; y += step) {
            float dy = y + step * 0.5F - cy;
            if (Math.abs(dy) >= rad) {
                g.fill(0, y, w, y + step, 0xFF000000);
                continue;
            }
            float hw = (float) Math.sqrt(rad * rad - dy * dy);
            int x0 = (int) (cx - hw);
            int x1 = (int) (cx + hw);
            if (x0 > 0) {
                g.fill(0, y, x0, y + step, 0xFF000000);
            }
            if (x1 < w) {
                g.fill(x1, y, w, y + step, 0xFF000000);
            }
        }
        if (c > 0.02F && c < 0.995F) {
            ring(g, cx, cy, rad, 90, 3, a(210, accent));
            ring(g, cx, cy, rad + 7.0F, 60, 2, a(110, accent));
        }
    }

    /** A black band with torn glowing edges that sweeps across the screen and uncovers the new scene behind it. */
    private static void sweep(GuiGraphics g, int w, int h, float p, float elapsed, boolean vertical, boolean reverse, float jag) {
        float span = vertical ? h : w;
        float lead = Mth.lerp(Mth.clamp(p / 0.55F, 0.0F, 1.0F), -120.0F, span + 120.0F);
        float trail = Mth.lerp(Mth.clamp((p - 0.45F) / 0.55F, 0.0F, 1.0F), -120.0F, span + 120.0F);
        int cross = vertical ? w : h;
        int step = 3;
        for (int i = 0; i < cross; i += step) {
            float n1 = Mth.sin(i * 0.045F + seed) * jag * 0.55F + Mth.sin(i * 0.13F + elapsed * 0.25F) * jag * 0.25F
                    + (hash(i / step, (int) seed) - 0.5F) * jag * 0.45F;
            float n2 = Mth.sin(i * 0.05F + seed * 0.5F) * jag * 0.5F + (hash(i / step, (int) seed + 7) - 0.5F) * jag * 0.5F;
            int l = (int) Mth.clamp(lead + n1, -50.0F, span + 50.0F);
            int t = (int) Mth.clamp(trail + n2, -50.0F, span + 50.0F);
            int from = Math.max(0, t);
            int to = Math.min((int) span, l);
            if (to > from) {
                fillBand(g, w, h, vertical, reverse, i, step, from, to, 0xFF000000);
            }
            if (l >= 0 && l < span) {
                fillBand(g, w, h, vertical, reverse, i, step, l - 3, l + 1, a(235, accent));
                fillBand(g, w, h, vertical, reverse, i, step, l + 1, l + 9, a(70, accent));
            }
            if (t >= 0 && t < span) {
                fillBand(g, w, h, vertical, reverse, i, step, t, t + 3, a(170, accent));
            }
        }
    }

    private static void fillBand(GuiGraphics g, int w, int h, boolean vertical, boolean reverse, int pos, int step,
                                 int from, int to, int color) {
        if (to <= from) {
            return;
        }
        if (vertical) {
            if (reverse) {
                g.fill(pos, h - to, pos + step, h - from, color);
            } else {
                g.fill(pos, from, pos + step, to, color);
            }
        } else if (reverse) {
            g.fill(w - to, pos, w - from, pos + step, color);
        } else {
            g.fill(from, pos, to, pos + step, color);
        }
    }

    private static void shatter(GuiGraphics g, int w, int h, float p, float elapsed) {
        float c = cover(p);
        g.fill(0, 0, w, h, a((int) (255.0F * c), 0x000000));
        float grow = Mth.clamp(p / 0.38F, 0.0F, 1.0F);
        float fade = 1.0F - Mth.clamp((p - 0.52F) / 0.16F, 0.0F, 1.0F);
        if (fade > 0.0F) {
            int cx = w / 2;
            int cy = h / 2;
            float maxR = (float) Math.hypot(w, h) * 0.55F;
            float len = maxR * (1.0F - (float) Math.pow(1.0F - grow, 3.0));
            int cracks = 17;
            for (int i = 0; i < cracks; i++) {
                Random r = new Random(seed + i * 7919L);
                float ang = i * Mth.TWO_PI / cracks + (r.nextFloat() - 0.5F) * 0.3F;
                float x = cx;
                float y = cy;
                float dist = 0.0F;
                while (dist < len) {
                    float seg = 9.0F + r.nextFloat() * 14.0F;
                    ang += (r.nextFloat() - 0.5F) * 0.55F;
                    float nx = x + Mth.cos(ang) * seg;
                    float ny = y + Mth.sin(ang) * seg;
                    float taper = 1.0F - dist / maxR;
                    line(g, x, y, nx, ny, taper > 0.45F ? 3 : 2, a((int) (230 * fade), 0xFFFFFF));
                    if (taper > 0.4F) {
                        line(g, x, y, nx, ny, 7, a((int) (46 * fade), accent));
                    }
                    if (r.nextFloat() < 0.16F && dist > 40.0F) {
                        float ba = ang + (r.nextBoolean() ? 0.9F : -0.9F);
                        line(g, nx, ny, nx + Mth.cos(ba) * 30.0F, ny + Mth.sin(ba) * 30.0F, 2, a((int) (170 * fade), 0xFFFFFF));
                    }
                    x = nx;
                    y = ny;
                    dist += seg;
                }
            }
        }
        float flash = Mth.clamp(1.0F - Math.abs(p - 0.45F) / 0.05F, 0.0F, 1.0F);
        if (flash > 0.0F) {
            g.fill(0, 0, w, h, a(flashAlpha(255.0F * flash), 0xFFFFFF));
        }
    }

    private static void pulse(GuiGraphics g, int w, int h, float p, float elapsed) {
        float c = cover(p);
        float phase = elapsed * 0.33F;
        float beat = (float) Math.pow(Math.max(0.0F, Mth.sin(phase)), 6.0) + 0.6F * (float) Math.pow(Math.max(0.0F, Mth.sin(phase - 0.95F)), 6.0);
        beat = Mth.clamp(beat, 0.0F, 1.0F);
        g.fill(0, 0, w, h, a((int) (255.0F * c), 0x000000));
        int al = (int) ((50.0F + 150.0F * beat) * (0.35F + 0.65F * Math.max(c, 0.25F)));
        int edge = (int) (h * 0.30F + beat * h * 0.07F);
        g.fillGradient(0, 0, w, edge, a(al, accent), a(0, accent));
        g.fillGradient(0, h - edge, w, h, a(0, accent), a(al, accent));
        int sides = (int) (w * 0.18F + beat * w * 0.03F);
        int n = 14;
        for (int i = 0; i < n; i++) {
            float k = 1.0F - i / (float) n;
            int alpha = (int) (al * k * k);
            int x0 = i * sides / n;
            int x1 = (i + 1) * sides / n;
            g.fill(x0, 0, x1, h, a(alpha, accent));
            g.fill(w - x1, 0, w - x0, h, a(alpha, accent));
        }
    }

    /** Old CRT switching off (arg 0) or on (arg 1). */
    private static void tv(GuiGraphics g, int w, int h, float p) {
        float q = arg >= 0.5F ? 1.0F - p : p;
        int cx = w / 2;
        int cy = h / 2;
        if (q < 0.55F) {
            float e = smooth(q / 0.55F);
            int bar = (int) (h * 0.5F * e);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            if (bar > 0) {
                g.fill(0, bar, w, bar + 2, a(200, 0xFFFFFF));
                g.fill(0, h - bar - 2, w, h - bar, a(200, 0xFFFFFF));
                g.fillGradient(0, bar + 2, w, bar + 2 + Math.min(18, h / 2 - bar), a(70, 0xFFFFFF), a(0, 0xFFFFFF));
                g.fillGradient(0, h - bar - 2 - Math.min(18, h / 2 - bar), w, h - bar - 2, a(0, 0xFFFFFF), a(70, 0xFFFFFF));
            }
        } else if (q < 0.80F) {
            float e = smooth((q - 0.55F) / 0.25F);
            g.fill(0, 0, w, h, 0xFF000000);
            int half = (int) (w * 0.5F * (1.0F - e));
            if (half > 1) {
                g.fill(cx - half, cy - 2, cx + half, cy + 2, 0xFFFFFFFF);
                g.fill(cx - half, cy - 6, cx + half, cy + 6, a(60, 0xFFFFFF));
            }
        } else {
            g.fill(0, 0, w, h, 0xFF000000);
            float k = 1.0F - (q - 0.80F) / 0.20F;
            int dot = 2 + (int) (4 * k);
            g.fill(cx - dot, cy - dot, cx + dot, cy + dot, a((int) (255 * k), 0xFFFFFF));
            g.fill(cx - dot * 3, cy - dot * 3, cx + dot * 3, cy + dot * 3, a((int) (60 * k), 0xFFFFFF));
        }
    }

    // ------------------------------------------------------------------ rewind

    private static void rewind(GuiGraphics g, int w, int h, float p, float elapsed) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int cx = w / 2;
        int cy = h / 2;
        float fadeIn = Mth.clamp(elapsed / 30.0F, 0.0F, 1.0F);
        float fadeOut = 1.0F - Mth.clamp((p - 0.93F) / 0.07F, 0.0F, 1.0F);
        float env = Math.min(fadeIn, 1.0F);
        float dayQ = Mth.clamp(elapsed / REWIND_TICKS, 0.0F, 1.0F);
        float dt = arg * (1.0F - dayQ);
        Random r = new Random(seed + (long) (elapsed * 0.7F));

        // cold tint that slowly turns into light
        g.fill(0, 0, w, h, a((int) ((26.0F + 22.0F * Mth.sin(elapsed * 0.05F)) * env), 0x2A6BFF));

        // rolling tape noise, always moving upwards
        int bands = 2 + (int) (p * 5.0F);
        for (int i = 0; i < bands; i++) {
            float speed = 0.9F + i * 0.45F + p * 3.0F;
            float y = h - ((elapsed * speed * 3.1F + i * h / (float) bands * 1.37F) % (h + 90.0F));
            int bh = 14 + (i % 3) * 11;
            g.fill(0, (int) y, w, (int) y + bh, a((int) (20 * env), 0xFFFFFF));
            for (int k = 0; k < 16; k++) {
                int sx = r.nextInt(Math.max(1, w));
                int sw = 18 + r.nextInt(Math.max(1, w / 5));
                int sy = (int) y + k * bh / 16;
                g.fill(sx, sy, sx + sw, sy + Math.max(1, bh / 16), a((int) ((40 + r.nextInt(90)) * env), 0xFFFFFF));
            }
        }

        // speed lines streaming inwards-out
        int rays = 36;
        float clockR = h * 0.20F;
        for (int i = 0; i < rays; i++) {
            float ang = i * Mth.TWO_PI / rays + hash(i, 3) * 0.2F;
            float base = clockR * 1.35F + ((elapsed * (5.0F + p * 9.0F) + hash(i, 9) * 400.0F) % (h * 0.7F));
            float len = 14.0F + 44.0F * p * hash(i, 5);
            line(g, cx + Mth.cos(ang) * base, cy + Mth.sin(ang) * base * 0.62F,
                    cx + Mth.cos(ang) * (base + len), cy + Mth.sin(ang) * (base + len) * 0.62F, 2, a((int) (80 * env), accent));
        }

        // the clock; both hands run counter-clockwise, faster and faster
        float spin = -(elapsed * (0.10F + 0.55F * p));
        ring(g, cx, cy, clockR, 72, 2, a((int) (200 * env), 0xFFFFFF));
        ring(g, cx, cy, clockR * 1.06F, 12, 5, a((int) (230 * env), accent));
        line(g, cx, cy, cx + Mth.sin(spin) * clockR * 0.92F, cy - Mth.cos(spin) * clockR * 0.92F, 3, a((int) (240 * env), 0xFFFFFF));
        float hourAng = spin / 12.0F;
        line(g, cx, cy, cx + Mth.sin(hourAng) * clockR * 0.58F, cy - Mth.cos(hourAng) * clockR * 0.58F, 5, a((int) (240 * env), accent));
        g.fill(cx - 4, cy - 4, cx + 4, cy + 4, a((int) (255 * env), 0xFFFFFF));

        // the counter
        int day = (int) (dt / 24000.0F);
        float tod = dt % 24000.0F;
        int hour = (int) ((tod / 1000.0F + 6.0F) % 24.0F);
        int minute = (int) ((tod % 1000.0F) / 1000.0F * 60.0F);
        float dayScale = 3.4F;
        bigText(g, font, "ДЕНЬ " + day, cx, cy + clockR * 1.22F, dayScale, a((int) (255 * env), 0xFFFFFF));
        g.drawCenteredString(font, String.format(Locale.ROOT, "%02d:%02d", hour, minute), cx, (int) (cy + clockR * 1.22F + 9.0F * dayScale),
                a((int) (230 * env), accent));

        // the tape deck
        int bars = Math.max(12, (int) (h * 0.085F * Math.min(1.0F, fadeIn * 2.0F) * fadeOut));
        int barColor = a((int) (225 * fadeOut), 0x05030B);
        g.fill(0, 0, w, bars, barColor);
        g.fill(0, h - bars, w, h, barColor);
        g.fill(0, bars - 2, w, bars, a((int) (190 * fadeOut), accent));
        g.fill(0, h - bars, w, h - bars + 2, a((int) (190 * fadeOut), accent));
        boolean blink = ((int) (elapsed / 14.0F)) % 2 == 0;
        g.drawString(font, (blink ? "<< " : "   ") + "ПЕРЕМОТКА", 14, bars + 8, a((int) (255 * env), 0xFFFFFF), true);
        int pct = (int) (dayQ * 100.0F);
        String label = "ВОССТАНОВЛЕНИЕ МИРА  " + pct + "%";
        g.drawString(font, label, 14, h - bars - 22, a((int) (255 * env), accent), true);
        int bx0 = 14;
        int bx1 = w - 14;
        g.fill(bx0, h - bars - 10, bx1, h - bars - 6, a((int) (90 * env), 0xFFFFFF));
        g.fill(bx0, h - bars - 10, bx0 + (int) ((bx1 - bx0) * dayQ), h - bars - 6, a((int) (240 * env), accent));

        // scanlines
        for (int y = 0; y < h; y += 3) {
            g.fill(0, y, w, y + 1, a((int) (26 * env), 0x000000));
        }

        // the end: day zero and a whiteout that the server then fades away
        float zero = Mth.clamp((p - 0.80F) / 0.10F, 0.0F, 1.0F);
        if (zero > 0.0F) {
            bigText(g, font, "ДЕНЬ 0", cx, cy - 18.0F, 7.0F, a((int) (255 * zero), 0xFFFFFF));
        }
        float white = Mth.clamp((p - 0.90F) / 0.10F, 0.0F, 1.0F);
        if (white > 0.0F) {
            g.fill(0, 0, w, h, a(flashAlpha(255.0F * white), 0xFFFFFF));
        }
    }
}
