package com.onepunchcrafts.common.nuclear;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Server-thread section writes with one nuclear-style relight/resend per changed chunk. */
public final class BlastTerrainBatch implements AutoCloseable {
    private final ServerLevel level;
    private final int maxChunks;
    private final Map<Long, DirtyChunk> changed = new LinkedHashMap<>();
    private long cachedKey = Long.MIN_VALUE;
    private LevelChunk cachedChunk;
    private DirtyChunk cachedDirty;

    private record DirtyChunk(LevelChunk chunk, boolean[] sections) {}

    public BlastTerrainBatch(ServerLevel level, int maxChunks) {
        this.level = level;
        this.maxChunks = maxChunks;
    }

    public int changedChunks() { return changed.size(); }

    public boolean canVisit(int x, int z) {
        long key = ChunkPos.asLong(x >> 4, z >> 4);
        return changed.containsKey(key) || changed.size() < maxChunks;
    }

    private LevelChunk chunk(BlockPos pos) {
        long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        if (key != cachedKey) {
            cachedKey = key;
            cachedDirty = changed.get(key);
            cachedChunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        }
        return cachedChunk;
    }

    public BlockState state(BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return Blocks.AIR.defaultBlockState();
        LevelChunk chunk = chunk(pos);
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
    }

    public void remove(BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !canVisit(pos.getX(), pos.getZ())) return;
        LevelChunk chunk = chunk(pos);
        if (chunk == null) return;
        int index = chunk.getSectionIndex(pos.getY());
        LevelChunkSection section = chunk.getSection(index);
        BlockState old = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        if (old.isAir()) return;
        if (old.hasBlockEntity()) chunk.removeBlockEntity(pos);
        section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15,
                Blocks.AIR.defaultBlockState(), false);
        DirtyChunk dirty = cachedDirty;
        if (dirty == null) {
            dirty = new DirtyChunk(chunk, new boolean[chunk.getSectionsCount()]);
            changed.put(cachedKey, dirty);
            cachedDirty = dirty;
            // Invalidate nuclear worker snapshots before another job can publish them.
            NuclearCarver.bump(level, pos);
        }
        dirty.sections()[index] = true;
    }

    @Override public void close() {
        var chunks = new ArrayList<LevelChunk>(changed.size());
        for (DirtyChunk dirty : changed.values()) {
            LevelChunk chunk = dirty.chunk();
            for (int i = 0; i < dirty.sections().length; i++) {
                if (dirty.sections()[i] && !chunk.getSection(i).hasOnlyAir())
                    level.getChunkSource().getLightEngine().updateSectionStatus(
                            SectionPos.of(chunk.getPos(), chunk.getSectionYFromSectionIndex(i)), false);
            }
            chunks.add(chunk);
        }
        NuclearCarver.relightAndResend(level, chunks);
    }
}
