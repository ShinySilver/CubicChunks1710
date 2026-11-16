package com.cardinalstar.cubicchunks.api;

import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

import javax.annotation.Nullable;

import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/// An immutable mapping of cube Y coordinates to the block storages that were loaded when the snapshot was taken.
/// Creating or querying this snapshot never loads or generates cubes.
public final class LoadedColumnSnapshot {

    private final NavigableMap<Integer, ExtendedBlockStorage> storages;

    LoadedColumnSnapshot(NavigableMap<Integer, ExtendedBlockStorage> storages) {
        this.storages = Collections.unmodifiableNavigableMap(new TreeMap<>(storages));
    }

    public boolean isEmpty() {
        return storages.isEmpty();
    }

    public int getMinCubeY() {
        if (storages.isEmpty()) throw new IllegalStateException("The loaded column snapshot is empty");
        return storages.firstKey();
    }

    public int getMaxCubeY() {
        if (storages.isEmpty()) throw new IllegalStateException("The loaded column snapshot is empty");
        return storages.lastKey();
    }

    @Nullable
    public ExtendedBlockStorage getStorage(int cubeY) {
        return storages.get(cubeY);
    }

    public Iterable<ExtendedBlockStorage> getStorages() {
        return storages.values();
    }
}
