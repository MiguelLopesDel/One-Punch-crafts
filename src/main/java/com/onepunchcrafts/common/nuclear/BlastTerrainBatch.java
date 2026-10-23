package com.onepunchcrafts.common.nuclear;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server-thread section writes. Closing relights and resends each changed chunk whole, nuclear-style: right
 * for a great many blocks per chunk. A {@link #blocks} batch instead fixes heightmaps and light block by block
 * and sends only the changed blocks of each section, as placing blocks does: right for scattered writes,
 * where resending whole chunks every tick would have the clients rebuild every section of them.
 */
public final class BlastTerrainBatch implements AutoCloseable {
    private static final Heightmap.Types[] HEIGHTMAPS = {Heightmap.Types.MOTION_BLOCKING,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};
    private final ServerLevel level;
    private final int maxChunks;
    /** Per section written in a {@link #blocks} batch: its changed blocks, and whether it held only air before. */
    private final Map<Long, ShortSet> sectionChanges;
    private final Map<Long, Boolean> wasEmpty = new HashMap<>();
    private final Map<Long, DirtyChunk> changed = new LinkedHashMap<>();
    private long cachedKey = Long.MIN_VALUE;
    private LevelChunk cachedChunk;
    private DirtyChunk cachedDirty;

    private record DirtyChunk(LevelChunk chunk, boolean[] sections) {}

    public BlastTerrainBatch(ServerLevel level, int maxChunks) { this(level, maxChunks, false); }

    private BlastTerrainBatch(ServerLevel level, int maxChunks, boolean blocks) {
        this.level = level;
        this.maxChunks = maxChunks;
        this.sectionChanges = blocks ? new LinkedHashMap<>() : null;
    }

    /** A batch for scattered writes: sent block by block rather than as whole chunks. */
    public static BlastTerrainBatch blocks(ServerLevel level, int maxChunks) { return new BlastTerrainBatch(level, maxChunks, true); }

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
        set(pos, Blocks.AIR.defaultBlockState());
    }

    /** Writes a block straight into its section; a block entity in the way is dropped, none is created. */
    public void set(BlockPos pos, BlockState state) {
        if (level.isOutsideBuildHeight(pos) || !canVisit(pos.getX(), pos.getZ())) return;
        LevelChunk chunk = chunk(pos);
        if (chunk == null) return;
        int index = chunk.getSectionIndex(pos.getY());
        LevelChunkSection section = chunk.getSection(index);
        BlockState old = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        if (old == state) return;
        if (old.hasBlockEntity()) chunk.removeBlockEntity(pos);
        if (sectionChanges != null) {
            long key = SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
            wasEmpty.putIfAbsent(key, section.hasOnlyAir());
            sectionChanges.computeIfAbsent(key, k -> new ShortOpenHashSet()).add(SectionPos.sectionRelativePos(pos));
        }
        section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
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
        if (sectionChanges != null) {
            closeBlocks();
            return;
        }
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

    private void closeBlocks() {
        var light = level.getChunkSource().getLightEngine();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var entry : sectionChanges.entrySet()) {
            SectionPos section = SectionPos.of(entry.getKey());
            LevelChunk chunk = level.getChunkSource().getChunkNow(section.x(), section.z());
            if (chunk == null) continue;
            LevelChunkSection blocks = chunk.getSection(chunk.getSectionIndexFromSectionY(section.y()));
            if (wasEmpty.get(entry.getKey()) && !blocks.hasOnlyAir()) light.updateSectionStatus(section, false);
            for (short packed : entry.getValue()) {
                pos.set(section.relativeToBlockX(packed), section.relativeToBlockY(packed), section.relativeToBlockZ(packed));
                BlockState state = blocks.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                for (Heightmap.Types type : HEIGHTMAPS)
                    chunk.getOrCreateHeightmapUnprimed(type).update(pos.getX() & 15, pos.getY(), pos.getZ() & 15, state);
                light.checkBlock(pos);
            }
            chunk.setUnsaved(true);
            var packet = new ClientboundSectionBlocksUpdatePacket(section, entry.getValue(), blocks);
            for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false))
                player.connection.send(packet);
        }
    }
}
