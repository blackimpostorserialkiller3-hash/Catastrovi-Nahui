package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.RiftAnchorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class AnchorModel extends EntityModel<RiftAnchorEntity> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(new ResourceLocation(CatastrophesMod.MODID, "rift_anchor"), "main");

    private final ModelPart root;
    private final ModelPart core;
    private final ModelPart ring;

    public AnchorModel(ModelPart root) {
        this.root = root;
        this.core = root.getChild("core");
        this.ring = root.getChild("ring");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("core", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -5.0F, -3.0F, 6.0F, 10.0F, 6.0F),
                PartPose.offset(0.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("ring", CubeListBuilder.create().texOffs(0, 16).addBox(-5.0F, -1.0F, -5.0F, 10.0F, 2.0F, 10.0F),
                PartPose.offset(0.0F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void setupAnim(RiftAnchorEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        core.yRot = ageInTicks * 0.05F;
        core.xRot = Mth.sin(ageInTicks * 0.04F) * 0.25F;
        core.y = 12.0F + Mth.sin(ageInTicks * 0.07F) * 1.5F;
        ring.yRot = -ageInTicks * 0.08F;
        ring.zRot = Mth.sin(ageInTicks * 0.05F) * 0.35F;
        ring.y = core.y;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        root.render(poseStack, consumer, light, overlay, red, green, blue, alpha);
    }
}
