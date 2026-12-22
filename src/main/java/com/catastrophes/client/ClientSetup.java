package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.SmallRiftEntity;
import com.catastrophes.registry.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = CatastrophesMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        GhostFlightController.registerKeys(event);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BLACK_HOLE.get(), BlackHoleRenderer::new);
        event.registerEntityRenderer(ModEntities.FLYING_BLOCK.get(), FlyingBlockRenderer::new);
        event.registerEntityRenderer(ModEntities.SMALL_RIFT.get(),
                ctx -> new RiftRenderer<SmallRiftEntity>(ctx, SmallRiftEntity::getRenderSize, 0.5F));
        event.registerEntityRenderer(ModEntities.GIANT_RIFT.get(),
                ctx -> new RiftRenderer<GiantRiftEntity>(ctx, GiantRiftEntity::getRenderSize, 0.0F));
        event.registerEntityRenderer(ModEntities.COLOSSUS.get(), ColossusRenderer::new);
        event.registerEntityRenderer(ModEntities.VISITOR.get(), VisitorRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_DOUBLE.get(), ShadowDoubleRenderer::new);
        event.registerEntityRenderer(ModEntities.RIFT_ANCHOR.get(), AnchorRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ColossusModel.LAYER, ColossusModel::createBodyLayer);
        event.registerLayerDefinition(AnchorModel.LAYER, AnchorModel::createBodyLayer);
    }
}
