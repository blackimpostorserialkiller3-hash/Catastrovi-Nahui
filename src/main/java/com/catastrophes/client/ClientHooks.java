package com.catastrophes.client;

import com.catastrophes.ClientConfig;
import net.minecraft.client.Minecraft;

/** Everything the network layer calls on the client side. Only loaded on the client. */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void music(String track, int mode) {
        BattleMusic.command(track, mode);
    }

    public static void fx(String kind, int ticks, float strength) {
        FxOverlay.trigger(kind, ticks, strength);
    }

    public static void cinematic(String title, String subtitle, int ticks, int accent) {
        FxOverlay.showCinematic(title, subtitle, ticks, accent);
    }

    public static void cine(String kind, int ticks, int accent, float arg) {
        CineOverlay.start(kind, ticks, accent, arg);
    }

    public static void dialogue(String speaker, String text, int ticks) {
        FxOverlay.showDialogue(speaker, text.replace("{name}", userName()), ticks);
    }

    public static void openFnf(boolean overlay) {
        BattleMusic.command("", 3);
        Minecraft.getInstance().setScreen(new FnfScreen(overlay));
    }

    public static void openChoice(String key, String title, String yes, String no) {
        if ("close".equals(key)) {
            if (Minecraft.getInstance().screen instanceof ChoiceScreen) {
                Minecraft.getInstance().setScreen(null);
            }
            return;
        }
        Minecraft.getInstance().setScreen(new ChoiceScreen(key, title, yes, no));
    }

    public static String userName() {
        if (ClientConfig.USE_SYSTEM_USER_NAME.get()) {
            try {
                String name = System.getProperty("user.name");
                if (name != null && !name.isBlank()) {
                    return name;
                }
            } catch (SecurityException ignored) {
                // fall through to the nickname
            }
        }
        return Minecraft.getInstance().getUser().getName();
    }
}
