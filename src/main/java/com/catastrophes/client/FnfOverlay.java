package com.catastrophes.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.FloatBuffer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * Experimental desktop window for the Colossus.
 *
 * The overlay owns a second OpenGL 3.2 core context that shares textures with Minecraft.
 * LWJGL capabilities are switched together with the native context and the Minecraft
 * context is restored in every exit path. The desktop window only composites the
 * already-rendered texture; all Minecraft entity rendering stays in the main context.
 */
public final class FnfOverlay {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int PX_W = 640;
    private static final int PX_H = 720;
    private static boolean disabled;

    private static final String VERTEX_SHADER = """
            #version 150
            in vec2 Position;
            in vec2 UV;
            out vec2 texCoord;
            void main() {
                gl_Position = vec4(Position, 0.0, 1.0);
                texCoord = UV;
            }
            """;

    private static final String FRAGMENT_SHADER = """
            #version 150
            uniform sampler2D Source;
            in vec2 texCoord;
            out vec4 fragColor;
            void main() {
                fragColor = texture(Source, texCoord);
            }
            """;

    private long handle;
    private TextureTarget target;
    private long mainHandle;
    private GLCapabilities mainCaps;
    private GLCapabilities overlayCaps;
    private int shaderProgram;
    private int vertexArray;
    private int vertexBuffer;
    private int sourceUniform = -1;
    private int startY;
    private int endY;
    private int px;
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
        return handle != 0L && target != null;
    }

    public boolean open() {
        if (!supported()) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        try {
            Window win = mc.getWindow();
            mainHandle = win.getWindow();
            mainCaps = GL.getCapabilities();
            units = (float) Math.max(1.0D, win.getGuiScale());

            // Minecraft 1.20.1 creates a 3.2 core context. The shared context must
            // use the same API, version, profile and forward-compatibility mode for reliable resource sharing.
            GLFW.glfwDefaultWindowHints();
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_DEBUG_CONTEXT, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_TRANSPARENT_FRAMEBUFFER, GLFW.GLFW_TRUE);
            GLFW.glfwWindowHint(GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FLOATING, GLFW.GLFW_TRUE);
            GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_MOUSE_PASSTHROUGH, GLFW.GLFW_TRUE);

            try {
                handle = GLFW.glfwCreateWindow(PX_W, PX_H, "Catastrophes - Colossus", 0L, mainHandle);
            } finally {
                GLFW.glfwDefaultWindowHints();
            }
            if (handle == 0L) {
                throw new IllegalStateException("GLFW could not create the shared desktop window");
            }

            // Capabilities are thread-local in LWJGL. A native context switch without
            // switching these too can send GL calls through the wrong function table.
            GLFW.glfwMakeContextCurrent(handle);
            try {
                overlayCaps = GL.createCapabilities();
                createCompositor();
                GLFW.glfwSwapInterval(0);
            } finally {
                makeMainCurrent();
            }

            GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_MOUSE_PASSTHROUGH, GLFW.GLFW_TRUE);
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

            // TextureTarget (including its framebuffer) belongs to Minecraft's context.
            makeMainCurrent();
            target = new TextureTarget(PX_W, PX_H, true, Minecraft.ON_OSX);
            target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);

            GLFW.glfwShowWindow(handle);
            GLFW.glfwFocusWindow(mainHandle);
            LOG.info("FNF desktop overlay opened with a shared OpenGL 3.2 core context");
            return true;
        } catch (Throwable e) {
            LOG.warn("Desktop overlay could not be initialized; the Colossus will stay inside the game window", e);
            disabled = true;
            close();
            return false;
        }
    }

    private void createCompositor() {
        int vertexShader = compileShader(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragmentShader = compileShader(GL20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        try {
            shaderProgram = GL20.glCreateProgram();
            GL20.glAttachShader(shaderProgram, vertexShader);
            GL20.glAttachShader(shaderProgram, fragmentShader);
            GL20.glBindAttribLocation(shaderProgram, 0, "Position");
            GL20.glBindAttribLocation(shaderProgram, 1, "UV");
            GL20.glLinkProgram(shaderProgram);
            if (GL20.glGetProgrami(shaderProgram, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("Overlay shader link failed: " + GL20.glGetProgramInfoLog(shaderProgram));
            }
            sourceUniform = GL20.glGetUniformLocation(shaderProgram, "Source");
            if (sourceUniform < 0) {
                throw new IllegalStateException("Overlay shader is missing the Source texture uniform");
            }

            // Two triangles, with UVs arranged to preserve the framebuffer orientation.
            float[] vertices = {
                    -1.0F, -1.0F, 0.0F, 0.0F,
                     1.0F, -1.0F, 1.0F, 0.0F,
                     1.0F,  1.0F, 1.0F, 1.0F,
                    -1.0F, -1.0F, 0.0F, 0.0F,
                     1.0F,  1.0F, 1.0F, 1.0F,
                    -1.0F,  1.0F, 0.0F, 1.0F
            };
            FloatBuffer data = BufferUtils.createFloatBuffer(vertices.length);
            data.put(vertices).flip();

            vertexArray = GL30.glGenVertexArrays();
            vertexBuffer = GL15.glGenBuffers();
            GL30.glBindVertexArray(vertexArray);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL30.glBindVertexArray(0);
        } finally {
            GL20.glDeleteShader(vertexShader);
            GL20.glDeleteShader(fragmentShader);
        }
    }

    private int compileShader(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader);
            GL20.glDeleteShader(shader);
            throw new IllegalStateException("Overlay shader compilation failed: " + log);
        }
        return shader;
    }

    /** Draws one frame. rise goes from 0 (below the game window) to 1 (standing). */
    public void frame(Consumer<GuiGraphics> painter, float rise) {
        if (!isOpen()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        try {
            // Render the 3D entity into a texture on Minecraft's main context.
            Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
            VertexSorting oldSorting = RenderSystem.getVertexSorting();
            PoseStack modelView = RenderSystem.getModelViewStack();
            boolean pushed = false;
            try {
                target.clear(Minecraft.ON_OSX);
                target.bindWrite(true);
                RenderSystem.setProjectionMatrix(
                        new Matrix4f().setOrtho(0.0F, unitsW(), unitsH(), 0.0F, 1000.0F, 21000.0F),
                        VertexSorting.ORTHOGRAPHIC_Z);
                modelView.pushPose();
                pushed = true;
                modelView.setIdentity();
                modelView.translate(0.0F, 0.0F, -11000.0F);
                RenderSystem.applyModelViewMatrix();

                GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
                painter.accept(graphics);
                graphics.flush();
            } finally {
                if (pushed) {
                    modelView.popPose();
                    RenderSystem.applyModelViewMatrix();
                }
                RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
                mc.getMainRenderTarget().bindWrite(true);
            }

            // Composite the Minecraft texture in the second context using core-profile shaders.
            GLFW.glfwMakeContextCurrent(handle);
            GL.setCapabilities(overlayCaps);
            drawTexture(target.getColorTextureId());
            GLFW.glfwSwapBuffers(handle);
        } catch (Throwable e) {
            LOG.warn("FNF desktop overlay failed; disabling it and falling back to the in-game Colossus", e);
            disabled = true;
            close();
        } finally {
            // This is deliberately unconditional: the rest of Minecraft must never render
            // while LWJGL still points at the desktop window's context.
            makeMainCurrent();
            try {
                mc.getMainRenderTarget().bindWrite(true);
            } catch (Throwable ignored) {
                // The game may already be shutting down.
            }
        }
    }

    private void drawTexture(int textureId) {
        if (!GL11.glIsTexture(textureId)) {
            throw new IllegalStateException("The Minecraft render texture is not shared with the desktop context");
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glViewport(0, 0, PX_W, PX_H);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

        GL20.glUseProgram(shaderProgram);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        GL20.glUniform1i(sourceUniform, 0);
        GL30.glBindVertexArray(vertexArray);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL20.glUseProgram(0);
    }

    private void makeMainCurrent() {
        if (mainHandle != 0L) {
            GLFW.glfwMakeContextCurrent(mainHandle);
            if (mainCaps != null) {
                GL.setCapabilities(mainCaps);
            }
        }
    }

    public void close() {
        // Delete context-local objects while their owning context is current.
        try {
            if (handle != 0L && overlayCaps != null) {
                GLFW.glfwMakeContextCurrent(handle);
                GL.setCapabilities(overlayCaps);
                if (vertexBuffer != 0) {
                    GL15.glDeleteBuffers(vertexBuffer);
                }
                if (vertexArray != 0) {
                    GL30.glDeleteVertexArrays(vertexArray);
                }
                if (shaderProgram != 0) {
                    GL20.glDeleteProgram(shaderProgram);
                }
            }
        } catch (Throwable ignored) {
            // Context may already be lost during shutdown.
        } finally {
            makeMainCurrent();
        }

        if (handle != 0L) {
            try {
                GLFW.glfwDestroyWindow(handle);
            } catch (Throwable ignored) {
                // Window may already have been destroyed.
            }
        }
        handle = 0L;
        vertexBuffer = 0;
        vertexArray = 0;
        shaderProgram = 0;
        sourceUniform = -1;
        overlayCaps = null;

        if (target != null) {
            try {
                makeMainCurrent();
                target.destroyBuffers();
            } catch (Throwable ignored) {
                // Main render target may already be unavailable during shutdown.
            }
            target = null;
        }
        try {
            makeMainCurrent();
            if (Minecraft.getInstance().getMainRenderTarget() != null) {
                Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            }
        } catch (Throwable ignored) {
            // No window/context remains.
        }
    }
}
