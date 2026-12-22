package com.catastrophes.net;

import com.catastrophes.battle.BattleManager;
import com.catastrophes.client.ClientHooks;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public final class Packets {
    private Packets() {
    }

    /** mode 0 = play now, 1 = play after the current loop pass, 2 = advance inside the current track, 3 = stop. */
    public static class Music {
        public final String track;
        public final int mode;

        public Music(String track, int mode) {
            this.track = track;
            this.mode = mode;
        }

        public static void encode(Music m, FriendlyByteBuf buf) {
            buf.writeUtf(m.track);
            buf.writeVarInt(m.mode);
        }

        public static Music decode(FriendlyByteBuf buf) {
            return new Music(buf.readUtf(), buf.readVarInt());
        }

        public static void handle(Music m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.music(m.track, m.mode)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Screen effects: flash, black, ghost_on, ghost_off, shake, white_hold. */
    public static class Fx {
        public final String kind;
        public final int ticks;
        public final float strength;

        public Fx(String kind, int ticks, float strength) {
            this.kind = kind;
            this.ticks = ticks;
            this.strength = strength;
        }

        public static void encode(Fx m, FriendlyByteBuf buf) {
            buf.writeUtf(m.kind);
            buf.writeVarInt(m.ticks);
            buf.writeFloat(m.strength);
        }

        public static Fx decode(FriendlyByteBuf buf) {
            return new Fx(buf.readUtf(), buf.readVarInt(), buf.readFloat());
        }

        public static void handle(Fx m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.fx(m.kind, m.ticks, m.strength)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Dialogue {
        public final String speaker;
        public final String text;
        public final int ticks;
        
        public Dialogue(String speaker, String text, int ticks) {
            this.speaker = speaker;
            this.text = text;
            this.ticks = ticks;
            }

        public static void encode(Dialogue m, FriendlyByteBuf buf) {
            buf.writeUtf(m.speaker);
            buf.writeUtf(m.text, 1024);
            buf.writeVarInt(m.ticks);
        }

        public static Dialogue decode(FriendlyByteBuf buf) {
            return new Dialogue(buf.readUtf(), buf.readUtf(1024), buf.readVarInt());
        }

        public static void handle(Dialogue m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientHooks.dialogue(m.speaker, m.text, m.ticks)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class FnfStart {
        public final boolean overlay;

        public FnfStart(boolean overlay) {
            this.overlay = overlay;
        }

        public static void encode(FnfStart m, FriendlyByteBuf buf) {
            buf.writeBoolean(m.overlay);
        }

        public static FnfStart decode(FriendlyByteBuf buf) {
            return new FnfStart(buf.readBoolean());
        }

        public static void handle(FnfStart m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.openFnf(m.overlay)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Cinematic {
        public final String title;
        public final String subtitle;
        public final int ticks;
        public final int accent;

        public Cinematic(String title, String subtitle, int ticks, int accent) {
            this.title = title;
            this.subtitle = subtitle;
            this.ticks = ticks;
            this.accent = accent;
        }

        public static void encode(Cinematic m, FriendlyByteBuf buf) {
            buf.writeUtf(m.title, 128);
            buf.writeUtf(m.subtitle, 256);
            buf.writeVarInt(m.ticks);
            buf.writeInt(m.accent);
        }

        public static Cinematic decode(FriendlyByteBuf buf) {
            return new Cinematic(buf.readUtf(128), buf.readUtf(256), buf.readVarInt(), buf.readInt());
        }

        public static void handle(Cinematic m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientHooks.cinematic(m.title, m.subtitle, m.ticks, m.accent)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Client side cinematic director: stage transitions, rewind, TV-off. kind selects the effect. */
    public static class Cine {
        public final String kind;
        public final int ticks;
        public final int accent;
        public final float arg;

        public Cine(String kind, int ticks, int accent, float arg) {
            this.kind = kind;
            this.ticks = ticks;
            this.accent = accent;
            this.arg = arg;
        }

        public static void encode(Cine m, FriendlyByteBuf buf) {
            buf.writeUtf(m.kind, 32);
            buf.writeVarInt(m.ticks);
            buf.writeInt(m.accent);
            buf.writeFloat(m.arg);
        }

        public static Cine decode(FriendlyByteBuf buf) {
            return new Cine(buf.readUtf(32), buf.readVarInt(), buf.readInt(), buf.readFloat());
        }

        public static void handle(Cine m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientHooks.cine(m.kind, m.ticks, m.accent, m.arg)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class FnfResult {
        public final boolean win;
        public final String rank;
        public final int accuracy;
        public final int misses;
        public final int maxCombo;

        public FnfResult(boolean win, String rank, int accuracy, int misses, int maxCombo) {
            this.win = win;
            this.rank = rank;
            this.accuracy = accuracy;
            this.misses = misses;
            this.maxCombo = maxCombo;
        }

        public static void encode(FnfResult m, FriendlyByteBuf buf) {
            buf.writeBoolean(m.win);
            buf.writeUtf(m.rank, 8);
            buf.writeVarInt(m.accuracy);
            buf.writeVarInt(m.misses);
            buf.writeVarInt(m.maxCombo);
        }

        public static FnfResult decode(FriendlyByteBuf buf) {
            return new FnfResult(buf.readBoolean(), buf.readUtf(8), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }

        public static void handle(FnfResult m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer sender = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sender != null) {
                    BattleManager.onFnfResult(sender, m.win, m.rank, m.accuracy, m.misses, m.maxCombo);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Choice {
        public final String key;
        public final String title;
        public final String yes;
        public final String no;

        public Choice(String key, String title, String yes, String no) {
            this.key = key;
            this.title = title;
            this.yes = yes;
            this.no = no;
        }

        public static void encode(Choice m, FriendlyByteBuf buf) {
            buf.writeUtf(m.key);
            buf.writeUtf(m.title, 512);
            buf.writeUtf(m.yes);
            buf.writeUtf(m.no);
        }

        public static Choice decode(FriendlyByteBuf buf) {
            return new Choice(buf.readUtf(), buf.readUtf(512), buf.readUtf(), buf.readUtf());
        }

        public static void handle(Choice m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientHooks.openChoice(m.key, m.title, m.yes, m.no)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class ChoiceResult {
        public final String key;
        public final boolean yes;

        public ChoiceResult(String key, boolean yes) {
            this.key = key;
            this.yes = yes;
        }

        public static void encode(ChoiceResult m, FriendlyByteBuf buf) {
            buf.writeUtf(m.key);
            buf.writeBoolean(m.yes);
        }

        public static ChoiceResult decode(FriendlyByteBuf buf) {
            return new ChoiceResult(buf.readUtf(), buf.readBoolean());
        }

        public static void handle(ChoiceResult m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer sender = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sender != null) {
                    BattleManager.onChoice(sender, m.key, m.yes);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
