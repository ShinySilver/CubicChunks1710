package com.cardinalstar.cubicchunks.api.worldgen;

import net.minecraft.block.Block;
import net.minecraft.world.biome.BiomeGenBase;

/** Bounded world-like target for deterministic generation which never loads, saves, or tickets real chunks. */
public interface DetachedGenerationRegion {

    Block getBlock(int x, int y, int z);
    int getMetadata(int x, int y, int z);
    void setBlock(int x, int y, int z, Block block, int metadata);
    int getSurfaceY(int x, int z);
    BiomeGenBase getBiome(int x, int z);
}
