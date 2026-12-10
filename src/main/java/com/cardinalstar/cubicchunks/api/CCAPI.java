package com.cardinalstar.cubicchunks.api;

import java.util.Collection;
import java.util.Iterator;
import java.util.NavigableMap;
import java.util.TreeMap;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import org.jetbrains.annotations.Nullable;

import com.cardinalstar.cubicchunks.world.ICubicWorld;
import com.cardinalstar.cubicchunks.world.api.ICubeProviderServer;
import com.cardinalstar.cubicchunks.world.api.ICubeProviderServer.Requirement;
import com.cardinalstar.cubicchunks.world.column.EmptyEBS;
import com.cardinalstar.cubicchunks.world.cube.Cube;
import com.cardinalstar.cubicchunks.api.world.ColumnIntervalManifest;
import com.cardinalstar.cubicchunks.api.world.LodColumnSnapshot;
import com.cardinalstar.cubicchunks.api.world.LodSource;
import com.cardinalstar.cubicchunks.api.world.StableColumnSnapshot;
import com.cardinalstar.cubicchunks.api.worldgen.ISpeculativeColumnGenerator;
import com.cardinalstar.cubicchunks.api.worldgen.ISpeculativeSurfaceGenerator;
import com.cardinalstar.cubicchunks.api.worldgen.SpeculativeColumnRequest;
import com.cardinalstar.cubicchunks.api.worldgen.DecorationDetail;
import com.cardinalstar.cubicchunks.server.CubeProviderServer;
import com.google.common.collect.AbstractIterator;

@SuppressWarnings("unused")
public final class CCAPI {

    private CCAPI() {}

    public static ExtendedBlockStorage getBlockStorage(Chunk chunk, int yLevel) {
        ICube cube = ((IColumn) chunk).getCube(yLevel);

        if (cube == null) return new EmptyEBS(yLevel);

        return cube.getStorage();
    }

    /** Returns the LOD source for a server-side cubic world, or null when unavailable. */
    @Nullable
    public static LodSource getLodSource(World world) {
        return !world.isRemote && world.getChunkProvider() instanceof CubeProviderServer provider
            ? provider.getLodSource() : null;
    }

    /// Gets a loaded cube. Does not load or generate the cube. Will return null if the cube is not loaded.
    @Nullable
    public static ICube getLoadedCube(World world, int cubeX, int cubeY, int cubeZ) {
        return ((ICubicWorld) world).getCubeCache()
            .getLoadedCube(cubeX, cubeY, cubeZ);
    }

    /// Gets a cube. Does terrain generation if the cube is not in memory and could not be loaded from disk.
    public static ICube getCube(World world, int cubeX, int cubeY, int cubeZ) {
        return ((ICubicWorld) world).getCubeFromCubeCoords(cubeX, cubeY, cubeZ);
    }

    /// Gets a cube. The returned cube's status will match the given [Requirement].
    public static ICube getCube(World world, int cubeX, int cubeY, int cubeZ, Requirement effort) {
        return ((ICubeProviderServer) ((ICubicWorld) world).getCubeCache()).getCube(cubeX, cubeY, cubeZ, effort);
    }

    /// Gets all loaded cubes in a column.
    public static Collection<Cube> getLoadedCubes(Chunk chunk) {
        // noinspection unchecked
        return (Collection<Cube>) ((IColumn) chunk).getLoadedCubes();
    }

    /// Takes a stable snapshot of the currently loaded block storages in a column.
    /// This method never loads or generates cubes and is safe to hand to asynchronous readers.
    public static LoadedColumnSnapshot snapshotLoadedColumn(Chunk chunk) {
        NavigableMap<Integer, ExtendedBlockStorage> storages = new TreeMap<>();
        for (Cube cube : getLoadedCubes(chunk)) {
            if (cube == null || cube.getStorage() == null) continue;
            storages.put(cube.getY(), copyStorage(cube.getStorage()));
        }
        return new LoadedColumnSnapshot(storages);
    }

