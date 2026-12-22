package com.catastrophes.battle;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Geometry and block builders for the sky arenas used by the final battle. */
public final class Arena {
    public static final int FINAL_RADIUS = 26;

    public final BlockPos ground;
    public final int top;
    public final BlockPos main;
    public final BlockPos start;
    public final BlockPos finish;
    public final BlockPos quiet;
    public final List<BlockPos> platforms = new ArrayList<>();

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public Arena(ServerLevel level, BlockPos ground) {
        this.ground = ground;
        this.top = Math.min(ground.getY() + 60, level.getMaxBuildHeight() - 28);
        this.main = new BlockPos(ground.getX(), top, ground.getZ());
        this.start = new BlockPos(ground.getX() + 26, top, ground.getZ());
        this.finish = new BlockPos(ground.getX() + 170, top, ground.getZ());
        this.quiet = new BlockPos(finish.getX(), top, finish.getZ() + 74);
    }

    private static void disc(BuildQueue q, int cx, int y, int cz, double r, BlockState state) {
        int ir = (int) Math.ceil(r);
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                if (dx * dx + dz * dz <= r * r) {
                    q.set(new BlockPos(cx + dx, y, cz + dz), state);
                }
            }
        }
    }

    public void buildOpeningPlatform(BuildQueue q) {
        int cx = ground.getX();
        int cz = ground.getZ();
        int y = this.top;
        BlockState floor = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState dark = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState edge = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState core = Blocks.POLISHED_BASALT.defaultBlockState();

        for (int dx = -26; dx <= 26; dx++) {
            for (int dz = -26; dz <= 26; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 26.0D) continue;
                BlockState state;
                if (distance >= 24.5D || Math.abs(distance - 17.0D) < 0.65D) {
                    state = edge;
                } else if (Math.abs(distance - 9.0D) < 0.65D) {
                    state = Blocks.AMETHYST_BLOCK.defaultBlockState();
                } else if (((dx >> 1) + (dz >> 1)) % 2 == 0) {
                    state = floor;
                } else {
                    state = dark;
                }
                q.set(new BlockPos(cx + dx, y, cz + dz), state);
                if (distance > 23.0D && distance < 25.5D) {
                    q.set(new BlockPos(cx + dx, y - 1, cz + dz), edge);
                }
            }
        }

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                q.set(new BlockPos(cx + dx, y, cz + dz), core);
            }
        }
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0D;
            int x = cx + (int) Math.round(Math.cos(angle) * 20.0D);
            int z = cz + (int) Math.round(Math.sin(angle) * 20.0D);
            for (int h = 1; h <= 5; h++) {
                q.set(new BlockPos(x, y + h, z),
                        h % 2 == 0 ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                                : Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            }
            q.set(new BlockPos(x, y + 6, z), Blocks.SOUL_LANTERN.defaultBlockState());
        }
    }

    public void buildMainIsland(BuildQueue q, RandomSource r) {
        island(q, main.getX(), top, main.getZ(), 15, r);
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3.0D + 0.4D;
            double dist = 34.0D + r.nextInt(14);
            int cx = main.getX() + (int) Math.round(Math.cos(ang) * dist);
            int cz = main.getZ() + (int) Math.round(Math.sin(ang) * dist);
            int y = top + r.nextInt(17) - 8;
            island(q, cx, y, cz, 5 + r.nextInt(4), r);
        }
    }

    private void island(BuildQueue q, int cx, int y, int cz, int radius, RandomSource r) {
        disc(q, cx, y, cz, radius, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        disc(q, cx, y - 1, cz, radius - 0.5D, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
        disc(q, cx, y - 2, cz, radius - 1.0D, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        int depth = (int) (radius * 1.4D);
        for (int d = 1; d <= depth; d++) {
            double rr = (radius - 1.5D) * (1.0D - (double) d / (depth + 1));
            if (rr < 0.6D) {
                break;
            }
            disc(q, cx, y - 2 - d, cz, rr, d % 3 == 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState());
        }
        for (int i = 0; i < radius; i++) {
            int dx = r.nextInt(radius * 2 + 1) - radius;
            int dz = r.nextInt(radius * 2 + 1) - radius;
            if (dx * dx + dz * dz < (radius - 1) * (radius - 1)) {
                BlockState deco = r.nextInt(4) == 0 ? Blocks.SOUL_LANTERN.defaultBlockState()
                        : (r.nextInt(3) == 0 ? Blocks.CHAIN.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState());
                q.set(new BlockPos(cx + dx, y + 1, cz + dz), deco);
            }
        }
    }

    public void buildCourse(BuildQueue q, RandomSource r) {
        platforms.clear();
        int x = start.getX();
        int y = top;
        int z = start.getZ();
        // the escape course is made of floating violet slabs in a navy void, with chains hanging from them
        BlockState plat = Blocks.PURPLE_CONCRETE.defaultBlockState();
        BlockState edge = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState lamp = Blocks.SOUL_LANTERN.defaultBlockState();
        BlockState hangingLamp = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        BlockState chain = Blocks.CHAIN.defaultBlockState();
        disc(q, x, y, z, 4, edge);
        disc(q, x, y, z, 3, plat);
        platforms.add(new BlockPos(x, y, z));
        int index = 0;
        int endX = finish.getX() - FINAL_RADIUS - 3;
        while (x < endX) {
            index++;
            int gap = 2 + Math.min(3, index / 6) + r.nextInt(2);
            int size = index % 5 == 0 ? 1 : 2;
            x += gap + size + 1;
            y = Mth.clamp(y + r.nextInt(3) - 1, top - 4, top + 4);
            z = Mth.clamp(z + r.nextInt(5) - 2, start.getZ() - 8, start.getZ() + 8);
            for (int dx = -size; dx <= size; dx++) {
                for (int dz = -size; dz <= size; dz++) {
                    boolean rim = Math.abs(dx) == size || Math.abs(dz) == size;
                    q.set(new BlockPos(x + dx, y, z + dz), rim ? edge : plat);
                    if (size >= 2 && rim) {
                        q.set(new BlockPos(x + dx, y - 1, z + dz), Blocks.BLACKSTONE.defaultBlockState());
                    }
                }
            }
            q.set(new BlockPos(x, y - 1, z), Blocks.CRYING_OBSIDIAN.defaultBlockState());
            q.set(new BlockPos(x, y + 1, z), lamp);
            if (index % 2 == 0) {
                int len = 3 + r.nextInt(5);
                for (int k = 2; k < 2 + len; k++) {
                    q.set(new BlockPos(x, y - k, z), chain);
                }
                if (index % 4 == 0) {
                    q.set(new BlockPos(x, y - 2 - len, z), hangingLamp);
                }
            }
            if (size >= 2) {
                // a second, shorter chain on the rim of the bigger slabs
                int len = 2 + r.nextInt(3);
                for (int k = 2; k < 2 + len; k++) {
                    q.set(new BlockPos(x + size, y - k, z + size), chain);
                }
            }
            platforms.add(new BlockPos(x, y, z));
        }
    }

    public void buildFinal(BuildQueue q) {
        int cx = finish.getX();
        int cz = finish.getZ();
        BlockState deep = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState tiles = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState cry = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        for (int dx = -FINAL_RADIUS; dx <= FINAL_RADIUS; dx++) {
            for (int dz = -FINAL_RADIUS; dz <= FINAL_RADIUS; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > FINAL_RADIUS) {
                    continue;
                }
                BlockState top;
                if (d > FINAL_RADIUS - 1.2D) {
                    top = cry;
                } else if (Math.abs(d - 18.0D) < 0.7D || Math.abs(d - 9.0D) < 0.7D) {
                    top = Blocks.AMETHYST_BLOCK.defaultBlockState();
                } else {
                    top = (dx + dz) % 2 == 0 ? deep : tiles;
                }
                q.set(new BlockPos(cx + dx, this.top, cz + dz), top);
            }
        }
        for (int layer = 1; layer <= 9; layer++) {
            double rr = FINAL_RADIUS - layer * 2.4D;
            if (rr < 2.0D) {
                break;
            }
            disc(q, cx, this.top - layer, cz, rr, layer % 2 == 0 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState());
        }
        for (int i = 0; i < 4; i++) {
            BlockPos p = pillarBase(i);
            for (int h = 1; h <= 8; h++) {
                q.set(p.above(h), h % 3 == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState());
            }
        }
    }

    public BlockPos pillarBase(int i) {
        double ang = Math.PI / 4.0D + i * Math.PI / 2.0D;
        return new BlockPos(finish.getX() + (int) Math.round(Math.cos(ang) * 17.0D), top, finish.getZ() + (int) Math.round(Math.sin(ang) * 17.0D));
    }

    public void buildQuiet(BuildQueue q) {
        int cx = quiet.getX();
        int cz = quiet.getZ();
        int y = top;
        int half = 8;
        BlockState wall = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                q.set(new BlockPos(cx + dx, y, cz + dz), (dx + dz) % 2 == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
                q.set(new BlockPos(cx + dx, y + 7, cz + dz), (dx % 3 == 0 && dz % 3 == 0) ? Blocks.SEA_LANTERN.defaultBlockState() : wall);
                boolean edge = Math.abs(dx) == half || Math.abs(dz) == half;
                for (int h = 1; h <= 6; h++) {
                    q.set(new BlockPos(cx + dx, y + h, cz + dz), edge ? wall : AIR);
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                q.set(new BlockPos(cx + dx, y + 1, cz + dz), Blocks.PURPLE_CARPET.defaultBlockState());
            }
        }
        q.set(new BlockPos(cx, y + 1, cz), Blocks.CANDLE.defaultBlockState());
        for (int dz = -half + 1; dz <= half - 1; dz += 3) {
            q.set(new BlockPos(cx - half + 1, y + 1, cz + dz), Blocks.LANTERN.defaultBlockState());
            q.set(new BlockPos(cx + half - 1, y + 1, cz + dz), Blocks.LANTERN.defaultBlockState());
        }
        closeDoor(q);
        BlockState path = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        int zFrom = finish.getZ() + FINAL_RADIUS - 2;
        int zTo = cz - half;
        for (int z = zFrom; z <= zTo; z++) {
            for (int dx = -1; dx <= 1; dx++) {
                q.set(new BlockPos(cx + dx, y, z), path);
            }
            if ((z - zFrom) % 6 == 0) {
                q.set(new BlockPos(cx - 2, y + 1, z), Blocks.LANTERN.defaultBlockState());
                q.set(new BlockPos(cx + 2, y + 1, z), Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    public BlockPos doorCenter() {
        return new BlockPos(quiet.getX(), top, quiet.getZ() - 8);
    }

    public void closeDoor(BuildQueue q) {
        BlockPos d = doorCenter();
        for (int dx = -1; dx <= 1; dx++) {
            for (int h = 1; h <= 3; h++) {
                q.set(d.offset(dx, h, 0), Blocks.OBSIDIAN.defaultBlockState());
            }
        }
    }

    public void openDoor(BuildQueue q) {
        BlockPos d = doorCenter();
        for (int dx = -1; dx <= 1; dx++) {
            for (int h = 1; h <= 3; h++) {
                q.set(d.offset(dx, h, 0), AIR);
            }
        }
    }

    public void removeRing(BuildQueue q, double rIn, double rOut) {
        int cx = finish.getX();
        int cz = finish.getZ();
        int ir = (int) Math.ceil(rOut);
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d >= rIn && d <= rOut) {
                    for (int h = -10; h <= 1; h++) {
                        q.set(new BlockPos(cx + dx, top + h, cz + dz), AIR);
                    }
                }
            }
        }
    }
}
