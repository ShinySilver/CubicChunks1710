package com.cardinalstar.cubicchunks.api.worldgen;

import java.util.Map;

import com.cardinalstar.cubicchunks.api.world.LodColumnSnapshot;

import net.minecraft.block.Block;
import net.minecraft.world.biome.BiomeGenBase;

/** Thread-safe surface sampling without loading or generating cubes. */
public interface ISpeculativeSurfaceGenerator extends ISpeculativeColumnGenerator {
    @com.github.bsideup.jabel.Desugar
    record Surface(double height, int seaLevel, Block block, int metadata, BiomeGenBase biome) {}

    /** Returns the biome and terrain runs for one block column, or null to use the chunk snapshot API. */
    default Map.Entry<BiomeGenBase, LodColumnSnapshot.Column> sampleSpeculativeTerrainColumn(int blockX, int blockZ,
        int minimumBlockY, int maximumBlockY) {
        return null;
    }

    Surface sampleSpeculativeSurface(int blockX, int blockZ);
}
