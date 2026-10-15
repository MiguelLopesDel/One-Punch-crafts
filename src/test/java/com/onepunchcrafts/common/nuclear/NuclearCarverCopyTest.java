package com.onepunchcrafts.common.nuclear;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The crash of the first crater: a worker thread wrote many new block kinds into a section copy whose
 * palette still resized the live chunk's storage, and the copy overflowed its own.
 */
class NuclearCarverCopyTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // the game numbers every block state when its registries freeze; plain JUnit has to do it
        if (Block.BLOCK_STATE_REGISTRY.size() == 0)
            for (Block block : BuiltInRegistries.BLOCK)
                for (BlockState state : block.getStateDefinition().getPossibleStates()) Block.BLOCK_STATE_REGISTRY.add(state);
    }

    @Test
    void aCopyGrowsItsOwnPaletteAndLeavesTheOriginalAlone() {
        PalettedContainer<BlockState> original = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,
                Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        original.set(0, 0, 0, Blocks.STONE.defaultBlockState());
        int originalSize = original.getSerializedSize();

        PalettedContainer<BlockState> copy = NuclearCarver.copy(original);
        List<BlockState> kinds = new ArrayList<>();
        for (Block block : List.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.SAND,
                Blocks.GRAVEL, Blocks.GOLD_ORE, Blocks.IRON_ORE, Blocks.COAL_ORE, Blocks.OAK_LOG, Blocks.GLASS,
                Blocks.LAPIS_ORE, Blocks.SANDSTONE, Blocks.WHITE_WOOL, Blocks.BRICKS, Blocks.OBSIDIAN, Blocks.ICE,
                Blocks.SNOW_BLOCK, Blocks.CLAY, Blocks.MAGMA_BLOCK, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.COARSE_DIRT))
            kinds.add(block.defaultBlockState());
        for (int i = 0; i < kinds.size(); i++)
            copy.getAndSetUnchecked(i & 15, (i >> 4) & 15, 3, kinds.get(i));

        for (int i = 0; i < kinds.size(); i++)
            assertEquals(kinds.get(i), copy.get(i & 15, (i >> 4) & 15, 3));
        assertEquals(Blocks.STONE.defaultBlockState(), original.get(0, 0, 0));
        assertEquals(Blocks.AIR.defaultBlockState(), original.get(1, 0, 3));
        assertEquals(originalSize, original.getSerializedSize(), "the original's storage was not resized");
    }
}
