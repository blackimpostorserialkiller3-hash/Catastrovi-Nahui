package com.catastrophes.net;

import com.catastrophes.CatastrophesMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String VERSION = "3";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CatastrophesMod.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private ModNetwork() {
    }

    public static void init() {
        int id = 0;
        CHANNEL.registerMessage(id++, Packets.Music.class, Packets.Music::encode, Packets.Music::decode, Packets.Music::handle);
        CHANNEL.registerMessage(id++, Packets.Fx.class, Packets.Fx::encode, Packets.Fx::decode, Packets.Fx::handle);
        CHANNEL.registerMessage(id++, Packets.Dialogue.class, Packets.Dialogue::encode, Packets.Dialogue::decode, Packets.Dialogue::handle);
        CHANNEL.registerMessage(id++, Packets.FnfStart.class, Packets.FnfStart::encode, Packets.FnfStart::decode, Packets.FnfStart::handle);
        CHANNEL.registerMessage(id++, Packets.FnfResult.class, Packets.FnfResult::encode, Packets.FnfResult::decode, Packets.FnfResult::handle);
        CHANNEL.registerMessage(id++, Packets.Cinematic.class, Packets.Cinematic::encode, Packets.Cinematic::decode, Packets.Cinematic::handle);
        CHANNEL.registerMessage(id++, Packets.Choice.class, Packets.Choice::encode, Packets.Choice::decode, Packets.Choice::handle);
        CHANNEL.registerMessage(id++, Packets.ChoiceResult.class, Packets.ChoiceResult::encode, Packets.ChoiceResult::decode, Packets.ChoiceResult::handle);
        CHANNEL.registerMessage(id++, Packets.Cine.class, Packets.Cine::encode, Packets.Cine::decode, Packets.Cine::handle);
    }

    public static void send(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }
}
