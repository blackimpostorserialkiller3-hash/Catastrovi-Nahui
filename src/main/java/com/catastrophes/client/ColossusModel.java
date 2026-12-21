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
    private final ModelPart core;
    private final ModelPart[] plates = new ModelPart[2];
    private final ModelPart[] shards = new ModelPart[SHARDS];
    private final ModelPart[] spikes = new ModelPart[SPIKES];
    private final ModelPart[] armRoots = new ModelPart[2];
    private final ModelPart[][] arms = new ModelPart[2][SEGMENTS];
    private final ModelPart[] legs = new ModelPart[2];
    private final ModelPart[] limbU = new ModelPart[2];
    private final ModelPart[] limbF = new ModelPart[2];

    public ColossusModel(ModelPart root) {
        this.root = root;
        this.torso = root.getChild("torso");
        this.head = root.getChild("head");
        this.jaw = head.getChild("jaw");
        this.orbit = root.getChild("orbit");
        this.core = torso.getChild("core");
        plates[0] = torso.getChild("plate_l");
        plates[1] = torso.getChild("plate_r");
        for (int i = 0; i < SHARDS; i++) {
            shards[i] = orbit.getChild("shard" + i);
        }
        for (int i = 0; i < SPIKES; i++) {
            spikes[i] = head.getChild("spike" + i);
        }
        for (int side = 0; side < 2; side++) {
            legs[side] = torso.getChild("leg" + side);
            limbU[side] = torso.getChild("armU" + side);
            limbF[side] = limbU[side].getChild("armF" + side);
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
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.0F, -7.0F, -3.0F, 12.0F, 14.0F, 6.0F),
                PartPose.offset(0.0F, 3.0F, 0.0F));
        torso.addOrReplaceChild("plate_l",
                CubeListBuilder.create().texOffs(40, 0).addBox(-3.0F, -2.0F, -3.5F, 6.0F, 4.0F, 7.0F),
                PartPose.offsetAndRotation(-8.0F, -6.5F, 0.0F, 0.0F, 0.0F, 0.3F));
        torso.addOrReplaceChild("plate_r",
                CubeListBuilder.create().texOffs(40, 0).addBox(-3.0F, -2.0F, -3.5F, 6.0F, 4.0F, 7.0F),
                PartPose.offsetAndRotation(8.0F, -6.5F, 0.0F, 0.0F, 0.0F, -0.3F));
        torso.addOrReplaceChild("core",
                CubeListBuilder.create().texOffs(76, 20).addBox(-2.0F, -2.5F, -1.0F, 4.0F, 5.0F, 2.0F)
                        .texOffs(88, 20).addBox(-1.0F, -1.5F, -2.0F, 2.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, -3.25F));
        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? -3.0F : 3.0F;
            torso.addOrReplaceChild("leg" + side,
                    CubeListBuilder.create().texOffs(64, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 14.0F, 5.0F),
                    PartPose.offset(x, 7.0F, 0.0F));
            float ax = side == 0 ? -8.5F : 8.5F;
            PartDefinition upper = torso.addOrReplaceChild("armU" + side,
                    CubeListBuilder.create().texOffs(88, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F),
                    PartPose.offset(ax, -5.0F, 0.0F));
            PartDefinition fore = upper.addOrReplaceChild("armF" + side,
                    CubeListBuilder.create().texOffs(88, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F),
                    PartPose.offset(0.0F, 8.0F, 0.0F));
            fore.addOrReplaceChild("hand" + side,
                    CubeListBuilder.create().texOffs(106, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                            .texOffs(106, 10).addBox(-2.0F, 4.0F, -2.0F, 1.0F, 5.0F, 1.0F)
                            .texOffs(106, 10).addBox(-0.5F, 4.0F, -2.0F, 1.0F, 5.0F, 1.0F)
                            .texOffs(106, 10).addBox(1.0F, 4.0F, -2.0F, 1.0F, 5.0F, 1.0F),
                    PartPose.offset(0.0F, 8.0F, 0.0F));
        }

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 20).addBox(-4.0F, -4.0F, -2.0F, 8.0F, 8.0F, 4.0F)
                        .texOffs(70, 20).addBox(-3.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 20).addBox(-1.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 20).addBox(1.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(70, 20).addBox(3.0F, 4.0F, -1.5F, 1.0F, 2.0F, 1.0F),
                PartPose.offset(0.0F, -10.0F, 0.0F));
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
                PartPose.offset(0.0F, 3.0F, 0.0F));
        for (int i = 0; i < SHARDS; i++) {
            float a = i * Mth.TWO_PI / SHARDS;
            orbit.addOrReplaceChild("shard" + i,
                    CubeListBuilder.create().texOffs(76, 20).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F),
                    PartPose.offsetAndRotation(Mth.cos(a) * 17.0F, Mth.sin(a * 2.3F) * 6.0F, Mth.sin(a) * 17.0F,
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
                            PartPose.offsetAndRotation(sign * -6.0F, 0.0F, 3.5F, 0.0F, 0.0F, sign * 1.9F));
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

        int animation = entity.getAnimation();
        float animationProgress = entity.getAnimationProgress(partial);
        float pulse = Mth.sin(animationProgress * Mth.PI);
        float phaseHeat = (entity.getBattlePhase() - 1) * 0.055F;
        int stage = entity.getBattleVisualStage();
        float rage = entity.getEvolutionRage() / 100.0F;
        int evolutionTier = entity.getEvolutionTier();
        int adaptation = entity.getAdaptationMode();
        float rageBeat = Mth.sin(ageInTicks * (0.22F + rage * 0.30F));
        float stageBeat = Mth.sin(ageInTicks * (stage == 8 ? 0.62F : 0.21F));
        float vocal = entity.getPuppetSingAmount(partial);
        int vocalLane = entity.getPuppetActionLane();
        float vocalBeat = Mth.sin(ageInTicks * 0.52F) * vocal;
        float bob = Mth.sin(ageInTicks * 0.08F);
        float torsoScale = Math.max(0.001F, 1.0F - t * 1.5F);
        torso.visible = torsoScale > 0.01F;
        torso.xScale = torsoScale;
        torso.yScale = torsoScale;
        torso.zScale = torsoScale;
        torso.y = 3.0F + bob * 0.5F;
        torso.yRot = Mth.sin(ageInTicks * 0.04F) * 0.08F + phaseHeat + rageBeat * rage * 0.065F;
        torso.xRot = -rage * (0.025F + evolutionTier * 0.012F);
        if (adaptation == RiftColossusEntity.ADAPT_CLOSE) torso.xRot -= 0.045F * rage;
        else if (adaptation == RiftColossusEntity.ADAPT_MOBILE) torso.yRot += rageBeat * 0.035F * rage;
        if (animation == RiftColossusEntity.ANIM_INTRO) {
            torso.y += (1.0F - animationProgress) * 8.0F;
            torso.xRot = -0.12F * (1.0F - animationProgress);
        } else if (animation == RiftColossusEntity.ANIM_SLAM) {
            torso.xRot = -0.22F * pulse;
        } else if (animation == RiftColossusEntity.ANIM_COLLAPSE) {
            torso.y += animationProgress * 5.0F;
            torso.xScale *= 1.0F - animationProgress * 0.22F;
            torso.yScale *= 1.0F - animationProgress * 0.32F;
            torso.zScale *= 1.0F - animationProgress * 0.22F;
        }
        switch (stage) {
            case 1 -> torso.yRot += stageBeat * 0.12F;
            case 3 -> torso.xRot -= 0.16F + Math.max(0.0F, stageBeat) * 0.035F;
            case 6 -> { torso.xRot += 0.10F; torso.y += 1.2F; }
            case 7 -> torso.xRot -= 0.12F + Math.max(0.0F, stageBeat) * 0.04F;
            case 8 -> torso.xRot += stageBeat * 0.055F;
            case 9 -> torso.xRot -= 0.18F + Math.abs(stageBeat) * 0.04F;
            default -> { }
        }
        switch (animation) {
            case RiftColossusEntity.ANIM_MIRROR -> torso.xRot += pulse * 0.22F;
            case RiftColossusEntity.ANIM_WORLD_FEAST -> torso.y += pulse * 2.0F;
            case RiftColossusEntity.ANIM_PURSUIT -> torso.xRot -= pulse * 0.34F;
            case RiftColossusEntity.ANIM_FACE_REVEAL -> torso.xRot -= pulse * 0.12F;
            case RiftColossusEntity.ANIM_SOUL_CALL -> torso.y -= pulse * 2.8F;
            case RiftColossusEntity.ANIM_REST -> torso.xRot += pulse * 0.08F;
            case RiftColossusEntity.ANIM_APOCALYPSE -> torso.xRot -= pulse * 0.28F;
            case RiftColossusEntity.ANIM_HEARTBEAT -> torso.yScale *= 1.0F + pulse * 0.16F;
            case RiftColossusEntity.ANIM_OBLIVION -> torso.xRot -= pulse * 0.4F;
            default -> { }
        }
        core.yRot = ageInTicks * (0.08F + phaseHeat * 0.8F);
        float corePulse = 1.0F + Mth.sin(ageInTicks * (0.18F + phaseHeat + rage * 0.22F))
                * (0.08F + phaseHeat) + rage * (0.07F + Math.max(0.0F, rageBeat) * 0.15F)
                + evolutionTier * 0.012F;
        if (animation == RiftColossusEntity.ANIM_RIFT_NOVA) {
            corePulse += pulse * 0.35F;
        }
        if (stage == 7) corePulse += 0.16F + Math.max(0.0F, stageBeat) * 0.12F;
        else if (stage == 8) corePulse += 0.20F + Math.abs(stageBeat) * 0.34F;
        else if (stage == 9) corePulse += 0.18F + Math.abs(stageBeat) * 0.26F;
        if (animation == RiftColossusEntity.ANIM_HEARTBEAT) corePulse += pulse * 0.72F;
        else if (animation == RiftColossusEntity.ANIM_OBLIVION) corePulse += pulse * 0.48F;
        core.xScale = core.yScale = core.zScale = corePulse;
        for (int side = 0; side < 2; side++) {
            plates[side].zRot = (side == 0 ? 1.0F : -1.0F) * (0.3F + Mth.sin(ageInTicks * 0.07F + side) * 0.035F);
            if (animation == RiftColossusEntity.ANIM_PHASE_SHIFT) {
                plates[side].zRot += (side == 0 ? 1.0F : -1.0F) * pulse * 0.32F;
            }
        }

        float swing = limbSwing * 0.55F;
        for (int side = 0; side < 2; side++) {
            float phase = side == 0 ? 0.0F : Mth.PI;
            legs[side].xRot = Mth.cos(swing + phase) * 1.1F * limbSwingAmount;
            limbU[side].xRot = -Mth.cos(swing + phase) * 0.9F * limbSwingAmount + Mth.sin(ageInTicks * 0.05F + side) * 0.04F;
            limbU[side].zRot = (side == 0 ? 1.0F : -1.0F) * (0.1F + Mth.sin(ageInTicks * 0.06F + side) * 0.03F);
            limbF[side].xRot = -0.25F - Math.abs(Mth.cos(swing + phase)) * 0.5F * limbSwingAmount;
        }

        float orbitScale = Math.max(0.001F, 1.0F - t * 2.0F);
        orbit.visible = orbitScale > 0.01F;
        orbit.xScale = orbitScale;
        orbit.yScale = orbitScale;
        orbit.zScale = orbitScale;
        orbit.y = torso.y;
        float orbitSpeed = stage == 2 ? 0.14F : (stage == 8 ? 0.16F : (stage == 9 ? 0.12F : 0.04F));
        orbitSpeed += rage * 0.045F + evolutionTier * 0.006F;
        orbit.yRot = ageInTicks * (orbitSpeed + phaseHeat * 0.9F);
        if (animation == RiftColossusEntity.ANIM_WORLD_FEAST || animation == RiftColossusEntity.ANIM_OBLIVION) orbit.yRot += pulse * 0.65F;
        for (int i = 0; i < SHARDS; i++) {
            float shardPhase = ageInTicks * (stage == 2 || stage == 8 ? 0.14F + phaseHeat : 0.055F + phaseHeat) + i * 1.047F;
            shards[i].xRot = Mth.sin(shardPhase) * 0.25F;
            shards[i].zRot = Mth.cos(shardPhase * 0.8F) * 0.25F;
            float shardBurst = animation == RiftColossusEntity.ANIM_WORLD_FEAST
                    ? pulse : (stage == 2 ? 0.12F + Math.max(0.0F, stageBeat) * 0.12F : 0.0F);
            if (animation == RiftColossusEntity.ANIM_PHASE_SHIFT || animation == RiftColossusEntity.ANIM_OBLIVION) {
                shardBurst = Math.max(shardBurst, pulse * 0.8F);
            }
            shards[i].xScale = shards[i].yScale = shards[i].zScale = 1.0F + shardBurst;
        }

        head.y = Mth.lerp(t, -10.0F, -5.0F) - bob * 0.9F;
        head.yRot = Mth.clamp(netHeadYaw, -75.0F, 75.0F) * Mth.DEG_TO_RAD * 0.6F;
        head.xRot = Mth.clamp(headPitch, -30.0F, 30.0F) * Mth.DEG_TO_RAD * 0.4F;
        head.zRot = Mth.sin(ageInTicks * 0.05F) * 0.08F;
        if (vocal > 0.0F) {
            head.xRot -= vocal * (0.08F + Math.abs(vocalBeat) * 0.18F);
            head.yRot += vocalLane == 0 ? -vocal * 0.22F : (vocalLane == 3 ? vocal * 0.22F : 0.0F);
        }
        if (animation == RiftColossusEntity.ANIM_ROAR) {
            head.xRot -= pulse * 0.35F;
        } else if (animation == RiftColossusEntity.ANIM_BEAM) {
            head.xRot -= 0.35F + pulse * 0.25F;
        } else if (animation == RiftColossusEntity.ANIM_SLAM) {
            head.xRot += pulse * 0.28F;
        } else if (animation == RiftColossusEntity.ANIM_COLLAPSE) {
            head.xRot += animationProgress * 0.9F;
        }
        switch (stage) {
            case 1 -> head.yRot += stageBeat * 0.22F;
            case 4 -> head.xRot -= 0.24F + Math.max(0.0F, stageBeat) * 0.07F;
            case 5 -> { head.xRot += 0.10F; head.yRot += stageBeat * 0.13F; }
            case 6 -> head.xRot += 0.28F;
            case 9 -> head.xRot -= 0.22F + Math.abs(stageBeat) * 0.09F;
            default -> { }
        }
        if (animation == RiftColossusEntity.ANIM_FACE_REVEAL) head.xRot -= pulse * 0.62F;
        else if (animation == RiftColossusEntity.ANIM_SOUL_CALL) head.xRot -= pulse * 0.24F;
        else if (animation == RiftColossusEntity.ANIM_OBLIVION) {
            head.xRot -= pulse * 0.78F;
            head.yRot += stageBeat * 0.18F;
        }
        float spikeLen = Mth.lerp(t, 0.6F, 1.0F);
        float spikeWidth = Mth.lerp(t, 0.8F, 1.0F);
        for (int i = 0; i < SPIKES; i++) {
            spikes[i].zRot = i * Mth.TWO_PI / SPIKES + Mth.sin(ageInTicks * 0.15F + i * 1.3F) * 0.05F;
            spikes[i].yScale = spikeLen;
            spikes[i].xScale = spikeWidth;
        }
        float open = entity.getJawAmount(partial);
        if (animation == RiftColossusEntity.ANIM_ROAR || animation == RiftColossusEntity.ANIM_BEAM
                || animation == RiftColossusEntity.ANIM_RIFT_NOVA || animation == RiftColossusEntity.ANIM_OBLIVION) {
            open = Math.max(open, pulse * 0.95F);
        }
        open = Math.max(open, vocal * (0.82F + 0.18F * Mth.sin(ageInTicks * 0.48F)));
        if (stage == 4 || stage == 9) open = Math.max(open, 0.28F + Math.max(0.0F, stageBeat) * 0.22F);
        else if (stage == 5) open = Math.max(open, 0.18F + Math.max(0.0F, stageBeat) * 0.08F);
        if (entity.getPuppetMood() == 0) open = Math.max(open, 0.38F);
        else if (entity.getPuppetMood() == 2) open = Math.min(open, 0.12F);
        if (animation == RiftColossusEntity.ANIM_FACE_REVEAL || animation == RiftColossusEntity.ANIM_SOUL_CALL) {
            open = Math.max(open, pulse * 0.92F);
        }
        jaw.y = 4.0F + open * 2.5F;
        jaw.xRot = open * Mth.lerp(t, 0.5F, 0.7F);

        float armScale = Mth.lerp(t, 0.7F, 0.32F);
        for (int side = 0; side < 2; side++) {
            float sign = side == 0 ? 1.0F : -1.0F;
            ModelPart rootPart = armRoots[side];
            rootPart.x = sign * -Mth.lerp(t, 6.0F, 9.0F);
            rootPart.y = Mth.lerp(t, torso.y - 4.0F, head.y + 1.0F);
            rootPart.z = Mth.lerp(t, 3.5F, 0.0F);
            rootPart.zRot = sign * Mth.lerp(t, 1.9F + Mth.sin(ageInTicks * 0.07F + side) * 0.12F, 0.22F);
            rootPart.xRot = Mth.sin(ageInTicks * 0.05F + side * 2.0F) * 0.1F
                    - rage * (0.035F + evolutionTier * 0.012F);
            if (adaptation == RiftColossusEntity.ADAPT_CLOSE) {
                rootPart.xRot -= rage * 0.035F;
            } else if (adaptation == RiftColossusEntity.ADAPT_MOBILE) {
                rootPart.zRot += sign * rageBeat * rage * 0.10F;
            }
            switch (stage) {
                case 1 -> rootPart.zRot -= sign * (0.20F + Math.max(0.0F, stageBeat) * 0.08F);
                case 2 -> { rootPart.zRot += sign * (0.25F + stageBeat * 0.08F); rootPart.xRot -= 0.18F; }
                case 3 -> { rootPart.zRot += sign * 0.18F; rootPart.xRot -= 0.42F; }
                case 5 -> rootPart.zRot += sign * (0.30F + stageBeat * 0.08F);
                case 6 -> rootPart.xRot += 0.18F;
                case 7 -> { rootPart.zRot -= sign * 0.34F; rootPart.xRot -= 0.28F; }
                case 8 -> rootPart.zRot += sign * (0.18F + Math.abs(stageBeat) * 0.16F);
                case 9 -> { rootPart.zRot -= sign * 0.52F; rootPart.xRot -= 0.20F; }
                default -> { }
            }
            if (vocal > 0.0F) {
                float reach = (0.30F + Math.abs(vocalBeat) * 0.44F) * vocal;
                if (vocalLane == 0) {
                    rootPart.zRot += (side == 0 ? -reach : reach * 0.35F);
                    rootPart.xRot -= reach * 0.42F;
                } else if (vocalLane == 3) {
                    rootPart.zRot += (side == 1 ? reach : -reach * 0.35F);
                    rootPart.xRot -= reach * 0.42F;
                } else if (vocalLane == 2) {
                    rootPart.xRot -= reach * (side == 0 ? 1.0F : 0.72F);
                    rootPart.zRot += sign * reach * 0.24F;
                } else if (vocalLane == 1) {
                    rootPart.xRot += reach * (side == 0 ? 0.75F : 1.0F);
                    rootPart.zRot += sign * reach * 0.18F;
                }
            }
            if (animation == RiftColossusEntity.ANIM_INTRO) {
                rootPart.zRot += sign * (1.0F - animationProgress) * 0.35F;
                rootPart.xRot -= (1.0F - animationProgress) * 0.5F;
            } else if (animation == RiftColossusEntity.ANIM_SLAM) {
                rootPart.xRot -= pulse * 0.85F;
                rootPart.zRot += sign * pulse * 0.18F;
            } else if (animation == RiftColossusEntity.ANIM_BEAM) {
                rootPart.xRot -= pulse * 0.55F;
            } else if (animation == RiftColossusEntity.ANIM_PHASE_SHIFT) {
                rootPart.zRot += sign * pulse * 0.4F;
            } else if (animation == RiftColossusEntity.ANIM_COLLAPSE) {
                rootPart.xRot += animationProgress * 0.75F;
            } else if (animation == RiftColossusEntity.ANIM_MIRROR) {
                rootPart.zRot -= sign * pulse * 0.48F; rootPart.xRot -= pulse * 0.22F;
            } else if (animation == RiftColossusEntity.ANIM_WORLD_FEAST) {
                rootPart.zRot -= sign * pulse * 0.62F; rootPart.xRot -= pulse * 0.38F;
            } else if (animation == RiftColossusEntity.ANIM_PURSUIT) {
                rootPart.xRot -= pulse * 0.66F; rootPart.zRot += sign * pulse * 0.18F;
            } else if (animation == RiftColossusEntity.ANIM_SOUL_CALL
                    || animation == RiftColossusEntity.ANIM_APOCALYPSE) {
                rootPart.zRot += sign * pulse * 0.48F; rootPart.xRot -= pulse * 0.32F;
            } else if (animation == RiftColossusEntity.ANIM_HEARTBEAT) {
                rootPart.zRot += sign * pulse * 0.24F;
            } else if (animation == RiftColossusEntity.ANIM_OBLIVION) {
                rootPart.zRot -= sign * pulse * 0.70F; rootPart.xRot -= pulse * 0.42F;
            }
            rootPart.xScale = armScale;
            rootPart.yScale = armScale;
            rootPart.zScale = armScale;
            for (int i = 1; i < SEGMENTS; i++) {
                ModelPart seg = arms[side][i];
                seg.zRot = sign * (Mth.sin(ageInTicks * 0.11F - i * 0.55F + side) * 0.2F + 0.12F);
                seg.xRot = Mth.cos(ageInTicks * 0.09F - i * 0.5F + side * 1.7F) * 0.16F;
                if (vocal > 0.0F) {
                    float wave = Mth.sin(ageInTicks * 0.45F - i * 0.62F + side * 0.8F) * vocal * 0.11F;
                    seg.xRot += wave;
                    seg.zRot += sign * vocal * (0.035F + Math.abs(vocalBeat) * 0.045F);
                }
                if (stage == 3 || stage == 5 || stage == 9) {
                    float waveSpeed = (stage == 3 ? 0.20F : 0.13F) + rage * 0.12F;
                    float waveAmp = (stage == 9 ? 0.22F : 0.14F) + rage * 0.08F;
                    seg.xRot += Mth.sin(ageInTicks * waveSpeed - i * 0.66F + side) * waveAmp;
                    seg.zRot += sign * Mth.cos(ageInTicks * waveSpeed - i * 0.52F) * waveAmp * 0.42F;
                }
                if (animation == RiftColossusEntity.ANIM_SLAM) {
                    seg.xRot -= pulse * (0.14F + i * 0.008F);
                } else if (animation == RiftColossusEntity.ANIM_COLLAPSE) {
                    seg.xRot += animationProgress * 0.08F;
                } else if (animation == RiftColossusEntity.ANIM_PURSUIT) {
                    seg.xRot -= pulse * (0.08F + i * 0.014F);
                } else if (animation == RiftColossusEntity.ANIM_SOUL_CALL
                        || animation == RiftColossusEntity.ANIM_OBLIVION) {
                    seg.zRot += sign * pulse * (0.045F + i * 0.006F);
                }
            }
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        root.render(poseStack, consumer, light, overlay, red, green, blue, alpha);
    }
}
