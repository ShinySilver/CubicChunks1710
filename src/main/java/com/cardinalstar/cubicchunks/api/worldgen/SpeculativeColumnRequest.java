package com.cardinalstar.cubicchunks.api.worldgen;

/** Immutable request for a generator preview. It never authorizes real cube materialization. */
public final class SpeculativeColumnRequest {

    private final int columnX, columnZ, minimumBlockY, maximumBlockY;
    private final DecorationDetail detail;

    public SpeculativeColumnRequest(int columnX, int columnZ, int minimumBlockY, int maximumBlockY,
        DecorationDetail detail) {
        if (minimumBlockY > maximumBlockY || detail == null) throw new IllegalArgumentException("invalid request");
        this.columnX = columnX;
        this.columnZ = columnZ;
        this.minimumBlockY = minimumBlockY;
        this.maximumBlockY = maximumBlockY;
        this.detail = detail;
    }

    public int getColumnX() { return columnX; }
    public int getColumnZ() { return columnZ; }
    public int getMinimumBlockY() { return minimumBlockY; }
    public int getMaximumBlockY() { return maximumBlockY; }
    public DecorationDetail getDetail() { return detail; }
}
