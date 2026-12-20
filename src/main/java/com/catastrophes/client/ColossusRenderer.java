package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.RiftColossusEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class ColossusRenderer extends MobRenderer<RiftColossusEntity, ColossusModel> {
    private static final float SCALE_BODY = 4.7F;
    private static final float SCALE_FACE = 34.0F;
    private static final float HEAD_ROW = 29.0F;
    private static final float HEAD_HEIGHT = 8.5F;
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_colossus.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_colossus_glow.png");

    public ColossusRenderer(EntityRendererProvider.Context context) {
        super(context, new ColossusModel(context.bakeLayer(ColossusModel.LAYER)), 1.5F);
        this.addLayer(new EyesLayer<RiftColossusEntity, ColossusModel>(this) {
            @Override
            public RenderType renderType() {
                return RenderType.eyes(GLOW);
            }
        });
    }

    @Override
    protected void scale(RiftColossusEntity entity, PoseStack poseStack, float partialTick) {
        float raw = entity.getFormT(partialTick);
        float t = raw * raw * (3.0F - 2.0F * raw);
        float scale = Mth.lerp(t, SCALE_BODY, SCALE_FACE);
        float shift = HEAD_HEIGHT - HEAD_ROW * scale / 16.0F;
        this.shadowRadius = Mth.lerp(t, 1.5F, 0.0F);
        poseStack.translate(0.0F, -shift, 0.0F);
        poseStack.scale(scale, scale, scale);
    }

    @Override
    protected float getFlipDegrees(RiftColossusEntity entity) {
        return 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(RiftColossusEntity entity) {
        return TEXTURE;
    }
}
