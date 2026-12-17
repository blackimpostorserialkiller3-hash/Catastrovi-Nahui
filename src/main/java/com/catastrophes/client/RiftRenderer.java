package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class RiftRenderer<T extends Entity> extends EntityRenderer<T> {
    public interface SizeFn<E> {
        float size(E entity, float partialTick);
    }

    private static final ResourceLocation CORE =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_core.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_glow.png");

    private final SizeFn<T> sizeFn;
    private final float heightFactor;

    public RiftRenderer(EntityRendererProvider.Context context, SizeFn<T> sizeFn, float heightFactor) {
        super(context);
        this.sizeFn = sizeFn;
        this.heightFactor = heightFactor;
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return CORE;
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float size = sizeFn.size(entity, partialTick);
        if (size <= 0.02F) {
            return;
        }
        float time = entity.tickCount + partialTick;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * heightFactor, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(-camera.getYRot()));

        float flicker = 1.0F + Mth.sin(time * 0.9F) * 0.02F;
        quad(buffer.getBuffer(RenderType.entityCutoutNoCull(CORE)), poseStack, size * flicker, 255, false);

        poseStack.translate(0.0D, 0.0D, -0.05D);
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.05F) * 4.0F));
        int alpha = (int) (190.0F + 60.0F * Mth.sin(time * 0.35F));
        VertexConsumer glow = buffer.getBuffer(RenderType.eyes(GLOW));
        quad(glow, poseStack, size, alpha, true);
        quad(glow, poseStack, size * 1.3F, alpha / 3, true);

        poseStack.popPose();
    }

    private static void quad(VertexConsumer consumer, PoseStack poseStack, float h, int alpha, boolean bothSides) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        vertex(consumer, matrix, normal, -h, -h, 0.0F, 0.0F, 1.0F, alpha);
        vertex(consumer, matrix, normal, h, -h, 0.0F, 1.0F, 1.0F, alpha);
        vertex(consumer, matrix, normal, h, h, 0.0F, 1.0F, 0.0F, alpha);
        vertex(consumer, matrix, normal, -h, h, 0.0F, 0.0F, 0.0F, alpha);
        if (bothSides) {
            vertex(consumer, matrix, normal, -h, h, 0.0F, 0.0F, 0.0F, alpha);
            vertex(consumer, matrix, normal, h, h, 0.0F, 1.0F, 0.0F, alpha);
            vertex(consumer, matrix, normal, h, -h, 0.0F, 1.0F, 1.0F, alpha);
            vertex(consumer, matrix, normal, -h, -h, 0.0F, 0.0F, 1.0F, alpha);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                               float x, float y, float z, float u, float v, int alpha) {
        consumer.vertex(matrix, x, y, z)
                .color(255, 255, 255, Mth.clamp(alpha, 0, 255))
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, 0.0F, 0.0F, 1.0F)
                .endVertex();
    }
}
