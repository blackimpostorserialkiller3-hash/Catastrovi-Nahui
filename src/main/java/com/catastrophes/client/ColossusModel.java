package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.RiftColossusEntity;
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

public class ColossusModel extends EntityModel<RiftColossusEntity> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(new ResourceLocation(CatastrophesMod.MODID, "rift_colossus"), "main");

    private static final int SEGMENTS = 9;
    private static final float SEGMENT_LENGTH = 4.5F;
    private static final int SPIKES = 5;
    private static final int SHARDS = 6;

    private final ModelPart root;
    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart orbit;
    private final ModelPart[] spikes = new ModelPart[SPIKES];
    private final ModelPart[] armRoots = new ModelPart[2];
    private final ModelPart[][] arms = new ModelPart[2][SEGMENTS];

    public ColossusModel(ModelPart root) {
        this.root = root;
        this.torso = root.getChild("torso");
        this.head = root.getChild("head");
        this.jaw = head.getChild("jaw");
        this.orbit = root.getChild("orbit");
        for (int i = 0; i < SPIKES; i++) {
            spikes[i] = head.getChild("spike" + i);
        }
        for (int side = 0; side < 2; side++) {
            ModelPart part = root.getChild("arm" + side + "_0");
            armRoots[side] = part;
            arms[side][0] = part;
            for (int i = 1; i < SEGMENTS; i++) {
                part = part.getChild("arm" + side + "_" + i);
                arms[side][i] = part;
            }
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition torso = root.addOrReplaceChild("torso",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.0F, -6.0F, -2.5F, 10.0F, 12.0F, 5.0F),
                PartPose.offset(0.0F, 11.0F, 0.0F));
        torso.addOrReplaceChild("plate_l",
                CubeListBuilder.create().texOffs(32, 0).addBox(-2.5F, -1.5F, -3.0F, 5.0F, 3.0F, 6.0F),
                PartPose.offsetAndRotation(-7.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.35F));
        torso.addOrReplaceChild("plate_r",
                CubeListBuilder.create().texOffs(32, 0).addBox(-2.5F, -1.5F, -3.0F, 5.0F, 3.0F, 6.0F),
                PartPose.offsetAndRotation(7.0F, -5.0F, 0.0F, 0.0F, 0.0F, -0.35F));

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 20).addBox(-4.0F, -4.0F, -2.0F, 8.0F, 8.0F, 4.0F)
                        .texOffs(70, 20).addBox(-3.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 20).addBox(-1.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 20).addBox(1.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 20).addBox(3.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F),
                PartPose.offset(0.0F, -5.0F, 0.0F));
        for (int i = 0; i < SPIKES; i++) {
            head.addOrReplaceChild("spike" + i,
                    CubeListBuilder.create().texOffs(26, 20).addBox(-2.5F, -12.0F, -1.5F, 5.0F, 12.0F, 3.0F),
                    PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, i * Mth.TWO_PI / SPIKES));
        }
        head.addOrReplaceChild("jaw",
                CubeListBuilder.create().texOffs(44, 20).addBox(-3.5F, 0.0F, -2.5F, 7.0F, 3.0F, 5.0F)
                        .texOffs(70, 24).addBox(-2.5F, -2.0F, -2.0F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 24).addBox(-0.5F, -2.0F, -2.0F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 24).addBox(1.5F, -2.0F, -2.0F, 1.0F, 2.0F, 1.0F),
                PartPose.offset(0.0F, 4.0F, -0.5F));

        PartDefinition orbit = root.addOrReplaceChild("orbit", CubeListBuilder.create(),
                PartPose.offset(0.0F, 11.0F, 0.0F));
        for (int i = 0; i < SHARDS; i++) {
            float a = i * Mth.TWO_PI / SHARDS;
            orbit.addOrReplaceChild("shard" + i,
                    CubeListBuilder.create().texOffs(76, 20).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F),
                    PartPose.offsetAndRotation(Mth.cos(a) * 13.0F, Mth.sin(a * 2.3F) * 5.0F, Mth.sin(a) * 13.0F,
                            a, a * 0.7F, a * 0.4F));
        }

        for (int side = 0; side < 2; side++) {
            float sign = side == 0 ? 1.0F : -1.0F;
            PartDefinition prev = null;
            for (int i = 0; i < SEGMENTS; i++) {
                float w = Math.max(1.6F, 4.4F - 0.32F * i);
                CubeListBuilder cube = CubeListBuilder.create().texOffs(0, 40)
                        .addBox(-w / 2.0F, 0.0F, -w / 2.0F, w, SEGMENT_LENGTH, w);
                if (i == 0) {
                    prev = root.addOrReplaceChild("arm" + side + "_0", cube,
                            PartPose.offsetAndRotation(sign * -6.0F, 7.0F, 0.0F, 0.0F, 0.0F, sign * 1.1F));
                } else {
                    prev = prev.addOrReplaceChild("arm" + side + "_" + i, cube,
                            PartPose.offset(0.0F, SEGMENT_LENGTH, 0.0F));
                }
            }
        }
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public void setupAnim(RiftColossusEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float partial = ageInTicks - entity.tickCount;
        float raw = entity.getFormT(partial);
        float t = raw * raw * (3.0F - 2.0F * raw);

        float bob = Mth.sin(ageInTicks * 0.08F);
        float torsoScale = Math.max(0.001F, 1.0F - t * 1.5F);
        torso.visible = torsoScale > 0.01F;
        torso.xScale = torsoScale;
        torso.yScale = torsoScale;
        torso.zScale = torsoScale;
        torso.y = 11.0F + bob * 0.8F;
        torso.yRot = Mth.sin(ageInTicks * 0.04F) * 0.12F;

        float orbitScale = Math.max(0.001F, 1.0F - t * 2.0F);
        orbit.visible = orbitScale > 0.01F;
        orbit.xScale = orbitScale;
        orbit.yScale = orbitScale;
        orbit.zScale = orbitScale;
        orbit.y = torso.y;
        orbit.yRot = ageInTicks * 0.04F;

        head.y = -5.0F - bob * 1.2F;
        head.yRot = Mth.clamp(netHeadYaw, -75.0F, 75.0F) * Mth.DEG_TO_RAD * 0.6F;
        head.xRot = Mth.clamp(headPitch, -30.0F, 30.0F) * Mth.DEG_TO_RAD * 0.4F;
        head.zRot = Mth.sin(ageInTicks * 0.05F) * 0.08F;
        for (int i = 0; i < SPIKES; i++) {
            spikes[i].zRot = i * Mth.TWO_PI / SPIKES + Mth.sin(ageInTicks * 0.15F + i * 1.3F) * 0.05F;
        }
        float open = entity.getJawAmount(partial);
        jaw.y = 4.0F + open * 2.5F;
        jaw.xRot = open * Mth.lerp(t, 0.5F, 0.7F);

        float armScale = Mth.lerp(t, 1.0F, 0.32F);
        for (int side = 0; side < 2; side++) {
            float sign = side == 0 ? 1.0F : -1.0F;
            ModelPart rootPart = armRoots[side];
            rootPart.x = sign * -Mth.lerp(t, 6.0F, 9.0F);
            rootPart.y = Mth.lerp(t, torso.y - 4.0F, head.y + 1.0F);
            rootPart.zRot = sign * Mth.lerp(t, 1.1F + Mth.sin(ageInTicks * 0.07F + side) * 0.12F, 0.22F);
            rootPart.xRot = Mth.sin(ageInTicks * 0.05F + side * 2.0F) * 0.1F;
            rootPart.xScale = armScale;
            rootPart.yScale = armScale;
            rootPart.zScale = armScale;
            for (int i = 1; i < SEGMENTS; i++) {
                ModelPart seg = arms[side][i];
                seg.zRot = sign * (Mth.sin(ageInTicks * 0.11F - i * 0.55F + side) * 0.2F + 0.12F);
                seg.xRot = Mth.cos(ageInTicks * 0.09F - i * 0.5F + side * 1.7F) * 0.16F;
            }
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        root.render(poseStack, consumer, light, overlay, red, green, blue, alpha);
    }
}
