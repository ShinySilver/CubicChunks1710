package com.cardinalstar.cubicchunks.api.worldgen;

import net.minecraft.block.Block;
import net.minecraft.world.biome.BiomeGenBase;

/** Thread-safe surface sampling without loading or generating cubes. */
public interface ISpeculativeSurfaceGenerator extends ISpeculativeColumnGenerator {
    @com.github.bsideup.jabel.Desugar
    record Surface(double height, int seaLevel, Block block, int metadata, BiomeGenBase biome) {}

    Surface sampleSpeculativeSurface(int blockX, int blockZ);
}
