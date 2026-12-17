package com.catastrophes.story;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public class StoryData extends SavedData {
    private static final String NAME = "catastrophes_story";

    public boolean smallRifts;
    public boolean giant;
    public boolean defeated;
    public long smallStart;

    public static StoryData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(StoryData::load, StoryData::new, NAME);
    }

    public static StoryData load(CompoundTag tag) {
        StoryData data = new StoryData();
        data.smallRifts = tag.getBoolean("SmallRifts");
        data.giant = tag.getBoolean("Giant");
        data.defeated = tag.getBoolean("Defeated");
        data.smallStart = tag.getLong("SmallStart");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("SmallRifts", smallRifts);
        tag.putBoolean("Giant", giant);
        tag.putBoolean("Defeated", defeated);
        tag.putLong("SmallStart", smallStart);
        return tag;
    }

    public void reset() {
        smallRifts = false;
        giant = false;
        defeated = false;
        smallStart = 0L;
        setDirty();
    }
}
