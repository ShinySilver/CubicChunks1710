package com.cardinalstar.cubicchunks.api.world;

import java.util.Arrays;
import java.util.Objects;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

/** Reusable, worker-confined scratch for meshing a detached, base-detail 16×16 preview. */
public final class PreviewFaceMask {

    private static final int SIZE = 16;
    private static final int STRIDE = SIZE + 2;
    private final long[] masks = new long[STRIDE * STRIDE];
    private final long[] exposed = new long[Direction.values().length];
    private final int[] runStart = new int[masks.length];
    private final int[] runEnd = new int[masks.length];
    private long[] runMasks = new long[SIZE * SIZE];
    private Block[] runBlocks = new Block[SIZE * SIZE];
    private int[] runMetadata = new int[SIZE * SIZE];
    private int runCount;

    public enum Direction {
        WEST, EAST, DOWN, UP, NORTH, SOUTH
    }

    @FunctionalInterface
    public interface Columns {
        /** Visit disjoint runs in the requested column, including the vertical halo. */
        void visit(int x, int z, ChunkPreview.RunVisitor visitor);
    }

    @FunctionalInterface
    public interface FaceVisitor {
        /** Inclusive block Y span. Top and bottom faces have a span of one block. */
        void visit(Direction direction, int x, int z, int minY, int maxY, Block block, int metadata);
    }

    /**
     * Visits one band of up to 62 block levels with one halo level on either side.
     * Horizontal halo coordinates are -1 or 16. Air and non-opaque blocks do not occlude.
     * The preview and halo must cover the band and its halo at base detail.
     */
    public void visit(int minY, int maxY, Columns center, Columns halo, FaceVisitor visitor) {
        Objects.requireNonNull(halo);
        long height = (long) maxY - minY + 1;
        if (height < 1 || height > 62 || minY == Integer.MIN_VALUE || maxY == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Expected 1–62 levels with room for a vertical halo");
        }

        int origin = minY - 1;
        long interior = lowBits((int) height) << 1;
        runCount = 0;
        var collector = new ColumnCollector(origin, maxY + 1, interior);
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -1; z <= SIZE; z++) {
                int slot = index(x, z);
                masks[slot] = 0;
                boolean outsideX = x == -1 || x == SIZE;
                boolean outsideZ = z == -1 || z == SIZE;
                if (outsideX && outsideZ) continue;
                collector.slot = slot;
                collector.collectMaterials = !outsideX && !outsideZ;
                runStart[slot] = runCount;
                (collector.collectMaterials ? center : halo).visit(x, z, collector);
                runEnd[slot] = runCount;
            }
        }

        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                int slot = index(x, z);
                long own = masks[slot];
                long solid = own & interior;
                if (solid == 0) continue;
                exposed[0] = solid & ~masks[slot - STRIDE];
                exposed[1] = solid & ~masks[slot + STRIDE];
                exposed[2] = solid & ~(own << 1);
                exposed[3] = solid & ~(own >>> 1);
                exposed[4] = solid & ~masks[slot - 1];
                exposed[5] = solid & ~masks[slot + 1];
                if ((exposed[0] | exposed[1] | exposed[2] | exposed[3] | exposed[4] | exposed[5]) == 0) continue;

                for (int run = runStart[slot]; run < runEnd[slot]; run++) {
                    for (int face = 0; face < DIRECTIONS.length; face++) {
                        long visible = exposed[face] & runMasks[run];
                        while (visible != 0) {
                            int first = Long.numberOfTrailingZeros(visible);
                            int length = face == 2 || face == 3 ? 1
                                : Long.numberOfTrailingZeros(~(visible >>> first));
                            visitor.visit(DIRECTIONS[face], x, z, origin + first,
                                origin + first + length - 1, runBlocks[run], runMetadata[run]);
                            visible &= ~(lowBits(length) << first);
                        }
                    }
                }
            }
        }
    }

    private final class ColumnCollector implements ChunkPreview.RunVisitor {
        private final int origin;
        private final int limit;
        private final long interior;
        private int slot;
        private boolean collectMaterials;

        ColumnCollector(int origin, int limit, long interior) {
            this.origin = origin;
            this.limit = limit;
            this.interior = interior;
        }

        @Override
        public void visit(int lo, int hi, Block block, int metadata) {
            if (!opaque(block)) return;
            long occupancy = bits(lo, hi, origin, limit);
            masks[slot] |= occupancy;
            long visibleCandidates = occupancy & interior;
            if (!collectMaterials || visibleCandidates == 0) return;
            if (runCount == runMasks.length) {
                int size = runCount * 2;
                runMasks = Arrays.copyOf(runMasks, size);
                runBlocks = Arrays.copyOf(runBlocks, size);
                runMetadata = Arrays.copyOf(runMetadata, size);
            }
            runMasks[runCount] = visibleCandidates;
            runBlocks[runCount] = block;
            runMetadata[runCount] = metadata;
            runCount++;
        }
    }

    private static final Direction[] DIRECTIONS = Direction.values();

    private static boolean opaque(Block block) {
        return block != Blocks.air && block.isOpaqueCube();
    }

    private static int index(int x, int z) {
        return (x + 1) * STRIDE + z + 1;
    }

    private static long bits(int lo, int hi, int origin, int limit) {
        int start = Math.max(lo, origin);
        int end = Math.min(hi, limit);
        return start > end ? 0 : lowBits(end - start + 1) << (start - origin);
    }

    private static long lowBits(int count) {
        return count == 64 ? -1L : (1L << count) - 1;
    }
}
