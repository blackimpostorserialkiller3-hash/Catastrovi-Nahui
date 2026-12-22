package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Client-only flight camera roll controls for the Silence ending. */
@Mod.EventBusSubscriber(modid = CatastrophesMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class GhostFlightController {
    private static final String CATEGORY = "key.categories.catastrophes";
    private static final KeyMapping ROLL_LEFT = new KeyMapping(
            "key.catastrophes.ghost_roll_left", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    private static final KeyMapping ROLL_RIGHT = new KeyMapping(
            "key.catastrophes.ghost_roll_right", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);

    private static boolean enabled;
    private static float roll;

    private GhostFlightController() {
    }

    public static void registerKeys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(ROLL_LEFT);
        event.register(ROLL_RIGHT);
    }

    public static void setEnabled(boolean active) {
        enabled = active;
        if (!active) roll = 0.0F;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!enabled || Minecraft.getInstance().player == null) {
            roll = Mth.approach(roll, 0.0F, 4.0F);
            return;
        }
        float direction = (ROLL_RIGHT.isDown() ? 1.0F : 0.0F) - (ROLL_LEFT.isDown() ? 1.0F : 0.0F);
        roll = Mth.approach(roll, direction * 72.0F, 3.5F);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (enabled && Minecraft.getInstance().player != null) {
            event.setRoll(event.getRoll() + roll);
        }
    }
}
