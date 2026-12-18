package com.cardinalstar.cubicchunks.api.world;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.biome.BiomeGenBase;

import com.cardinalstar.cubicchunks.api.world.LodColumnSnapshot.Run;
import com.cardinalstar.cubicchunks.api.worldgen.DecorationDetail;

/** Immutable terrain and sparse edits for a requested chunk footprint. */
@com.github.bsideup.jabel.Desugar
public record ChunkPreview<T extends ChunkPreview.TerrainColumns, D extends ChunkPreview.DecorationOverlay>(
    T terrain, D decorations, DecorationDetail achievedDetail) {

    public interface TerrainColumns {

        BiomeGenBase biomeAt(int x, int z);
        /** Ascending, disjoint runs. Gaps represent air. */
        Run[] runsAt(int x, int z);

        default void visitRuns(int x, int z, RunVisitor visitor) {
            for (Run run : runsAt(x, z)) {
                visitor.visit(run.getMinimumY(), run.getMaximumY(), run.getBlock(), run.getMetadata());
            }
        }
    }

    public interface DecorationOverlay {

        /** Overrides ordered by increasing world Y, with at most one override per Y. */
        List<BlockOverride> overridesAt(int x, int z);
    }

    @com.github.bsideup.jabel.Desugar
    public record BlockOverride(int y, Block block, int metadata) {}

    @FunctionalInterface
    public interface RunVisitor {
        void visit(int minY, int maxY, Block block, int metadata);
    }

    /** Visits disjoint material runs in ascending Y. Missing positions are air. */
    public void visitRuns(int x, int z, RunVisitor visitor) {
        List<BlockOverride> overrides = decorations.overridesAt(x, z);
        if (overrides.isEmpty()) {
            terrain.visitRuns(x, z, visitor);
            return;
        }
        var merged = new OverrideVisitor(overrides, visitor);
        terrain.visitRuns(x, z, merged);
        merged.finish();
    }

    private static final class OverrideVisitor implements RunVisitor {

        private final List<BlockOverride> overrides;
        private final RunVisitor output;
        private int index;

        OverrideVisitor(List<BlockOverride> overrides, RunVisitor output) {
            this.overrides = overrides;
            this.output = output;
        }

        @Override
        public void visit(int minY, int maxY, Block block, int metadata) {
            long cursor = minY;
            while (index < overrides.size() && overrides.get(index).y() <= maxY) {
                BlockOverride edit = overrides.get(index++);
                if (cursor < edit.y()) output.visit((int) cursor, edit.y() - 1, block, metadata);
                output.visit(edit.y(), edit.y(), edit.block(), edit.metadata());
                cursor = Math.max(cursor, (long) edit.y() + 1);
            }
            if (cursor <= maxY) output.visit((int) cursor, maxY, block, metadata);
        }

        void finish() {
            while (index < overrides.size()) {
                BlockOverride edit = overrides.get(index++);
                output.visit(edit.y(), edit.y(), edit.block(), edit.metadata());
            }
        }
    }

    /** Visits exposed opaque faces. The caller supplies real neighboring preview columns. */
    public void visitOpaqueFaces(int minY, int maxY, PreviewFaceMask.Columns halo,
        PreviewFaceMask scratch, PreviewFaceMask.FaceVisitor visitor) {
        scratch.visit(minY, maxY, this::visitRuns, halo, visitor);
    }

    /** Materializes runs only for columns that have edits. Explicit air edits replace terrain. */
    public Run[] combinedRunsAt(int x, int z) {
        Run[] base = terrain.runsAt(x, z);
        List<BlockOverride> overrides = decorations.overridesAt(x, z);
        if (overrides.isEmpty()) return base;

        List<Run> combined = new ArrayList<>(base.length + overrides.size() * 2);
        int edit = 0;
        for (Run run : base) {
            int cursor = run.getMinimumY();
            while (edit < overrides.size() && overrides.get(edit).y() <= run.getMaximumY()) {
                BlockOverride block = overrides.get(edit++);
                if (block.y() >= cursor) {
                    append(combined, cursor, block.y() - 1, run.getBlock(), run.getMetadata());
                    cursor = block.y() + 1;
                }
                append(combined, block.y(), block.y(), block.block(), block.metadata());
            }
            append(combined, cursor, run.getMaximumY(), run.getBlock(), run.getMetadata());
        }
        while (edit < overrides.size()) {
            BlockOverride block = overrides.get(edit++);
            append(combined, block.y(), block.y(), block.block(), block.metadata());
        }
        return combined.toArray(new Run[0]);
    }

    private static void append(List<Run> runs, int start, int end, Block block, int metadata) {
        if (start > end) return;
        if (!runs.isEmpty()) {
            int previousIndex = runs.size() - 1;
            Run previous = runs.get(previousIndex);
            if (previous.getMaximumY() + 1 < start) {
                runs.add(new Run(previous.getMaximumY() + 1, start - 1, Blocks.air, 0));
            } else if (previous.getBlock() == block && previous.getMetadata() == metadata) {
                runs.set(previousIndex, new Run(previous.getMinimumY(), end, block, metadata));
                return;
            }
        }
        runs.add(new Run(start, end, block, metadata));
    }
}
