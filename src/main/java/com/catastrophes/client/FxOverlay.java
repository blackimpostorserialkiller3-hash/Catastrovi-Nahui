package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Screen-space effects driven by the server: flashes, fades, the grey ghost filter and dialogue boxes. */
@Mod.EventBusSubscriber(modid = CatastrophesMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FxOverlay {
    private static float white;
    private static float whiteDecay;
    private static float black;
    private static float blackTarget;
    private static float blackStep;
    private static boolean ghost;
    private static int shakeTicks;
    private static float shakeStrength;
    private static String speaker = "";
    private static String text = "";
    private static int dialogueTotal;
    private static int dialogueLeft;
    private static String cinematicTitle = "";
    private static String cinematicSubtitle = "";
    private static int cinematicTotal;
    private static int cinematicLeft;
    private static int cinematicAccent = 0xFFB070FF;

    private FxOverlay() {
    }

    public static float shake() {
        return shakeTicks > 0 ? shakeStrength * Math.min(1.0F, shakeTicks / 10.0F) : 0.0F;
    }

    public static void trigger(String kind, int ticks, float strength) {
        switch (kind) {
            case "flash" -> {
                white = Math.max(strength, 0.01F);
                whiteDecay = white / Math.max(1, ticks);
            }
            case "white_hold" -> {
                white = 1.0F;
                whiteDecay = 0.0F;
            }
            case "black" -> {
                blackTarget = 1.0F;
                blackStep = 1.0F / Math.max(1, ticks);
            }
            case "clear" -> {
                blackTarget = 0.0F;
                blackStep = 1.0F / Math.max(1, ticks);
                whiteDecay = 1.0F / Math.max(1, ticks);
            }
            case "ghost_on" -> ghost = true;
            case "ghost_off" -> ghost = false;
            case "shake" -> {
                shakeTicks = ticks;
                shakeStrength = strength;
            }
            default -> {
            }
        }
    }

    public static void showDialogue(String who, String line, int ticks) {
        speaker = who;
        text = line;
        dialogueTotal = Math.max(1, ticks);
        dialogueLeft = dialogueTotal;
    }

    public static void showCinematic(String title, String subtitle, int ticks, int accent) {
        cinematicTitle = title == null ? "" : title;
        cinematicSubtitle = subtitle == null ? "" : subtitle;
        cinematicTotal = Math.max(1, Math.min(ticks, 20 * 30));
        cinematicLeft = cinematicTotal;
        cinematicAccent = accent | 0xFF000000;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (white > 0.0F) {
            white = Math.max(0.0F, white - whiteDecay);
        }
        if (black < blackTarget) {
            black = Math.min(blackTarget, black + blackStep);
        } else if (black > blackTarget) {
            black = Math.max(blackTarget, black - blackStep);
        }
        if (shakeTicks > 0) {
            shakeTicks--;
        }
        if (dialogueLeft > 0) {
            dialogueLeft--;
        }
        if (cinematicLeft > 0) {
            cinematicLeft--;
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        white = 0.0F;
        black = 0.0F;
        blackTarget = 0.0F;
        ghost = false;
        shakeTicks = 0;
        dialogueLeft = 0;
        cinematicLeft = 0;
        cinematicTitle = "";
        cinematicSubtitle = "";
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        if (ghost) {
            g.fill(0, 0, w, h, 0x4A7C7C88);
            g.fillGradient(0, 0, w, h / 3, 0x60000000, 0x00000000);
            g.fillGradient(0, h * 2 / 3, w, h, 0x00000000, 0x60000000);
        }
        if (black > 0.0F) {
            g.fill(0, 0, w, h, ((int) (Mth.clamp(black, 0.0F, 1.0F) * 255.0F) << 24));
        }
        if (white > 0.0F) {
            g.fill(0, 0, w, h, ((int) (Mth.clamp(white, 0.0F, 1.0F) * 255.0F) << 24) | 0xFFFFFF);
        }
        if (dialogueLeft > 0) {
            drawDialogue(g, w, h);
        }
        if (cinematicLeft > 0) {
            drawCinematic(g, w, h);
        }
    }

    private static void drawCinematic(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        float elapsed = cinematicTotal - cinematicLeft;
        float fadeIn = Mth.clamp(elapsed / 10.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp(cinematicLeft / 14.0F, 0.0F, 1.0F);
        int alpha = (int) (210.0F * Math.min(fadeIn, fadeOut));
        int bars = Math.max(12, (int) (h * 0.085F * Math.min(1.0F, fadeIn * 2.0F)));
        int black = (alpha << 24) | 0x05030B;
        int accent = ((alpha * 3 / 4) << 24) | (cinematicAccent & 0x00FFFFFF);
        g.fill(0, 0, w, bars, black);
        g.fill(0, h - bars, w, h, black);
        g.fill(0, Math.max(0, bars - 2), w, bars, accent);
        g.fill(0, h - bars, w, h - bars + 2, accent);
        if (alpha > 0 && !cinematicTitle.isEmpty()) {
            g.drawCenteredString(mc.font, cinematicTitle, w / 2, h / 2 - 12, (alpha << 24) | 0xFFFFFF);
            if (!cinematicSubtitle.isEmpty()) {
                g.drawCenteredString(mc.font, cinematicSubtitle, w / 2, h / 2 + 2, (alpha << 24) | (cinematicAccent & 0x00FFFFFF));
            }
        }
    }

    private static void drawDialogue(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        int elapsed = dialogueTotal - dialogueLeft;
        int shown = Math.min(text.length(), Math.max(1, (int) (elapsed * 1.6F)));
        List<FormattedCharSequence> lines = mc.font.split(Component.literal(text.substring(0, shown)), Math.min(w - 40, 420));
        int boxW = Math.min(w - 20, 440);
        int boxH = 22 + lines.size() * 11;
        int x = (w - boxW) / 2;
        int y = h - 80 - boxH;
        float fade = Math.min(1.0F, dialogueLeft / 10.0F);
        int alpha = (int) (fade * 200.0F);
        g.fill(x, y, x + boxW, y + boxH, (alpha << 24) | 0x0A0612);
        g.fill(x, y, x + boxW, y + 1, (alpha << 24) | 0xB070FF);
        if (!speaker.isEmpty()) {
            g.drawString(mc.font, speaker, x + 8, y + 5, 0xFFD070FF, true);
        }
        int ty = y + 17;
        for (FormattedCharSequence line : lines) {
            g.drawString(mc.font, line, x + 8, ty, 0xFFFFFFFF, true);
            ty += 11;
        }
    }
}
