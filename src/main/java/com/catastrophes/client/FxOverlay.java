package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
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
    private static boolean grayscaleEffectLoaded;
    private static final Logger LOGGER = LogUtils.getLogger();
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
            case "ghost_on" -> setGhostState(true);
            case "ghost_off" -> setGhostState(false);
            case "shake" -> {
                shakeTicks = ticks;
                shakeStrength = strength;
            }
            default -> {
            }
        }
    }

    private static void setGhostState(boolean enabled) {
        ghost = enabled;
        GhostFlightController.setEnabled(enabled);
        Minecraft minecraft = Minecraft.getInstance();
        if (enabled && !grayscaleEffectLoaded) {
            try {
                minecraft.gameRenderer.loadEffect(new ResourceLocation(CatastrophesMod.MODID,
                        "shaders/post/silence_grayscale.json"));
                grayscaleEffectLoaded = true;
            } catch (Exception e) {
                LOGGER.error("Could not load the Silence ending grayscale post effect.", e);
            }
        } else if (!enabled && grayscaleEffectLoaded) {
            minecraft.gameRenderer.shutdownEffect();
            grayscaleEffectLoaded = false;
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
        setGhostState(false);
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
            g.fill(0, 0, w, h, grayscaleEffectLoaded ? 0x207C7C88 : 0x627C7C88);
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
        float progress = Mth.clamp(elapsed / Math.max(1.0F, cinematicTotal), 0.0F, 1.0F);
        drawStageMotif(g, w, h, elapsed, progress, (int) (125.0F * Math.min(fadeIn, fadeOut)));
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

    /** Per-stage motion graphic shown beneath the letterbox title card. */
    private static void drawStageMotif(GuiGraphics g, int w, int h, float elapsed, float progress, int alpha) {
        if (alpha <= 0 || cinematicTitle.isEmpty()) return;
        String title = cinematicTitle.toLowerCase(Locale.ROOT);
        int glow = (Mth.clamp(alpha, 0, 150) << 24) | (cinematicAccent & 0x00FFFFFF);
        int white = (Mth.clamp(alpha + 28, 0, 180) << 24) | 0x00FFFFFF;
        float pulse = 0.5F + 0.5F * Mth.sin(elapsed * 0.12F);
        int cx = w / 2, cy = h / 2;
        if (title.contains("mirror")) {
            for (int i = 0; i < 13; i++) {
                float x = i * w / 13.0F + Mth.sin(elapsed * 0.035F + i) * 24.0F;
                float y = i * h / 13.0F + Mth.cos(elapsed * 0.027F + i * 1.7F) * 20.0F;
                g.pose().pushPose(); g.pose().translate(x, y, 0.0F);
                g.pose().mulPose(Axis.ZP.rotationDegrees(i * 19.0F + elapsed * 0.08F));
                g.fill(-4, -24, 4, 24, glow); g.fill(-2, -17, 2, 17, white); g.pose().popPose();
            }
        } else if (title.contains("world")) {
            drawRing(g,cx,cy,h*(0.17F+pulse*0.035F),elapsed*0.002F,glow);
            drawRing(g,cx,cy,h*0.28F,-elapsed*0.0017F,white);
            for(int i=0;i<6;i++){float a=elapsed*0.012F+i*Mth.TWO_PI/6.0F;int x=(int)(cx+Mth.cos(a)*h*0.29F);int y=(int)(cy+Mth.sin(a)*h*0.17F);g.fill(x-16,y-24,x+16,y+24,glow);g.fill(x-11,y-20,x+11,y+20,0x66030A16);}
        } else if (title.contains("look back") || title.contains("escape")) {
            for(int i=0;i<22;i++){float width=w*(0.18F+(i%5)*0.07F);int y=(int)((i*37%Math.max(1,h))+Mth.sin(elapsed*0.08F+i)*12.0F);int x=(int)(progress<0.5F?w-width:(w-width)*0.35F);g.fill(x,y,x+(int)width,y+(i%4==0?3:1),glow);}
        } else if (title.contains("face")) {
            int fw=(int)(h*(0.30F+pulse*0.025F)),fh=(int)(h*0.38F),x=cx-fw/2,y=cy-fh/2;
            g.fill(x,y,x+fw,y+fh,white);
            g.fill(x+fw/5,y+fh/3,x+fw*2/5,y+fh/3+8,(alpha<<24)|0x00080A18);
            g.fill(x+fw*3/5,y+fh/3,x+fw*4/5,y+fh/3+9,(alpha<<24)|0x00FF243F);
            g.fill(x+fw/3,y+fh*2/3,x+fw*2/3,y+fh*2/3+10+(int)(pulse*18),(alpha<<24)|0x00100611);
            for(int i=0;i<7;i++){int yy=y+i*fh/7;g.fill(0,yy,w,yy+1,glow);}
        } else if (title.contains("dead")) {
            for(int i=0;i<9;i++){int x=(int)(i*w/9.0F+Mth.sin(elapsed*0.02F+i)*18.0F);int y=(int)(h*(0.30F+(i%3)*0.11F+Mth.sin(elapsed*0.018F+i*1.8F)*0.04F));g.fill(x-6,y-18,x+6,y-6,white);g.fill(x-10,y-5,x+10,y+25,glow);}
        } else if (title.contains("quiet")) {
            int r=(int)(h*(0.12F+pulse*0.02F));drawRing(g,cx,cy,r,elapsed*0.0015F,white);
            g.fillGradient(cx-r,cy-r,cx+r,cy+r,(alpha/2<<24)|0x00FFD5A0,0x00000000);
        } else if (title.contains("end of the world")) {
            for(int i=0;i<17;i++){float x=i*w/17.0F,y=i*h/17.0F;g.pose().pushPose();g.pose().translate(x,y,0.0F);g.pose().mulPose(Axis.ZP.rotationDegrees(34.0F));int len=36+(i%4)*18;g.fill(-2,-len,2,len,glow);g.pose().popPose();}
        } else if (title.contains("heart")) {
            drawRing(g,cx,cy,h*(0.14F+pulse*0.03F),elapsed*0.004F,white);
            for(int i=0;i<4;i++){float a=i*Mth.HALF_PI+elapsed*0.0015F;int x=(int)(cx+Mth.cos(a)*w*0.48F),y=(int)(cy+Mth.sin(a)*h*0.35F);g.fill(Math.min(cx,x),Math.min(cy,y),Math.max(cx,x)+2,Math.max(cy,y)+2,glow);}g.fill(cx-9,cy-9,cx+9,cy+9,white);
        } else if (title.contains("oblivion") || title.contains("silence")) {
            for(int i=0;i<22;i++){int x=i*w/22,y=(int)(h*0.15F+Mth.sin(elapsed*0.03F+i*1.2F)*h*0.28F);g.fill(x,y,x+2+i%3,y+h/2,glow);}int flash=(int)(pulse*alpha*0.65F);g.fill(0,cy-2,w,cy+2,(flash<<24)|0x00FFFFFF);
        } else if (title.contains("last song")) {
            for(int i=0;i<4;i++){int x=cx-100+i*66,y=(int)(cy+Mth.sin(elapsed*0.018F+i)*28.0F);g.fill(x-12,y-30,x+12,y+30,glow);g.fill(x-4,y-38,x+4,y+38,white);}drawRing(g,cx,cy,h*0.25F,elapsed*0.002F,glow);
        } else if (title.contains("fall")) {
            for(int i=0;i<28;i++){int x=i*43%Math.max(1,w),y=(int)((i*59+elapsed*(0.12F+(i%4)*0.04F))%Math.max(1,h));g.fill(x,y,x+3+i%4,y+2+i%3,glow);}
        } else if (title.contains("rift remembers") || title.contains("promise")) {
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
