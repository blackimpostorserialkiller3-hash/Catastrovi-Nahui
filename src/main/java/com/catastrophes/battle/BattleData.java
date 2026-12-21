package com.catastrophes.battle;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public class BattleData extends SavedData {
    private static final String NAME = "catastrophes_battle";

    public boolean active;
    public int stage;
    public BlockPos ground = BlockPos.ZERO;
    public boolean secondRun;
    public boolean erased;
    public long erasedAt;
    /** entity id -> how many the players have killed, used by the Parade of the Dead. */
    public final Map<String, Integer> kills = new HashMap<>();
    /** player uuid -> stashed inventory (list of {Slot, Item}). */
    public CompoundTag stash = new CompoundTag();

    public static BattleData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(BattleData::load, BattleData::new, NAME);
    }

    public static BattleData load(CompoundTag tag) {
        BattleData d = new BattleData();
        d.active = tag.getBoolean("Active");
        d.stage = tag.getInt("Stage");
        d.ground = new BlockPos(tag.getInt("GX"), tag.getInt("GY"), tag.getInt("GZ"));
        d.secondRun = tag.getBoolean("SecondRun");
        d.erased = tag.getBoolean("Erased");
        d.erasedAt = tag.getLong("ErasedAt");
        CompoundTag k = tag.getCompound("Kills");
        for (String key : k.getAllKeys()) {
            d.kills.put(key, k.getInt(key));
        }
        d.stash = tag.getCompound("Stash");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("Active", active);
        tag.putInt("Stage", stage);
        tag.putInt("GX", ground.getX());
        tag.putInt("GY", ground.getY());
        tag.putInt("GZ", ground.getZ());
        tag.putBoolean("SecondRun", secondRun);
        tag.putBoolean("Erased", erased);
        tag.putLong("ErasedAt", erasedAt);
        CompoundTag k = new CompoundTag();
        for (Map.Entry<String, Integer> e : kills.entrySet()) {
            k.putInt(e.getKey(), e.getValue());
        }
        tag.put("Kills", k);
        tag.put("Stash", stash);
        return tag;
    }

    public void addKill(String entityId) {
        kills.merge(entityId, 1, Integer::sum);
        if (kills.size() > 80) {
            String weakest = null;
            int min = Integer.MAX_VALUE;
            for (Map.Entry<String, Integer> e : kills.entrySet()) {
                if (e.getValue() < min) {
                    min = e.getValue();
                    weakest = e.getKey();
                }
            }
            if (weakest != null) {
                kills.remove(weakest);
            }
        }
        setDirty();
    }

    public static ListTag emptyList() {
        return new ListTag();
    }

    public static boolean isList(Tag tag) {
        return tag instanceof ListTag;
    }
}
