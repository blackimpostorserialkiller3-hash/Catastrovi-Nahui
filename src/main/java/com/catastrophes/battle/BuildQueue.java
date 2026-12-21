package com.catastrophes.battle;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Spreads big block changes over many ticks so building an arena never freezes the server. */
public final class BuildQueue {
    private record Op(BlockPos pos, BlockState state) {
    }

    private final ArrayDeque<Op> ops = new ArrayDeque<>();

    public void set(BlockPos pos, BlockState state) {
        ops.add(new Op(pos.immutable(), state));
    }

    public boolean isEmpty() {
        return ops.isEmpty();
    }

    public int size() {
        return ops.size();
    }

    public void clear() {
        ops.clear();
    }

    public void tick(ServerLevel level, int perTick) {
        for (int i = 0; i < perTick && !ops.isEmpty(); i++) {
            Op op = ops.poll();
            if (level.isInWorldBounds(op.pos())) {
                level.setBlock(op.pos(), op.state(), 2);
            }
        }
    }
}
