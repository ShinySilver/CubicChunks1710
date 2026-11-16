package com.cardinalstar.cubicchunks.api.worldgen;

import net.minecraft.block.Block;
import net.minecraft.world.biome.BiomeGenBase;

/** Read-only procedural or snapshotted terrain beneath a detached write overlay. */
public interface DetachedTerrainView {

    Block getBlock(int x, int y, int z);
    int getMetadata(int x, int y, int z);
    int getSurfaceY(int x, int z);
    BiomeGenBase getBiome(int x, int z);
}
