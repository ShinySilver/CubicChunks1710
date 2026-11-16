package com.cardinalstar.cubicchunks.api.worldgen;

import com.cardinalstar.cubicchunks.api.world.ColumnIntervalManifest;

/** Optional, deterministic description of vertical terrain without materializing cubes. */
public interface IColumnIntervalGenerator {

    ColumnIntervalManifest describeColumn(int cubeX, int cubeZ, int minCubeY, int maxCubeY);
}
