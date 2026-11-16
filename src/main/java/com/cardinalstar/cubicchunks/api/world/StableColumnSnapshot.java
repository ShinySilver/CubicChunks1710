package com.cardinalstar.cubicchunks.api.world;

import com.cardinalstar.cubicchunks.api.LoadedColumnSnapshot;

/**
 * Immutable data for a real column after CC proved that population dependencies are closed.
 * This is deliberately distinct from a speculative generator snapshot.
 */
public final class StableColumnSnapshot {

    private final ColumnIntervalManifest intervals;
    private final LoadedColumnSnapshot loadedBlocks;
    private final LodColumnSnapshot generatorBase;
    private final long revision;

    public StableColumnSnapshot(ColumnIntervalManifest intervals, LoadedColumnSnapshot loadedBlocks,
        LodColumnSnapshot generatorBase, long revision) {
        if (intervals == null || loadedBlocks == null) throw new NullPointerException();
        this.intervals = intervals;
        this.loadedBlocks = loadedBlocks;
        this.generatorBase = generatorBase;
        this.revision = revision;
    }

    public ColumnIntervalManifest getIntervals() { return intervals; }
    public LoadedColumnSnapshot getLoadedBlocks() { return loadedBlocks; }
    public LodColumnSnapshot getGeneratorBase() { return generatorBase; }
    public long getRevision() { return revision; }
}
