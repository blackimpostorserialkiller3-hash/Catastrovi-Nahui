package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.BlackHoleEntity;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class BlackHoleRenderer extends EntityRenderer<BlackHoleEntity> {
    private static final ResourceLocation CORE =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/black_hole_core.png");
    private static final ResourceLocation DISK =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/accretion_disk.png");
    private static final int SEGMENTS = 56;

    public BlackHoleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(BlackHoleEntity entity) {
        return CORE;
    }

    @Override
    public boolean shouldRender(BlackHoleEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(BlackHoleEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float size = entity.getRenderSize(partialTick);
        float time = entity.tickCount + partialTick;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);

        poseStack.pushPose();
        drawSphere(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(CORE)), size);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(74.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.5F));
        drawDisk(poseStack, buffer.getBuffer(RenderType.eyes(DISK)), size * 1.12F, size * 3.6F, 255);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-camera.getYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(-time * 1.6F));
        drawDisk(poseStack, buffer.getBuffer(RenderType.eyes(DISK)), size * 1.04F, size * 1.7F, 150);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void drawSphere(PoseStack poseStack, VertexConsumer consumer, float radius) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        int lat = 14;
        int lon = 24;
        for (int i = 0; i < lat; i++) {
            double a0 = Math.PI * i / lat - Math.PI / 2.0D;
            double a1 = Math.PI * (i + 1) / lat - Math.PI / 2.0D;
            float y0 = (float) Math.sin(a0);
            float y1 = (float) Math.sin(a1);
            float c0 = (float) Math.cos(a0);
            float c1 = (float) Math.cos(a1);
            for (int j = 0; j < lon; j++) {
                double b0 = Math.PI * 2.0D * j / lon;
                double b1 = Math.PI * 2.0D * (j + 1) / lon;
                float x00 = (float) Math.cos(b0) * c0;
                float z00 = (float) Math.sin(b0) * c0;
                float x01 = (float) Math.cos(b1) * c0;
                float z01 = (float) Math.sin(b1) * c0;
                float x10 = (float) Math.cos(b0) * c1;
                float z10 = (float) Math.sin(b0) * c1;
                float x11 = (float) Math.cos(b1) * c1;
                float z11 = (float) Math.sin(b1) * c1;
                vertex(consumer, matrix, normal, x00 * radius, y0 * radius, z00 * radius, 0.5F, 0.5F, 255, x00, y0, z00);
                vertex(consumer, matrix, normal, x01 * radius, y0 * radius, z01 * radius, 0.5F, 0.5F, 255, x01, y0, z01);
                vertex(consumer, matrix, normal, x11 * radius, y1 * radius, z11 * radius, 0.5F, 0.5F, 255, x11, y1, z11);
                vertex(consumer, matrix, normal, x10 * radius, y1 * radius, z10 * radius, 0.5F, 0.5F, 255, x10, y1, z10);
            }
        }
    }

    private static void drawDisk(PoseStack poseStack, VertexConsumer consumer, float inner, float outer, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2.0D * i / SEGMENTS;
            double a1 = Math.PI * 2.0D * (i + 1) / SEGMENTS;
            float cx0 = (float) Math.cos(a0);
            float cz0 = (float) Math.sin(a0);
            float cx1 = (float) Math.cos(a1);
            float cz1 = (float) Math.sin(a1);
            float v0 = (float) i / SEGMENTS;
            float v1 = (float) (i + 1) / SEGMENTS;
            vertex(consumer, matrix, normal, cx0 * inner, 0.0F, cz0 * inner, 0.0F, v0, alpha, 0.0F, 1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx0 * outer, 0.0F, cz0 * outer, 1.0F, v0, alpha, 0.0F, 1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx1 * outer, 0.0F, cz1 * outer, 1.0F, v1, alpha, 0.0F, 1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx1 * inner, 0.0F, cz1 * inner, 0.0F, v1, alpha, 0.0F, 1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx1 * inner, 0.0F, cz1 * inner, 0.0F, v1, alpha, 0.0F, -1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx1 * outer, 0.0F, cz1 * outer, 1.0F, v1, alpha, 0.0F, -1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx0 * outer, 0.0F, cz0 * outer, 1.0F, v0, alpha, 0.0F, -1.0F, 0.0F);
            vertex(consumer, matrix, normal, cx0 * inner, 0.0F, cz0 * inner, 0.0F, v0, alpha, 0.0F, -1.0F, 0.0F);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                               float x, float y, float z, float u, float v, int alpha,
                               float nx, float ny, float nz) {
        consumer.vertex(matrix, x, y, z)
                .color(255, 255, 255, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, nx, ny, nz)
                .endVertex();
    }
}
