package com.catastrophes.client;

import com.catastrophes.CatastrophesMod;
import com.catastrophes.registry.ModSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Plays the battle soundtrack: segmented tracks, loops that finish their pass before moving on. */
@Mod.EventBusSubscriber(modid = CatastrophesMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BattleMusic {
    private static final double LOOKAHEAD = 0.025D;

    /** repeat: the sound loops by itself; waitPass: a stage change waits for the end of the current pass. */
    private record Seg(String sound, boolean repeat, boolean waitPass, double seconds) {
    }

    private static final Map<String, List<Seg>> TRACKS = new HashMap<>();

    static {
        TRACKS.put("rollback", List.of(new Seg("rollback", false, false, 66.85D)));
        TRACKS.put("double", List.of(new Seg("double", true, false, 192.13D)));
        TRACKS.put("colossus", List.of(new Seg("colossus", true, false, 93.0D)));
        TRACKS.put("worlds", List.of(new Seg("worlds", true, false, 71.0D)));
        TRACKS.put("face", List.of(new Seg("face", true, false, 64.7D)));
        TRACKS.put("escape", List.of(new Seg("escape_intro", false, false, 37.6D),
                new Seg("escape_loop", true, true, 16.59D), new Seg("escape_end", false, false, 27.72D)));
        TRACKS.put("dead", List.of(new Seg("dead_intro", false, false, 56.3D),
                new Seg("dead_loop", true, true, 16.2D), new Seg("dead_end", false, false, 48.18D)));
        TRACKS.put("quiet", List.of(new Seg("quiet_intro", false, false, 22.3D),
                new Seg("quiet_loop", true, true, 17.8D), new Seg("quiet_end", false, false, 21.24D)));
        TRACKS.put("end1", List.of(new Seg("end1_intro", false, false, 73.0D), new Seg("end1_loop", true, true, 6.0D)));
        TRACKS.put("end2", List.of(new Seg("end2_intro", false, false, 22.0D), new Seg("end2_loop", true, true, 9.0D)));
        TRACKS.put("end3", List.of(new Seg("end3", true, false, 93.52D)));
    }

    private static List<Seg> segs = List.of();
    private static int index;
    private static SoundInstance instance;
    private static long startNanos;
    private static String pendingTrack;
    private static boolean advancePending;
    private static int requestPass = -1;
    private static boolean switching;

    private BattleMusic() {
    }

    public static boolean isPlaying() {
        return instance != null;
    }

    public static void command(String track, int mode) {
        switch (mode) {
            case 0 -> start(track);
            case 1 -> {
                if (waitingOnLoop()) {
                    pendingTrack = track;
                    requestPass = currentPass();
                } else {
                    start(track);
                }
            }
            case 2 -> {
                if (waitingOnLoop()) {
                    advancePending = true;
                    requestPass = currentPass();
                } else {
                    nextSegment();
                }
            }
            default -> stop();
        }
    }

    private static boolean waitingOnLoop() {
        return instance != null && index < segs.size() && segs.get(index).waitPass();
    }

    private static int currentPass() {
        Seg s = segs.get(index);
        double elapsed = (System.nanoTime() - startNanos) / 1.0E9D;
        return (int) (elapsed / s.seconds());
    }

    private static void start(String track) {
        stopInstance();
        pendingTrack = null;
        advancePending = false;
        List<Seg> list = TRACKS.get(track);
        if (list == null) {
            segs = List.of();
            return;
        }
        segs = list;
        index = 0;
        play(segs.get(0));
    }

    private static void nextSegment() {
        stopInstance();
        advancePending = false;
        index++;
        if (index < segs.size()) {
            play(segs.get(index));
        }
    }

    private static void play(Seg seg) {
        var holder = ModSounds.MUSIC.get(seg.sound());
        if (holder == null) {
            return;
        }
        SoundEvent event = holder.get();
        instance = new SimpleSoundInstance(event.getLocation(), SoundSource.MUSIC, 1.0F, 1.0F,
                SoundInstance.createUnseededRandom(), seg.repeat(), 0, SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true);
        Minecraft.getInstance().getSoundManager().play(instance);
        startNanos = System.nanoTime();
        switching = false;
    }

    private static void stopInstance() {
        if (instance != null) {
            Minecraft.getInstance().getSoundManager().stop(instance);
            instance = null;
        }
    }

    public static void stop() {
        stopInstance();
        segs = List.of();
        pendingTrack = null;
        advancePending = false;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || instance == null || index >= segs.size() || switching) {
            return;
        }
        Seg seg = segs.get(index);
        double elapsed = (System.nanoTime() - startNanos) / 1.0E9D;
        if (seg.repeat()) {
            if (pendingTrack == null && !advancePending) {
                return;
            }
            if (!seg.waitPass()) {
                finishRepeat();
                return;
            }
            double inPass = elapsed % seg.seconds();
            int pass = (int) (elapsed / seg.seconds());
            if (pass > requestPass || inPass >= seg.seconds() - LOOKAHEAD) {
                finishRepeat();
            }
        } else if (elapsed >= seg.seconds() - LOOKAHEAD) {
            switching = true;
            nextSegment();
        }
    }

    private static void finishRepeat() {
        switching = true;
        if (pendingTrack != null) {
            start(pendingTrack);
        } else {
            nextSegment();
        }
    }

    /** Stop vanilla background music while the battle soundtrack runs. */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (instance == null) {
            return;
        }
        SoundInstance sound = event.getSound();
        if (sound != null && sound.getSource() == SoundSource.MUSIC
                && !CatastrophesMod.MODID.equals(sound.getLocation().getNamespace())) {
            event.setSound(null);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        stop();
    }
}
