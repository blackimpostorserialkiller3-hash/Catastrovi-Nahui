package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.VisitorEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class VisitorRenderer extends HumanoidMobRenderer<VisitorEntity, PlayerModel<VisitorEntity>> {
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[VisitorEntity.VARIANTS];

    static {
        for (int i = 0; i < TEXTURES.length; i++) {
            TEXTURES[i] = new ResourceLocation(CatastrophesMod.MODID, "textures/entity/visitor_" + i + ".png");
        }
    }

    public VisitorRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(VisitorEntity entity) {
        return TEXTURES[Math.floorMod(entity.getVariant(), TEXTURES.length)];
    }
}
