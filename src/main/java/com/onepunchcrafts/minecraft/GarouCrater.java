package com.onepunchcrafts.minecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The crater Garou opens when he comes down from the Moon during his ascension: a bowl under
 * where he lands, and the ground above it swept flat. It only happens when the world allows
 * destruction (the mobGriefing game rule), never touches unbreakable blocks or blocks holding
 * items (chests and the like), and is carved from the centre outward over a few ticks.
 */
@Mod.EventBusSubscriber
public final class GarouCrater {
    public static final int RADIUS = 14;
    public static final int DEPTH = 6;
    /** How far above the ground the blast flattens what stands there. */
    static final int SWEEP_HEIGHT = 5;
    private static final int BLOCKS_PER_TICK = 600;

    private record Job(ServerLevel level, Deque<BlockPos> blocks) {}

    private static final List<Job> JOBS = new ArrayList<>();
    /** Players whose crater of the current ascension is already open. */
    private static final Set<UUID> OPENED = new HashSet<>();

    private GarouCrater() {}

    /** A new ascension begins: this player has no crater yet. */
    public static void reset(UUID player) {
        OPENED.remove(player);
    }

    /**
     * Opens this ascension's crater once: on the impact of the fall, or at the hand-over when the
     * cinematic was skipped before it. Does nothing where the world forbids destruction.
     */
    public static void openOnce(UUID player, ServerLevel level, BlockPos centre) {
        if (OPENED.add(player)) open(level, centre);
    }

    /** Starts the crater at Garou's feet; does nothing where the world forbids destruction. */
    static void open(ServerLevel level, BlockPos centre) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        List<BlockPos> bowl = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                double r2 = (dx * dx + dz * dz) / (double) (RADIUS * RADIUS);
                if (r2 > 1) continue;
                // a bowl: deepest under him, shallowing to nothing at the rim
                int depth = (int) Math.round(DEPTH * Math.sqrt(1 - r2));
                for (int dy = -depth; dy <= SWEEP_HEIGHT; dy++) bowl.add(centre.offset(dx, dy, dz));
            }
        }
        bowl.sort(Comparator.comparingDouble(position -> position.distSqr(centre)));
        JOBS.add(new Job(level, new ArrayDeque<>(bowl)));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || JOBS.isEmpty()) return;
        JOBS.removeIf(job -> {
            for (int i = 0; i < BLOCKS_PER_TICK && !job.blocks.isEmpty(); i++) {
                BlockPos position = job.blocks.poll();
                if (!job.level.isLoaded(position)) continue;
                BlockState state = job.level.getBlockState(position);
                if (state.isAir() || state.getDestroySpeed(job.level, position) < 0 || state.hasBlockEntity()) continue;
                job.level.setBlock(position, Blocks.AIR.defaultBlockState(), 3);
            }
            return job.blocks.isEmpty();
        });
    }
}
