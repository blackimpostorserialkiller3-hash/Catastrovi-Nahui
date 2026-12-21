package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.RiftAnchorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

public class AnchorRenderer extends MobRenderer<RiftAnchorEntity, AnchorModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_anchor.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_anchor_glow.png");

    public AnchorRenderer(EntityRendererProvider.Context context) {
        super(context, new AnchorModel(context.bakeLayer(AnchorModel.LAYER)), 0.0F);
        this.addLayer(new EyesLayer<RiftAnchorEntity, AnchorModel>(this) {
            @Override
            public RenderType renderType() {
                return RenderType.eyes(GLOW);
            }
        });
    }

    @Override
    protected void scale(RiftAnchorEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(2.4F, 2.4F, 2.4F);
    }

    @Override
    protected float getFlipDegrees(RiftAnchorEntity entity) {
        return 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(RiftAnchorEntity entity) {
        return TEXTURE;
    }
}
