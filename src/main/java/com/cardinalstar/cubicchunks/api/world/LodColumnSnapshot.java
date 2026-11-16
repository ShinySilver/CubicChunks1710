package com.cardinalstar.cubicchunks.api.world;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Immutable, generator-native representation of one 16x16 column for LOD consumers.
 * Blocks are stored as vertical runs, so producing and retaining this object does not
 * require chunks, cubes, or ExtendedBlockStorage instances.
 */
public final class LodColumnSnapshot {

    public static final int SIZE = 16;
    private final Column[] columns;
    private final int minimumY;
    private final int maximumY;
    private final int revision;
    private final BiomeGenBase[] biomes;
    private final int runCount;
    private final int representedBlockCount;

    public LodColumnSnapshot(Column[] columns, int minimumY, int maximumY, int revision) {
        this(columns, null, minimumY, maximumY, revision);
    }

    public LodColumnSnapshot(
        Column[] columns, BiomeGenBase[] biomes, int minimumY, int maximumY, int revision) {
        if (columns == null || columns.length != SIZE * SIZE) throw new IllegalArgumentException("columns");
        if (minimumY > maximumY) throw new IllegalArgumentException("empty height interval");
        this.columns = columns.clone();
        int runs = 0;
        int blocks = 0;
        for (Column column : this.columns) {
            if (column == null) throw new NullPointerException("column");
            runs += column.runCount();
            blocks += column.representedBlockCount();
        }
        this.minimumY = minimumY;
        this.maximumY = maximumY;
        this.revision = revision;
        if (biomes != null && biomes.length != SIZE * SIZE) throw new IllegalArgumentException("biomes");
        this.biomes = biomes == null ? null : biomes.clone();
        this.runCount = runs;
        this.representedBlockCount = blocks;
    }

    public int getMinimumY() { return minimumY; }
    public int getMaximumY() { return maximumY; }
    public int getRevision() { return revision; }
    public Column getColumn(int x, int z) { return columns[index(x, z)]; }
    public BiomeGenBase getBiome(int x, int z) { return biomes == null ? null : biomes[index(x, z)]; }
    public int getRunCount() { return runCount; }
    public int getRepresentedBlockCount() { return representedBlockCount; }

    public Block getBlock(int x, int y, int z) {
        if (y < minimumY || y > maximumY) return Blocks.air;
        Run run = getColumn(x, z).at(y);
        return run == null ? Blocks.air : run.getBlock();
    }

    public int getMetadata(int x, int y, int z) {
        if (y < minimumY || y > maximumY) return 0;
        Run run = getColumn(x, z).at(y);
        return run == null ? 0 : run.getMetadata();
    }

    private static int index(int x, int z) {
        if ((x | z) < 0 || x >= SIZE || z >= SIZE) throw new IndexOutOfBoundsException(x + "," + z);
        return x * SIZE + z;
    }

    public static final class Column {
        private final Run[] runs;

        public Column(Run[] runs) {
            if (runs == null) throw new NullPointerException("runs");
            this.runs = runs.clone();
            int previousMaximum = Integer.MIN_VALUE;
            for (Run run : this.runs) {
                if (run == null || run.getMinimumY() <= previousMaximum)
                    throw new IllegalArgumentException("LOD runs must be non-null, ordered, and disjoint");
                previousMaximum = run.getMaximumY();
            }
        }

        public Run[] getRuns() { return runs.clone(); }

        public Run at(int y) {
            // Terrain columns have only a handful of runs. A linear walk is cheaper than
            // allocating or maintaining a per-block index and remains cache friendly.
            for (Run run : runs) {
                if (y < run.getMinimumY()) return null;
                if (y <= run.getMaximumY()) return run;
            }
            return null;
        }

        private int runCount() { return runs.length; }

        private int representedBlockCount() {
            int count = 0;
            for (Run run : runs) count += run.getMaximumY() - run.getMinimumY() + 1;
            return count;
        }
    }

    public static final class Run {
        private final int minimumY;
        private final int maximumY;
        private final Block block;
        private final int metadata;

        public Run(int minimumY, int maximumY, Block block, int metadata) {
            if (minimumY > maximumY) throw new IllegalArgumentException("empty run");
            if (block == null) throw new NullPointerException("block");
            if (metadata < 0 || metadata > 15) throw new IllegalArgumentException("metadata");
            this.minimumY = minimumY;
            this.maximumY = maximumY;
            this.block = block;
            this.metadata = metadata;
        }

        public int getMinimumY() { return minimumY; }
        public int getMaximumY() { return maximumY; }
        public Block getBlock() { return block; }
        public int getMetadata() { return metadata; }
    }
}
