package com.catastrophes.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * The Colossus climbing out of the game window onto the desktop: a second, transparent, click-through, always-on-top GLFW
 * window that shows a copy of the puppet rendered into an offscreen target. Anything that goes wrong closes it and the
 * puppet simply stays inside the game window. Windows/Linux only (no macOS).
 */
public final class FnfOverlay {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int PX_W = 640;
    private static final int PX_H = 720;
    private static boolean disabled;

    private long handle;
    private TextureTarget target;
    private long mainHandle;
    private int startY;
    private int endY;
    private int px;
    private int shown;
    private float units;

    public static boolean supported() {
        return !disabled && !Minecraft.ON_OSX;
    }

    public static void disable() {
        disabled = true;
    }

    /** Width and height of the drawing area in GUI units. */
    public float unitsW() {
        return PX_W / units;
    }

    public float unitsH() {
        return PX_H / units;
    }

    public boolean isOpen() {
        return handle != 0L;
    }

    public boolean open() {
        if (!supported()) {
            return false;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            Window win = mc.getWindow();
            mainHandle = win.getWindow();
            units = (float) Math.max(1.0D, win.getGuiScale());
            GLFW.glfwDefaultWindowHints();
            GLFW.glfwWindowHint(GLFW.GLFW_TRANSPARENT_FRAMEBUFFER, GLFW.GLFW_TRUE);
            GLFW.glfwWindowHint(GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FLOATING, GLFW.GLFW_TRUE);
            GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(0x0002000D, GLFW.GLFW_TRUE); // GLFW_MOUSE_PASSTHROUGH
            handle = GLFW.glfwCreateWindow(PX_W, PX_H, "", 0L, mainHandle);
            GLFW.glfwDefaultWindowHints();
            GLFW.glfwMakeContextCurrent(mainHandle);
            if (handle == 0L) {
                disabled = true;
                return false;
            }
            GLFW.glfwSetWindowAttrib(handle, 0x0002000D, GLFW.GLFW_TRUE);
            int[] wx = new int[1];
            int[] wy = new int[1];
            int[] ww = new int[1];
            int[] wh = new int[1];
            GLFW.glfwGetWindowPos(mainHandle, wx, wy);
            GLFW.glfwGetWindowSize(mainHandle, ww, wh);
            px = wx[0] + (int) (ww[0] * 0.03D) - PX_W / 4;
            endY = wy[0] + wh[0] - PX_H + 40;
            startY = wy[0] + wh[0] + 20;
            GLFW.glfwSetWindowPos(handle, px, startY);
            GLFW.glfwShowWindow(handle);
            GLFW.glfwFocusWindow(mainHandle);
            target = new TextureTarget(PX_W, PX_H, true, Minecraft.ON_OSX);
            target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            shown = 0;
            return true;
        } catch (Throwable e) {
            LOG.warn("Desktop overlay is not available, staying inside the game window", e);
            disabled = true;
            close();
            return false;
        }
    }

    /** Draws one frame. rise goes from 0 (below the game window) to 1 (standing). */
    public void frame(Consumer<GuiGraphics> painter, float rise) {
        if (handle == 0L) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
            VertexSorting oldSorting = RenderSystem.getVertexSorting();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, unitsW(), unitsH(), 0.0F, 1000.0F, 21000.0F),
                    VertexSorting.ORTHOGRAPHIC_Z);
            PoseStack mv = RenderSystem.getModelViewStack();
            mv.pushPose();
            mv.setIdentity();
            mv.translate(0.0F, 0.0F, -11000.0F);
            RenderSystem.applyModelViewMatrix();
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            painter.accept(g);
            g.flush();
            mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            mc.getMainRenderTarget().bindWrite(true);

            int y = (int) (startY + (endY - startY) * rise);
            GLFW.glfwSetWindowPos(handle, px, y);
            GLFW.glfwMakeContextCurrent(handle);
            GLFW.glfwSwapInterval(0);
            GL11.glViewport(0, 0, PX_W, PX_H);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glLoadIdentity();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glLoadIdentity();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, target.getColorTextureId());
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0F, 0.0F);
            GL11.glVertex2f(-1.0F, -1.0F);
            GL11.glTexCoord2f(1.0F, 0.0F);
            GL11.glVertex2f(1.0F, -1.0F);
            GL11.glTexCoord2f(1.0F, 1.0F);
            GL11.glVertex2f(1.0F, 1.0F);
            GL11.glTexCoord2f(0.0F, 1.0F);
            GL11.glVertex2f(-1.0F, 1.0F);
            GL11.glEnd();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            GLFW.glfwSwapBuffers(handle);
            GLFW.glfwMakeContextCurrent(mainHandle);
            shown++;
        } catch (Throwable e) {
            LOG.warn("Desktop overlay failed, closing it", e);
            disabled = true;
            try {
                GLFW.glfwMakeContextCurrent(mainHandle);
            } catch (Throwable ignored) {
                // nothing else to do
            }
            close();
        }
    }

    public void close() {
        try {
            if (handle != 0L) {
                GLFW.glfwDestroyWindow(handle);
            }
        } catch (Throwable ignored) {
            // already gone
        }
        handle = 0L;
        if (target != null) {
            try {
                target.destroyBuffers();
            } catch (Throwable ignored) {
                // already gone
            }
            target = null;
        }
        try {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        } catch (Throwable ignored) {
            // no window yet
        }
    }
}
