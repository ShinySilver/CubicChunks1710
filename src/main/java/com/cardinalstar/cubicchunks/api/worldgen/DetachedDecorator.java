package com.cardinalstar.cubicchunks.api.worldgen;

import java.util.Random;

/** Generator-owned adapter for one feature that can target a bounded detached region. */
public interface DetachedDecorator {

    ExecutionSafety getExecutionSafety();
    DecorationDetail getDecorationDetail();
    FeatureAccess getAccess();
    void generate(DetachedGenerationRegion region, Random random, int originX, int originY, int originZ);
}
