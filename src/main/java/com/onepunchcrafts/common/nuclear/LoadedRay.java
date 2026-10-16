package com.onepunchcrafts.common.nuclear;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * {@link ServerLevel#clip} without its hidden cost: reading a block in a chunk that is not loaded makes
 * the server load, or even generate, that chunk on the spot. A long ray (the nuclear blast is aimed up to
 * hundreds of blocks away) would stall the server tick doing that. This ray stops instead at the last
 * loaded block, as a miss at that point.
 */
public final class LoadedRay {
    private LoadedRay() {}

    /** Where the ray first hits a block (BLOCK), or where it ends or leaves the loaded world (MISS). */
    public static BlockHitResult clip(ServerLevel level, ClipContext context) {
        Vec3 from = context.getFrom(), to = context.getTo();
        Vec3 direction = to.subtract(from);
        double length = direction.length();
        Vec3 unit = length < 1e-9 ? Vec3.ZERO : direction.scale(1 / length);
        return BlockGetter.traverseBlocks(from, to, context, (ctx, pos) -> {
            if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
                // stop a block short of the first block we cannot read
                double reached = Math.max(0, Vec3.atCenterOf(pos).subtract(from).dot(unit) - 1);
                Vec3 edge = from.add(unit.scale(Math.min(reached, length)));
                return BlockHitResult.miss(edge, Direction.getNearest(-unit.x, -unit.y, -unit.z), BlockPos.containing(edge));
            }
            BlockState state = level.getBlockState(pos);
            return level.clipWithInteractionOverride(from, to, pos, ctx.getBlockShape(state, level, pos), state);
        }, ctx -> BlockHitResult.miss(to, Direction.getNearest(-unit.x, -unit.y, -unit.z), BlockPos.containing(to)));
    }

    /** The point the ray reaches: its first block hit, its end, or the edge of the loaded world. */
    public static Vec3 reach(ServerLevel level, ClipContext context) {
        return clip(level, context).getLocation();
    }

    public static boolean blocked(ServerLevel level, ClipContext context) {
        return clip(level, context).getType() == HitResult.Type.BLOCK;
    }
}
