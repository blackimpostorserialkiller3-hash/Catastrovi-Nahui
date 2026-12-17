package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.RiftColossusEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class ColossusRenderer extends HumanoidMobRenderer<RiftColossusEntity, HumanoidModel<RiftColossusEntity>> {
    private static final float SCALE = 4.6F;
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(CatastrophesMod.MODID, "textures/entity/rift_colossus.png");

    public ColossusRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5F * SCALE);
    }

    @Override
    protected void scale(RiftColossusEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(SCALE, SCALE, SCALE);
    }

    @Override
    public ResourceLocation getTextureLocation(RiftColossusEntity entity) {
        return TEXTURE;
    }
}
