package com.cardinalstar.cubicchunks.api.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.world.biome.BiomeGenBase;

/** Sparse copy-on-write region with hard bounds. It has no reference to a live World or chunk provider. */
public final class BoundedDetachedGenerationRegion implements DetachedGenerationRegion {

    private final DetachedTerrainView terrain;
    private final int minimumX, minimumY, minimumZ, maximumX, maximumY, maximumZ;
    private final Map<Position, State> writes = new HashMap<>();

    public BoundedDetachedGenerationRegion(DetachedTerrainView terrain, int minimumX, int minimumY, int minimumZ,
        int maximumX, int maximumY, int maximumZ) {
        if (terrain == null) throw new NullPointerException("terrain");
        if (minimumX > maximumX || minimumY > maximumY || minimumZ > maximumZ)
            throw new IllegalArgumentException("inverted detached bounds");
        this.terrain = terrain;
        this.minimumX = minimumX;
        this.minimumY = minimumY;
        this.minimumZ = minimumZ;
        this.maximumX = maximumX;
        this.maximumY = maximumY;
        this.maximumZ = maximumZ;
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        check(x, y, z, "read");
        State state = writes.get(new Position(x, y, z));
        return state == null ? terrain.getBlock(x, y, z) : state.block;
    }

    @Override
    public int getMetadata(int x, int y, int z) {
        check(x, y, z, "read");
        State state = writes.get(new Position(x, y, z));
        return state == null ? terrain.getMetadata(x, y, z) : state.metadata;
    }

    @Override
    public void setBlock(int x, int y, int z, Block block, int metadata) {
        check(x, y, z, "write");
        if (block == null || metadata < 0 || metadata > 15) throw new IllegalArgumentException("block state");
        writes.put(new Position(x, y, z), new State(block, metadata));
    }

    @Override
    public int getSurfaceY(int x, int z) {
        checkHorizontal(x, z, "surface read");
        return terrain.getSurfaceY(x, z);
    }

    @Override
    public BiomeGenBase getBiome(int x, int z) {
        checkHorizontal(x, z, "biome read");
        return terrain.getBiome(x, z);
    }

    public List<Write> snapshotWrites() {
        List<Write> result = new ArrayList<>(writes.size());
        for (Map.Entry<Position, State> entry : writes.entrySet()) {
            Position position = entry.getKey();
            State state = entry.getValue();
            result.add(new Write(position.x, position.y, position.z, state.block, state.metadata));
        }
        return Collections.unmodifiableList(result);
    }

    private void check(int x, int y, int z, String operation) {
        checkHorizontal(x, z, operation);
        if (y < minimumY || y > maximumY)
            throw new DetachedAccessException(operation + " outside Y bounds at " + x + "," + y + "," + z);
    }

    private void checkHorizontal(int x, int z, String operation) {
        if (x < minimumX || x > maximumX || z < minimumZ || z > maximumZ)
            throw new DetachedAccessException(operation + " outside X/Z bounds at " + x + "," + z);
    }

    private static final class Position {
        final int x, y, z;
        Position(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        @Override public int hashCode() { return (x * 31 + y) * 31 + z; }
        @Override public boolean equals(Object value) {
            if (!(value instanceof Position other)) return false;
            return x == other.x && y == other.y && z == other.z;
        }
    }

    private static final class State {
        final Block block;
        final int metadata;
        State(Block block, int metadata) { this.block = block; this.metadata = metadata; }
    }

    public static final class Write {
        private final int x, y, z, metadata;
        private final Block block;
        Write(int x, int y, int z, Block block, int metadata) {
            this.x = x; this.y = y; this.z = z; this.block = block; this.metadata = metadata;
        }
        public int getX() { return x; }
        public int getY() { return y; }
        public int getZ() { return z; }
        public Block getBlock() { return block; }
        public int getMetadata() { return metadata; }
    }
}
