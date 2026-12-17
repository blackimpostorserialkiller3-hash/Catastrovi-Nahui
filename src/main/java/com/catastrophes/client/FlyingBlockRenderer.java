package com.catastrophes.client;

import com.catastrophes.entity.FlyingBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public class FlyingBlockRenderer extends EntityRenderer<FlyingBlockEntity> {
    public FlyingBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(FlyingBlockEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    @Override
    public void render(FlyingBlockEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        BlockState state = entity.getBlockState();
        if (state.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        poseStack.pushPose();
        if (entity.isLifting()) {
            poseStack.translate(-0.5D, 0.0D, -0.5D);
        } else {
            float t = entity.tickCount + partialTick;
            float spin = (entity.getId() % 2 == 0 ? 12.0F : -9.0F) * t;
            poseStack.translate(0.0D, 0.5D, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            poseStack.mulPose(Axis.XP.rotationDegrees(spin * 0.6F));
            poseStack.translate(-0.5D, -0.5D, -0.5D);
        }
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}
