package com.catastrophes;

import net.minecraftforge.common.ForgeConfigSpec;

public class Config {
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue STORY_ENABLED = B
            .comment("Enable the story: visitors -> small rifts -> giant rift and boss")
            .define("storyEnabled", true);
    public static final ForgeConfigSpec.IntValue SMALL_RIFT_DAY = B
            .comment("World day on which small unstable rifts start to appear")
            .defineInRange("smallRiftDay", 7, 1, 10000);
    public static final ForgeConfigSpec.IntValue GIANT_RIFT_DELAY_DAYS = B
            .comment("How many days after the small rifts the giant rift opens in the sky")
            .defineInRange("giantRiftDelayDays", 1, 0, 1000);
    public static final ForgeConfigSpec.DoubleValue VISITOR_CHANCE = B
            .comment("Chance every 30 seconds that a visitor from another universe shows up near a player")
            .defineInRange("visitorChance", 0.35D, 0.0D, 1.0D);
    public static final ForgeConfigSpec.IntValue SMALL_RIFT_INTERVAL = B
            .comment("Ticks between small rift spawn attempts per player")
            .defineInRange("smallRiftIntervalTicks", 240, 20, 100000);
    public static final ForgeConfigSpec.IntValue MAX_SMALL_RIFTS = B
            .comment("Max small rifts near one player")
            .defineInRange("maxSmallRiftsPerPlayer", 4, 1, 50);
    public static final ForgeConfigSpec.IntValue MAX_FLYING_BLOCKS = B
            .comment("Hard cap of flying block entities in the world (performance)")
            .defineInRange("maxFlyingBlocks", 450, 0, 5000);
    public static final ForgeConfigSpec.BooleanValue BLOCK_DAMAGE = B
            .comment("If false, black holes and rifts do not destroy or move terrain")
            .define("blockDamage", true);

    public static final ForgeConfigSpec.IntValue BH_LIFETIME = B
            .comment("Black hole lifetime in ticks")
            .defineInRange("blackHoleLifetimeTicks", 6000, 100, 1000000);
    public static final ForgeConfigSpec.DoubleValue BH_START = B
            .comment("Black hole start radius in blocks")
            .defineInRange("blackHoleStartRadius", 3.0D, 1.0D, 30.0D);
    public static final ForgeConfigSpec.DoubleValue BH_MAX = B
            .comment("Black hole max radius in blocks")
            .defineInRange("blackHoleMaxRadius", 14.0D, 2.0D, 60.0D);
    public static final ForgeConfigSpec.DoubleValue BH_PULL = B
            .comment("Black hole pull strength multiplier")
            .defineInRange("blackHolePull", 1.0D, 0.0D, 10.0D);
    public static final ForgeConfigSpec.IntValue BH_BLOCKS = B
            .comment("Blocks a black hole can rip out per tick at start size")
            .defineInRange("blackHoleBlocksPerTick", 10, 0, 500);

    public static final ForgeConfigSpec.IntValue RIFT_BLOCKS = B
            .comment("Blocks the giant rift sucks up per tick")
            .defineInRange("giantRiftBlocksPerTick", 5, 0, 500);
    public static final ForgeConfigSpec.IntValue CHUNK_INTERVAL = B
            .comment("Ticks between floating world chunks being torn off by the giant rift")
            .defineInRange("floatingChunkIntervalTicks", 360, 20, 100000);
    public static final ForgeConfigSpec.IntValue MAX_CHUNKS = B
            .comment("Max floating world chunks per giant rift")
            .defineInRange("maxFloatingChunks", 8, 0, 100);
    public static final ForgeConfigSpec.DoubleValue BOSS_HEALTH = B
            .comment("Rift Colossus max health")
            .defineInRange("bossHealth", 600.0D, 20.0D, 100000.0D);

    public static final ForgeConfigSpec SPEC = B.build();
}
