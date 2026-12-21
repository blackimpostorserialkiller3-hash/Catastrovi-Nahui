package com.catastrophes.client;

import com.catastrophes.entity.ShadowDoubleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

public class ShadowDoubleRenderer extends HumanoidMobRenderer<ShadowDoubleEntity, PlayerModel<ShadowDoubleEntity>> {
    private final PlayerModel<ShadowDoubleEntity> wide;
    private final PlayerModel<ShadowDoubleEntity> slim;

    public ShadowDoubleRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.wide = this.model;
        this.slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
        this.addLayer(new ShadeLayer(this));
    }

    private static PlayerInfo info(ShadowDoubleEntity entity) {
        Optional<UUID> owner = entity.getOwnerId();
        if (owner.isEmpty() || Minecraft.getInstance().getConnection() == null) {
            return null;
        }
        return Minecraft.getInstance().getConnection().getPlayerInfo(owner.get());
    }

    @Override
    public void render(ShadowDoubleEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
        PlayerInfo info = info(entity);
        this.model = info != null && "slim".equals(info.getModelName()) ? slim : wide;
        super.render(entity, yaw, partial, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowDoubleEntity entity) {
        PlayerInfo info = info(entity);
        if (info != null) {
            return info.getSkinLocation();
        }
        return DefaultPlayerSkin.getDefaultSkin(entity.getOwnerId().orElse(entity.getUUID()));
    }

    /** Paints the copied skin over with a dark translucent layer so the copy reads as a shadow. */
    private static class ShadeLayer extends RenderLayer<ShadowDoubleEntity, PlayerModel<ShadowDoubleEntity>> {
        ShadeLayer(ShadowDoubleRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffer, int light, ShadowDoubleEntity entity, float limbSwing,
                           float limbSwingAmount, float partial, float age, float netHeadYaw, float headPitch) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(this.getTextureLocation(entity)));
            this.getParentModel().renderToBuffer(pose, vc, 15728880, OverlayTexture.NO_OVERLAY, 0.08F, 0.0F, 0.16F, 0.88F);
        }
    }
}