    private static ExtendedBlockStorage copyStorage(ExtendedBlockStorage source) {
        ExtendedBlockStorage copy = new ExtendedBlockStorage(source.getYLocation(), source.getSkylightArray() != null);

        // Do not use getBlockLSBArray()/getBlockMSBArray(): EndlessIDs deliberately rejects
        // vanilla raw-array access because it loses extended block IDs. Copy through the
        // public block/state/light accessors so this snapshot remains registry-width agnostic.
        boolean hasSkyLight = source.getSkylightArray() != null;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    copy.func_150818_a(x, y, z, source.getBlockByExtId(x, y, z));
                    copy.setExtBlockMetadata(x, y, z, source.getExtBlockMetadata(x, y, z));
                    copy.setExtBlocklightValue(x, y, z, source.getExtBlocklightValue(x, y, z));
                    if (hasSkyLight) copy.setExtSkylightValue(x, y, z, source.getExtSkylightValue(x, y, z));
                }
            }
        }
        copy.removeInvalidBlocks();
        return copy;
    }

    public static ColumnIntervalManifest describeColumnIntervals(
        World world, int columnX, int columnZ, int minCubeY, int maxCubeY) {
        return ((CubeProviderServer) ((ICubicWorld) world).getCubeCache())
            .describeColumnIntervals(columnX, columnZ, minCubeY, maxCubeY);
    }

    public static void requestLodInterval(
        World world, int columnX, int columnZ, int minCubeY, int maxCubeY) {
        ((CubeProviderServer) ((ICubicWorld) world).getCubeCache())
            .loadIntervalEagerly(columnX, columnZ, minCubeY, maxCubeY);
    }

    /**
     * Returns generator-native immutable LOD data without loading a column or generating cubes.
     * Returns null when the active generator does not provide the optimized path.
     */
    @Nullable
    @Deprecated
    public static LodColumnSnapshot generateLodColumn(
        World world, int columnX, int columnZ, int minimumBlockY, int maximumBlockY) {
        return generateSpeculativeColumn(
            world, columnX, columnZ, minimumBlockY, maximumBlockY, DecorationDetail.STRUCTURAL);
    }

    /** Returns a non-authoritative generator preview without loading or generating real cubes. */
    @Nullable
    public static LodColumnSnapshot generateSpeculativeColumn(World world, int columnX, int columnZ,
        int minimumBlockY, int maximumBlockY, DecorationDetail detail) {
        CubeProviderServer provider = (CubeProviderServer) ((ICubicWorld) world).getCubeCache();
        if (!(provider.getWorldGenerator() instanceof ISpeculativeColumnGenerator generator)) return null;
        return generator.generateSpeculativeColumn(
            new SpeculativeColumnRequest(columnX, columnZ, minimumBlockY, maximumBlockY, detail));
    }

    /** Returns the optional surface sampler without forcing a vanilla world into cubic mode. */
    @Nullable
    public static ISpeculativeSurfaceGenerator getSpeculativeSurfaceGenerator(World world) {
        if (!(world.getChunkProvider() instanceof CubeProviderServer provider)) return null;
        return provider.getWorldGenerator() instanceof ISpeculativeSurfaceGenerator generator ? generator : null;
    }

    public static boolean hasSpeculativeColumnGenerator(World world) {
        return world.getChunkProvider() instanceof CubeProviderServer provider
            && provider.getWorldGenerator() instanceof ISpeculativeColumnGenerator;
    }

    /** Cheap capability query which does not evaluate terrain. */
    @Deprecated
    public static boolean hasLodColumnGenerator(World world) {
        return hasSpeculativeColumnGenerator(world);
    }

    /**
     * Returns an immutable snapshot of a real, fully-populated column, or null while any relevant cube or neighboring
     * population owner can still change it. Never loads or generates a column or cube.
     *
     * This must be called on the server thread: proving quiescence and copying live storage is one atomic operation
     * with respect to CC's generation queues.
     */
    @Nullable
    public static StableColumnSnapshot snapshotStableColumn(
        World world, int columnX, int columnZ, int minCubeY, int maxCubeY) {
        if (world.isRemote) return null;
        return ((CubeProviderServer) ((ICubicWorld) world).getCubeCache())
            .snapshotStableColumn(columnX, columnZ, minCubeY, maxCubeY);
    }

    /**
     * Server-thread bridge for LOD generators that need a complete immutable snapshot immediately.
     * Proven air is never materialized; already-present runs are left alone.
     */
    public static LoadedColumnSnapshot materializeLodColumn(
        World world, int columnX, int columnZ, int minCubeY, int maxCubeY) {
        if (world.isRemote) throw new IllegalStateException("LOD materialization is server-only");
        ColumnIntervalManifest manifest = describeColumnIntervals(world, columnX, columnZ, minCubeY, maxCubeY);
        for (ColumnIntervalManifest.Interval interval : manifest.getIntervals()) {
            // STRUCTURALLY_CULLED is sealed interior terrain. It is deliberately not materialized for LODs:
            // unlike READY terrain it cannot expose a surface, and generating it was the dominant DH stall.
            if (interval.getState() != ColumnIntervalManifest.State.READY) continue;
            for (int y = interval.getMinCubeY(); y <= interval.getMaxCubeY(); y++)
                getCube(world, columnX, y, columnZ, Requirement.GENERATE);
        }
        Chunk column = ((ICubeProviderServer) ((ICubicWorld) world).getCubeCache())
            .getColumn(columnX, columnZ, Requirement.GET_CACHED);
        if (column == null) throw new IllegalStateException("LOD generation did not retain its column");
        return snapshotLoadedColumn(column);
    }

    /// Gets all loaded block storages in a column.
    public static Iterable<ExtendedBlockStorage> getLoadedBlockStorages(Chunk chunk) {
        return () -> new AbstractIterator<>() {

            private final Iterator<? extends Cube> iter = ((IColumn) chunk).getLoadedCubes()
                .iterator();

            @Override
            protected ExtendedBlockStorage computeNext() {
                while (iter.hasNext()) {
                    Cube cube = iter.next();

                    if (cube == null) continue;

                    ExtendedBlockStorage ebs = cube.getStorage();

                    if (ebs == null) continue;

                    return ebs;
                }

                endOfData();
                return null;
            }
        };
    }
}
