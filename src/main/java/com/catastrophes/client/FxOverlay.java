package com.catastrophes.client;

import com.catastrophes.ClientConfig;
import com.catastrophes.CatastrophesMod;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Locale;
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
        return shakeTicks > 0 ? shakeStrength * Math.min(1.0F, shakeTicks / 10.0F) * ClientConfig.SCREEN_SHAKE.get().floatValue() : 0.0F;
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
            g.fill(0, 0, w, h, ((int) (Mth.clamp(white, 0.0F, 1.0F) * 255.0F * ClientConfig.FLASH_STRENGTH.get().floatValue()) << 24) | 0xFFFFFF);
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
        float progress = Mth.clamp(elapsed / Math.max(1.0F, cinematicTotal), 0.0F, 1.0F);
        String kicker = "";
        String title = cinematicTitle;
        int bar = title.indexOf('|');
        if (bar >= 0) {
            kicker = title.substring(0, bar);
            title = title.substring(bar + 1);
        }
        drawStageMotif(g, w, h, elapsed, progress, (int) (125.0F * Math.min(fadeIn, fadeOut)), title);
        int black = (alpha << 24) | 0x05030B;
        int accent = ((alpha * 3 / 4) << 24) | (cinematicAccent & 0x00FFFFFF);
        g.fill(0, 0, w, bars, black);
        g.fill(0, h - bars, w, h, black);
        g.fill(0, Math.max(0, bars - 2), w, bars, accent);
        g.fill(0, h - bars, w, h - bars + 2, accent);
        if (alpha > 0 && !title.isEmpty()) {
            // the title slides in from a wide letter-spacing and settles
            float settle = 1.0F - (float) Math.pow(1.0F - Mth.clamp(elapsed / 26.0F, 0.0F, 1.0F), 3.0);
            String spaced = spaceOut(title, Math.round((1.0F - settle) * 3.0F) + 1);
            int a255 = Mth.clamp(alpha + 45, 0, 255);
            if (!kicker.isEmpty()) {
                g.drawCenteredString(mc.font, spaceOut(kicker, 2), w / 2, h / 2 - 38,
                        (a255 << 24) | (cinematicAccent & 0x00FFFFFF));
            }
            float scale = 3.0F;
            g.pose().pushPose();
            g.pose().translate(w / 2.0F, h / 2.0F - 24.0F, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            g.drawCenteredString(mc.font, spaced, 0, 0, (a255 << 24) | 0xFFFFFF);
            g.pose().popPose();
            int ruleHalf = (int) (Math.min(w * 0.30F, 60.0F + mc.font.width(spaced) * scale * 0.5F) * settle);
            g.fill(w / 2 - ruleHalf, h / 2 + 3, w / 2 + ruleHalf, h / 2 + 4, accent);
            if (!cinematicSubtitle.isEmpty()) {
                g.drawCenteredString(mc.font, cinematicSubtitle, w / 2, h / 2 + 10,
                        (Mth.clamp((int) (alpha * settle), 0, 255) << 24) | (cinematicAccent & 0x00FFFFFF));
            }
        }
    }

    private static String spaceOut(String text, int gap) {
        if (gap <= 0 || text.length() > 28) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        String pad = " ".repeat(Math.max(0, gap - 1));
        for (int i = 0; i < text.length(); i++) {
            out.append(text.charAt(i));
            if (i < text.length() - 1 && text.charAt(i) != ' ') {
                out.append(pad);
            }
        }
        return out.toString();
    }

    /** Per-stage motion graphic shown beneath the letterbox title card. */
    private static void drawStageMotif(GuiGraphics g, int w, int h, float elapsed, float progress, int alpha, String shownTitle) {
        if (alpha <= 0 || shownTitle.isEmpty()) return;
        String title = shownTitle.toLowerCase(Locale.ROOT);
        int glow = (Mth.clamp(alpha, 0, 150) << 24) | (cinematicAccent & 0x00FFFFFF);
        int white = (Mth.clamp(alpha + 28, 0, 180) << 24) | 0x00FFFFFF;
        float pulse = 0.5F + 0.5F * Mth.sin(elapsed * 0.12F);
        int cx = w / 2, cy = h / 2;
        if (title.contains("mirror") || title.contains("зеркал")) {
            for (int i = 0; i < 13; i++) {
                float x = i * w / 13.0F + Mth.sin(elapsed * 0.035F + i) * 24.0F;
                float y = i * h / 13.0F + Mth.cos(elapsed * 0.027F + i * 1.7F) * 20.0F;
                g.pose().pushPose(); g.pose().translate(x, y, 0.0F);
                g.pose().mulPose(Axis.ZP.rotationDegrees(i * 19.0F + elapsed * 0.08F));
                g.fill(-4, -24, 4, 24, glow); g.fill(-2, -17, 2, 17, white); g.pose().popPose();
            }
        } else if (title.contains("world") && !title.contains("end of") || title.contains("парад миров")) {
            drawRing(g,cx,cy,h*(0.17F+pulse*0.035F),elapsed*0.002F,glow);
            drawRing(g,cx,cy,h*0.28F,-elapsed*0.0017F,white);
            for(int i=0;i<6;i++){float a=elapsed*0.012F+i*Mth.TWO_PI/6.0F;int x=(int)(cx+Mth.cos(a)*h*0.29F);int y=(int)(cy+Mth.sin(a)*h*0.17F);g.fill(x-16,y-24,x+16,y+24,glow);g.fill(x-11,y-20,x+11,y+20,0x66030A16);}
        } else if (title.contains("look back") || title.contains("escape") || title.contains("оглядывайся")) {
            for(int i=0;i<22;i++){float width=w*(0.18F+(i%5)*0.07F);int y=(int)((i*37%Math.max(1,h))+Mth.sin(elapsed*0.08F+i)*12.0F);int x=(int)(progress<0.5F?w-width:(w-width)*0.35F);g.fill(x,y,x+(int)width,y+(i%4==0?3:1),glow);}
        } else if (title.contains("face") || title.contains("лицо")) {
            int fw=(int)(h*(0.30F+pulse*0.025F)),fh=(int)(h*0.38F),x=cx-fw/2,y=cy-fh/2;
            g.fill(x,y,x+fw,y+fh,white);
            g.fill(x+fw/5,y+fh/3,x+fw*2/5,y+fh/3+8,(alpha<<24)|0x00080A18);
            g.fill(x+fw*3/5,y+fh/3,x+fw*4/5,y+fh/3+9,(alpha<<24)|0x00FF243F);
            g.fill(x+fw/3,y+fh*2/3,x+fw*2/3,y+fh*2/3+10+(int)(pulse*18),(alpha<<24)|0x00100611);
            for(int i=0;i<7;i++){int yy=y+i*fh/7;g.fill(0,yy,w,yy+1,glow);}
        } else if (title.contains("dead") || title.contains("мёртв") || title.contains("мертв")) {
            for(int i=0;i<9;i++){int x=(int)(i*w/9.0F+Mth.sin(elapsed*0.02F+i)*18.0F);int y=(int)(h*(0.30F+(i%3)*0.11F+Mth.sin(elapsed*0.018F+i*1.8F)*0.04F));g.fill(x-6,y-18,x+6,y-6,white);g.fill(x-10,y-5,x+10,y+25,glow);}
        } else if (title.contains("quiet") || title.contains("комнат")) {
            int r=(int)(h*(0.12F+pulse*0.02F));drawRing(g,cx,cy,r,elapsed*0.0015F,white);
            g.fillGradient(cx-r,cy-r,cx+r,cy+r,(alpha/2<<24)|0x00FFD5A0,0x00000000);
        } else if (title.contains("end of the world") || title.contains("конец света")) {
            for(int i=0;i<17;i++){float x=i*w/17.0F,y=i*h/17.0F;g.pose().pushPose();g.pose().translate(x,y,0.0F);g.pose().mulPose(Axis.ZP.rotationDegrees(34.0F));int len=36+(i%4)*18;g.fill(-2,-len,2,len,glow);g.pose().popPose();}
        } else if (title.contains("heart") || title.contains("сердце")) {
            drawRing(g,cx,cy,h*(0.14F+pulse*0.03F),elapsed*0.004F,white);
            for(int i=0;i<4;i++){float a=i*Mth.HALF_PI+elapsed*0.0015F;int x=(int)(cx+Mth.cos(a)*w*0.48F),y=(int)(cy+Mth.sin(a)*h*0.35F);g.fill(Math.min(cx,x),Math.min(cy,y),Math.max(cx,x)+2,Math.max(cy,y)+2,glow);}g.fill(cx-9,cy-9,cx+9,cy+9,white);
        } else if (title.contains("oblivion") || title.contains("silence") || title.contains("забвение") || title.contains("тишина")) {
            for(int i=0;i<22;i++){int x=i*w/22,y=(int)(h*0.15F+Mth.sin(elapsed*0.03F+i*1.2F)*h*0.28F);g.fill(x,y,x+2+i%3,y+h/2,glow);}int flash=(int)(pulse*alpha*0.65F);g.fill(0,cy-2,w,cy+2,(flash<<24)|0x00FFFFFF);
        } else if (title.contains("last song") || title.contains("песня")) {
            for(int i=0;i<4;i++){int x=cx-100+i*66,y=(int)(cy+Mth.sin(elapsed*0.018F+i)*28.0F);g.fill(x-12,y-30,x+12,y+30,glow);g.fill(x-4,y-38,x+4,y+38,white);}drawRing(g,cx,cy,h*0.25F,elapsed*0.002F,glow);
        } else if (title.contains("fall") || title.contains("распад")) {
            for(int i=0;i<28;i++){int x=i*43%Math.max(1,w),y=(int)((i*59+elapsed*(0.12F+(i%4)*0.04F))%Math.max(1,h));g.fill(x,y,x+3+i%4,y+2+i%3,glow);}
        } else if (title.contains("rift remembers") || title.contains("promise") || title.contains("помнит") || title.contains("обещание")) {
            drawRing(g,cx,cy,h*(0.19F+pulse*0.02F),-elapsed*0.001F,white);
            for(int i=0;i<12;i++){int x=i*w/12,y=(int)(h*((progress+i*0.083F)%1.0F));g.fill(x,y,x+1,y+22,glow);}
        } else drawRing(g,cx,cy,h*(0.16F+pulse*0.03F),elapsed*0.001F,glow);
    }

    private static void drawRing(GuiGraphics g,int cx,int cy,float radius,float rotation,int color) {
        for(int i=0;i<48;i++){float a=rotation+i*Mth.TWO_PI/48.0F;int x=cx+(int)(Mth.cos(a)*radius),y=cy+(int)(Mth.sin(a)*radius*0.62F);int dot=i%6==0?4:2;g.fill(x,y,x+dot,y+dot,color);}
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
