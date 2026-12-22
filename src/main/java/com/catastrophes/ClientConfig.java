package com.catastrophes;

import net.minecraftforge.common.ForgeConfigSpec;

public class ClientConfig {
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue USE_SYSTEM_USER_NAME = B
            .comment("Dialogues call you by your computer user name (read locally, never sent anywhere). If false, your Minecraft nickname is used")
            .define("useSystemUserName", true);
    public static final ForgeConfigSpec.BooleanValue DESKTOP_OVERLAY = B
            .comment("FNF finale: the Colossus climbs out of the game window onto your desktop (transparent click-through window). If false or unsupported, everything stays inside the game window")
            .define("desktopOverlay", false);
    public static final ForgeConfigSpec.IntValue FNF_OFFSET_MS = B
            .comment("FNF audio/visual offset in milliseconds (raise if notes feel early, lower if late)")
            .defineInRange("fnfOffsetMs", 0, -500, 500);
    public static final ForgeConfigSpec.DoubleValue FNF_VOLUME = B
            .comment("FNF song volume")
            .defineInRange("fnfVolume", 1.0D, 0.0D, 1.0D);
    public static final ForgeConfigSpec.BooleanValue FNF_DOWNSCROLL = B
            .comment("FNF arrows scroll downwards instead of upwards")
            .define("fnfDownscroll", false);

    public static final ForgeConfigSpec.DoubleValue SCREEN_SHAKE = B
            .comment("Camera shake strength, 0 turns it off")
            .defineInRange("screenShake", 1.0D, 0.0D, 1.0D);
    public static final ForgeConfigSpec.DoubleValue FLASH_STRENGTH = B
            .comment("Brightness of white flashes, lower it if flashes are uncomfortable")
            .defineInRange("flashStrength", 1.0D, 0.0D, 1.0D);

    public static final ForgeConfigSpec SPEC = B.build();
}
