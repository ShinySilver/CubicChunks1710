package com.cardinalstar.cubicchunks.api.worldgen;

/** Immutable read/write footprint used for dependency closure and detached-region bounds. */
public final class FeatureAccess {

    private final int horizontalReadRadius, verticalReadRadius;
    private final int horizontalWriteRadius, verticalWriteRadius;
    private final boolean requiresLighting, requiresEntities;

    public FeatureAccess(int horizontalReadRadius, int verticalReadRadius, int horizontalWriteRadius,
        int verticalWriteRadius, boolean requiresLighting, boolean requiresEntities) {
        if (horizontalReadRadius < 0 || verticalReadRadius < 0 || horizontalWriteRadius < 0 || verticalWriteRadius < 0)
            throw new IllegalArgumentException("negative feature radius");
        this.horizontalReadRadius = horizontalReadRadius;
        this.verticalReadRadius = verticalReadRadius;
        this.horizontalWriteRadius = horizontalWriteRadius;
        this.verticalWriteRadius = verticalWriteRadius;
        this.requiresLighting = requiresLighting;
        this.requiresEntities = requiresEntities;
    }

    public int getHorizontalReadRadius() { return horizontalReadRadius; }
    public int getVerticalReadRadius() { return verticalReadRadius; }
    public int getHorizontalWriteRadius() { return horizontalWriteRadius; }
    public int getVerticalWriteRadius() { return verticalWriteRadius; }
    public boolean requiresLighting() { return requiresLighting; }
    public boolean requiresEntities() { return requiresEntities; }
}
