/*
 * This file is part of Cubic Chunks Mod, licensed under the MIT License (MIT).
 * Copyright (c) 2015-2021 OpenCubicChunks
 * Copyright (c) 2015-2021 contributors
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package com.cardinalstar.cubicchunks.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import javax.annotation.Detainted;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.IProgressUpdate;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;

import com.cardinalstar.cubicchunks.CubicChunks;
import com.cardinalstar.cubicchunks.api.IColumn;
import com.cardinalstar.cubicchunks.api.ICube;
import com.cardinalstar.cubicchunks.api.XYZAddressable;
import com.cardinalstar.cubicchunks.api.worldgen.ISpeculativeCubeGenerator;
import com.cardinalstar.cubicchunks.api.worldgen.IColumnIntervalGenerator;
import com.cardinalstar.cubicchunks.api.world.ColumnIntervalManifest;
import com.cardinalstar.cubicchunks.api.world.LodColumnSnapshot;
import com.cardinalstar.cubicchunks.api.world.LodSource;
import com.cardinalstar.cubicchunks.api.world.StableColumnSnapshot;
import com.cardinalstar.cubicchunks.api.LoadedColumnSnapshot;
import com.cardinalstar.cubicchunks.api.CCAPI;
import com.cardinalstar.cubicchunks.api.worldgen.ISpeculativeColumnGenerator;
import com.cardinalstar.cubicchunks.api.worldgen.SpeculativeColumnRequest;
import com.cardinalstar.cubicchunks.api.worldgen.DecorationDetail;
import com.cardinalstar.cubicchunks.api.worldgen.ISpeculativeCubeGenerator.SpeculativeCubeHint;
import com.cardinalstar.cubicchunks.api.worldgen.IWorldGenerator;
import com.cardinalstar.cubicchunks.debug.CCProfiler;
import com.cardinalstar.cubicchunks.server.chunkio.CubeInitLevel;
import com.cardinalstar.cubicchunks.server.chunkio.CubeLoaderCallback;
import com.cardinalstar.cubicchunks.server.chunkio.CubeLoaderServer;
import com.cardinalstar.cubicchunks.server.chunkio.ICubeLoader;
import com.cardinalstar.cubicchunks.util.CubePos;
import com.cardinalstar.cubicchunks.util.XZAddressable;
import com.cardinalstar.cubicchunks.world.api.ICubeProviderServer;
import com.cardinalstar.cubicchunks.world.column.EmptyColumn;
import com.cardinalstar.cubicchunks.world.ICubicWorld;
import com.cardinalstar.cubicchunks.world.cube.BlankCube;
import com.cardinalstar.cubicchunks.world.cube.Cube;
import com.cardinalstar.cubicchunks.world.cube.ICubeProviderInternal;
import com.cardinalstar.cubicchunks.world.savedata.WorldFormatSavedData;
import com.google.common.collect.ListMultimap;
import com.google.common.collect.MultimapBuilder;

import it.unimi.dsi.fastutil.ints.Int2ObjectRBTreeMap;
import it.unimi.dsi.fastutil.ints.IntComparator;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import lombok.Getter;
import lombok.Setter;

/**
 * This is CubicChunks equivalent of ChunkProviderServer, it loads and unloads Cubes and Columns.
 * <p>
 * There are a few necessary changes to the way vanilla methods work:
 * * Because loading a Chunk (Column) doesn't make much sense with CubicChunks,
 * all methods that load Chunks, actually load an empry column with no blocks in it
 * (there may be some entities that are not in any Cube yet).
 * * dropChunk method is not supported. Columns are unloaded automatically when the last cube is unloaded
 */
@ParametersAreNonnullByDefault
public class CubeProviderServer extends ChunkProviderServer
    implements ICubeProviderServer, ICubeProviderInternal.Server {

    @Nonnull
    private final EmptyColumn emptyColumn;
    @Nonnull
    private final BlankCube emptyCube;

    @Nonnull
    private final WorldServer worldServer;
    @Nonnull
    private final CubeLoaderServer cubeLoader;

    // @Nonnull private final CubePrimer cubePrimer;
    @Nonnull
    private final IWorldGenerator worldGenerator;
    private final LodSource lodSource;
    @Nonnull
    private final Profiler profiler;

    private final Map<ChunkCoordIntPair, EagerCubeLoadContainer> eagerLoads = new Object2ObjectOpenHashMap<>();
    private final List<ChunkCoordIntPair> eagerLoadOrder = new ArrayList<>();

    private static final int MIN_NS_SPENT_LOADING = 10_000_000;

    private int loadedColumns, loadedCubes;
    private long lastTickEnd = 0, loadTimeAccumulator;

    public LodSource getLodSource() {
        return lodSource;
    }

    public IWorldGenerator getWorldGenerator() {
        return worldGenerator;
    }


    private final ListMultimap<ChunkCoordIntPair, Runnable> pendingAsyncChunkLoads = MultimapBuilder.hashKeys()
        .arrayListValues()
        .build();

    private final ObjectLinkedOpenHashSet<CubeLoaderCallback> callbacks = new ObjectLinkedOpenHashSet<>();

    public CubeProviderServer(WorldServer worldServer, IChunkLoader chunkLoader, IWorldGenerator worldGenerator,
        IChunkProvider chunkGenerator) {
        super(worldServer, chunkLoader, chunkGenerator);

        this.worldGenerator = worldGenerator;
        this.lodSource = new LodSource(this);
        this.worldServer = worldServer;
        this.profiler = worldServer.theProfiler;
        try {
            Path path = worldServer.getSaveHandler()
                .getWorldDirectory()
                .toPath();

            if (worldServer.provider.getSaveFolder() != null) {
                path = path.resolve(worldServer.provider.getSaveFolder());
            }

            WorldFormatSavedData format = WorldFormatSavedData.get(worldServer);

            this.cubeLoader = new CubeLoaderServer(
                worldServer,
                format.getFormat()
                    .provideStorage(worldServer, path),
                worldGenerator,
                new LoadingCallbacks());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        this.emptyColumn = new EmptyColumn(worldServer, 0, 0);
        this.emptyCube = new BlankCube(emptyColumn);
    }

    class LoadingCallbacks implements CubeLoaderCallback {

        @Override
        public void onColumnLoaded(Chunk column) {
            long k = ChunkCoordIntPair.chunkXZ2Int(column.xPosition, column.zPosition);
            CubeProviderServer.this.loadedChunkHashMap.add(k, column);
            CubeProviderServer.this.loadedChunks.add(column);

            column.lastSaveTime = CubeProviderServer.this.worldServer.getTotalWorldTime();

            pendingAsyncChunkLoads.removeAll(new ChunkCoordIntPair(column.xPosition, column.zPosition))
                .forEach(Runnable::run);

            callbacks.forEach(c -> c.onColumnLoaded(column));

            loadedColumns++;
        }

        @Override
        public void onColumnUnloaded(Chunk column) {
            long k = ChunkCoordIntPair.chunkXZ2Int(column.xPosition, column.zPosition);
            CubeProviderServer.this.loadedChunkHashMap.remove(k);
            CubeProviderServer.this.loadedChunks.remove(column);

            callbacks.forEach(c -> c.onColumnUnloaded(column));
        }

        @Override
        public void onCubeLoaded(Cube cube) {
            callbacks.forEach(c -> c.onCubeLoaded(cube));
            loadedCubes++;
        }

        @Override
        public void onCubeGenerated(Cube cube, CubeInitLevel newLevel) {
            callbacks.forEach(c -> c.onCubeGenerated(cube, newLevel));
        }

        @Override
        public void onCubeUnloaded(Cube cube) {
            callbacks.forEach(c -> c.onCubeUnloaded(cube));
        }
    }

    private int getChunkDistanceSquared(ChunkCoordIntPair coord) {
        int min = Integer.MAX_VALUE;

        List<EntityPlayerMP> players = getPlayers();

        for (int i = 0, playersSize = players.size(); i < playersSize; i++) {
            EntityPlayerMP player = players.get(i);
            final int dX = player.chunkCoordX - coord.chunkXPos;
            final int dZ = player.chunkCoordZ - coord.chunkZPos;

            final int dist2 = dX * dX + dZ * dZ;

            if (dist2 < min) min = dist2;
        }

        return min;
    }

    private List<EntityPlayerMP> getPlayers() {
        // worldServer == null when this provider is being constructed because the field isn't set before the sorting
        // lists call this method.
        // noinspection ConstantValue
        if (worldServer == null) return Collections.emptyList();

        // noinspection unchecked
        return (List<EntityPlayerMP>) (List<?>) worldServer.playerEntities;
    }

    @Override
    @Detainted
    public void unloadChunksIfNotNearSpawn(int x, int z) {
        // ignore, ChunkGc unloads cubes
    }

    @Override
    @Detainted
    public void unloadAllChunks() {
        // ignore, ChunkGc unloads cubes
    }

    /**
     * Vanilla method, returns a Chunk (Column) only of it's already loaded.
     */
    @Nullable
    @Override
    public Chunk getLoadedColumn(int columnX, int columnZ) {
        return cubeLoader.getColumn(columnX, columnZ, Requirement.GET_CACHED);
    }

    /**
     * Loads Chunk (Column) if it can be loaded from disk, or returns already loaded one.
     * Doesn't generate new Columns.
     */
    @Nullable
    @Override
    @Deprecated
    public Chunk loadChunk(int columnX, int columnZ) {
        return this.loadChunk(columnX, columnZ, null);
    }

    /**
     * Load chunk asynchronously. Currently, CubicChunks only loads synchronously.
     */
    @Nullable
    @Override
    @Deprecated
    public Chunk loadChunk(int columnX, int columnZ, @Nullable Runnable runnable) {
        if (runnable != null) {
            pendingAsyncChunkLoads.put(new ChunkCoordIntPair(columnX, columnZ), runnable);
        }

        return getColumn(columnX, columnZ, Requirement.LOAD);
    }

    /**
     * If this Column is already loaded - returns it.
     * Loads from disk if possible, otherwise generates new Column.
     */
    @Override
    public Chunk provideColumn(int cubeX, int cubeZ) {
        return getColumn(cubeX, cubeZ, Requirement.GENERATE);
    }

    @Override
    public Chunk provideChunk(int cubeX, int cubeZ) {
        return provideColumn(cubeX, cubeZ);
    }

    @Override
    public boolean saveChunks(boolean ignored, IProgressUpdate progressUpdater) {
        cubeLoader.save(true);

        return true;
    }

    @Override
    public boolean unloadQueuedChunks() {
        tick();

        // NOTE: the return value is completely ignored
        return false;
    }

    public void registerCallback(CubeLoaderCallback callback) {
        this.callbacks.add(callback);
    }

    public void removeCallback(CubeLoaderCallback callback) {
        this.callbacks.remove(callback);
    }

    public void tick() {
        getCubeLoader().setNow(worldObj.getTotalWorldTime());

        doEagerLoading();
    }

    private void doEagerLoading() {
        doEagerLoadingUntil(System.nanoTime() + MIN_NS_SPENT_LOADING);
    }

    /**
     * Processes eager requests until the supplied monotonic deadline. This is also used by the server's idle-time
     * loader: normal world ticking guarantees the usual 10 ms pass, then otherwise-unused sleep time may extend it.
     */
    public void doEagerLoadingUntil(long deadlineNanos) {
        profiler.startSection("Eager object sorting");

        // TODO: make this faster
        eagerLoadOrder.sort(
            Comparator.comparingInt(this::getChunkDistanceSquared)
                .reversed());

        profiler.endStartSection("Eager object loading");

        long start = System.nanoTime();
        boolean minimumPass = deadlineNanos - start <= MIN_NS_SPENT_LOADING;

        int processed = 0;
        int startCols = eagerLoadOrder.size();

        while (System.nanoTime() < deadlineNanos && !eagerLoadOrder.isEmpty()) {
            ChunkCoordIntPair coord = eagerLoadOrder.get(eagerLoadOrder.size() - 1);

            EagerCubeLoadContainer container = eagerLoads.get(coord);

            if (container == null) {
                eagerLoads.remove(coord);
                eagerLoadOrder.remove(eagerLoadOrder.size() - 1);
                continue;
            }

            Iterator<EagerCubeLoadRequest> cubeIter = container.cubes.values()
                .iterator();

            while (System.nanoTime() < deadlineNanos && cubeIter.hasNext()) {
                EagerCubeLoadRequest request = cubeIter.next();

                cubeIter.remove();
                request.completed = true;

                processed++;

                if (request.isCancelled()) {
                    notifyPlayerRequestCompleted(request);
                    continue;
                }

                if (request.getY() < (((ICubicWorld) worldServer).getMinHeight() >> 4)
                    || request.getY() > ((((ICubicWorld) worldServer).getMaxHeight() - 1) >> 4)) {
                    notifyPlayerRequestCompleted(request);
                    continue;
                }

                if (request.provenance == EagerLoadProvenance.PLAYER_VIEW && request.effort == Requirement.GENERATE
                    && worldGenerator instanceof ISpeculativeCubeGenerator speculative) {
                    SpeculativeCubeHint hint = speculative
                        .classifyCube(request.pos.getX(), request.pos.getY(), request.pos.getZ());
                    CCProfiler.recordClassification(hint);
                    ((CubicPlayerManager) worldServer.getPlayerManager())
                        .onSpeculativeCubeClassified(request.pos, hint);
                    notifyPlayerRequestCompleted(request);
                    continue;
                }

                cubeLoader.pauseLoadCalls();

                CCProfiler.recordEagerLoadAttempt();

                Cube cube = cubeLoader
                    .getCube(request.pos.getX(), request.pos.getY(), request.pos.getZ(), request.effort);

                cubeLoader.unpauseLoadCalls();

                CubeInitLevel actual = cube == null ? CubeInitLevel.None : cube.getInitLevel();
                CubeInitLevel wanted = CubeInitLevel.fromRequirement(request.effort);

                if (actual.ordinal() < wanted.ordinal()) {
                    CubicChunks.LOGGER.error(
                        "Could not init cube {},{},{} for eager request (wanted {}, returned {})",
                        request.pos.getX(),
                        request.pos.getY(),
                        request.pos.getZ(),
                        wanted,
                        actual);
                }
                notifyPlayerRequestCompleted(request);
            }

            if (container.cubes.isEmpty()) {
                eagerLoads.remove(coord);
                eagerLoadOrder.remove(eagerLoadOrder.size() - 1);
            } else {
                break;
            }
        }

        long end = System.nanoTime();
        long delta = end - start;

        CCProfiler.recordEagerPass(delta, processed, eagerLoadOrder.size(), startCols);

        loadTimeAccumulator += delta;

        if ((loadedColumns > 0 || loadedCubes > 0) && (end - lastTickEnd) > 10e9) {
            double colPerSecPrecise = loadedColumns / (double) loadTimeAccumulator;
            double colPerSecReal = loadedColumns / (double) (end - lastTickEnd);

            double cubePerSecPrecise = loadedCubes / (double) loadTimeAccumulator;
            double cubePerSecReal = loadedCubes / (double) (end - lastTickEnd);

            CubicChunks.LOGGER.info(
                "Columns per second: {} (precise: {}). Cubes per second: {} (precise: {}).",
                String.format("%,.2f", colPerSecReal * 1e9),
                String.format("%,.2f", colPerSecPrecise * 1e9),
                String.format("%,.2f", cubePerSecReal * 1e9),
                String.format("%,.2f", cubePerSecPrecise * 1e9));

            loadedColumns = 0;
            loadedCubes = 0;
            lastTickEnd = end;
            loadTimeAccumulator = 0;
        }

        if (minimumPass && delta > MIN_NS_SPENT_LOADING * 2) {
            CubicChunks.LOGGER.warn("Spent {} ms loading the world this tick", delta / 1e6);
        }

        if (processed > 0) {
            CubicChunks.LOGGER.trace(
                "Processed {} eager load requests this tick ({} -> {} columns)",
                processed,
                startCols,
                eagerLoadOrder.size());
        }

        profiler.endSection();
    }

    private void notifyPlayerRequestCompleted(EagerCubeLoadRequest request) {
        if (request.provenance == EagerLoadProvenance.PLAYER_VIEW)
            ((CubicPlayerManager) worldServer.getPlayerManager()).onSpeculativeRequestCompleted(request);
    }

    @Override
    public String makeString() {
        return String.format("CubeProviderServer{loader=%s}", this.cubeLoader);
    }

    @Override
    public List<BiomeGenBase.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
        return worldGenerator.getPossibleCreatures(type, x, y, z);
    }

    // getLoadedChunkCount() in ChunkProviderServer is fine - CHECKED: 1.10.2-12.18.1.2092

    @Override
    public boolean chunkExists(int cubeX, int cubeZ) {
        return cubeLoader.getColumn(cubeX, cubeZ, Requirement.GET_CACHED) != null;
    }

    // ==============================
    // =====CubicChunks methods======
    // ==============================

    @Override
    public Cube getCube(int cubeX, int cubeY, int cubeZ) {
        return getCube(cubeX, cubeY, cubeZ, Requirement.GENERATE);
    }

    @Override
    public Cube getCube(CubePos coords) {
        return getCube(coords.getX(), coords.getY(), coords.getZ());
    }

    @Nullable
    @Override
    public Cube getLoadedCube(int cubeX, int cubeY, int cubeZ) {
        return cubeLoader.getLoadedCube(cubeX, cubeY, cubeZ);
    }

    @Nullable
    @Override
    public Cube getLoadedCube(CubePos coords) {
        return getLoadedCube(coords.getX(), coords.getY(), coords.getZ());
    }

    public static class EagerCubeLoadContainer implements XZAddressable {

        public final ChunkCoordIntPair pos;

        public final Int2ObjectRBTreeMap<EagerCubeLoadRequest> cubes = new Int2ObjectRBTreeMap<>(
            IntComparator.comparingInt(i -> -i));

        public EagerCubeLoadContainer(ChunkCoordIntPair pos) {
            this.pos = pos;
        }

        public void add(EagerCubeLoadRequest request) {
            cubes.put(request.getY(), request);
        }

        @Override
        public int getX() {
            return pos.chunkXPos;
        }

        @Override
        public int getZ() {
            return pos.chunkZPos;
        }
    }

    @SuppressWarnings("unused")
    public static class EagerCubeLoadRequest implements XYZAddressable {

        public final CubePos pos;
        @Setter
        @Getter
        private Requirement effort;
        @Getter
        private final EagerLoadProvenance provenance;
        @Getter
        private boolean completed, cancelled;

        public EagerCubeLoadRequest(CubePos pos, Requirement effort) {
            this(pos, effort, EagerLoadProvenance.EXPLICIT);
        }

        public EagerCubeLoadRequest(CubePos pos, Requirement effort, EagerLoadProvenance provenance) {
            this.pos = pos;
            this.effort = effort;
            this.provenance = provenance;
        }

        public void cancel() {
            this.cancelled = true;
        }

        @Override
        public final boolean equals(Object o) {
            if (!(o instanceof EagerCubeLoadRequest that)) return false;

            return pos.equals(that.pos);
        }

        @Override
        public int hashCode() {
            return pos.hashCode();
        }

        @Override
        public String toString() {
            return "EagerCubeLoadRequest{" + "pos=" + pos + '}';
        }

        @Override
        public int getX() {
            return pos.getX();
        }

        @Override
        public int getY() {
            return pos.getY();
        }

        @Override
        public int getZ() {
            return pos.getZ();
        }
    }

    public EagerCubeLoadRequest loadCubeEagerly(int x, int y, int z, Requirement effort) {
        return loadCubeEagerly(x, y, z, effort, EagerLoadProvenance.EXPLICIT);
    }

    public EagerCubeLoadRequest loadCubeEagerlySpeculatively(int x, int y, int z, Requirement effort) {
        return loadCubeEagerly(x, y, z, effort, EagerLoadProvenance.PLAYER_VIEW);
    }

    /** Describes generator-derived vertical runs without loading a column or cube. */
    public ColumnIntervalManifest describeColumnIntervals(int x, int z, int minCubeY, int maxCubeY) {
        ColumnIntervalManifest base = worldGenerator instanceof IColumnIntervalGenerator intervals
            ? intervals.describeColumn(x, z, minCubeY, maxCubeY)
            : ColumnIntervalManifest.builder(0).add(minCubeY, maxCubeY, ColumnIntervalManifest.State.READY).build();
        Chunk loadedColumn = cubeLoader.getColumn(x, z, Requirement.GET_CACHED);
        if (loadedColumn == null) return base;

        // Overlay materialization independently of generator eligibility. Re-coalescing keeps NBT and API traffic small.
        ColumnIntervalManifest.Builder overlaid = ColumnIntervalManifest.builder(base.getPolicyRevision());
        ColumnIntervalManifest.State runState = stateAt(base, loadedColumn, minCubeY);
        int runStart = minCubeY;
        for (int y = minCubeY + 1; y <= maxCubeY; y++) {
            ColumnIntervalManifest.State next = stateAt(base, loadedColumn, y);
            if (next == runState) continue;
            overlaid.add(runStart, y - 1, runState);
            runStart = y;
            runState = next;
        }
        overlaid.add(runStart, maxCubeY, runState);
        return overlaid.build();
    }

    private static ColumnIntervalManifest.State stateAt(ColumnIntervalManifest base, Chunk column, int cubeY) {
        ICube cube = ((IColumn) column).getLoadedCube(cubeY);
        if (cube != null && cube.isInitializedToLevel(CubeInitLevel.Generated))
            return ColumnIntervalManifest.State.PRESENT;
        ColumnIntervalManifest.Interval interval = base.at(cubeY);
        return interval == null ? ColumnIntervalManifest.State.READY : interval.getState();
    }

    /** Server-thread-only atomic readiness check and snapshot. Does not load or generate anything. */
    @Nullable
    public StableColumnSnapshot snapshotStableColumn(int x, int z, int minCubeY, int maxCubeY) {
        if (minCubeY > maxCubeY) throw new IllegalArgumentException("empty interval");
        // Vanilla population writes into neighboring columns. Refuse a snapshot while any owner in that closure has
        // eager or asynchronous work which could still reach the target.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkCoordIntPair neighbor = new ChunkCoordIntPair(x + dx, z + dz);
                if (eagerLoads.containsKey(neighbor) || pendingAsyncChunkLoads.containsKey(neighbor)) return null;
            }
        }

        Chunk column = cubeLoader.getColumn(x, z, Requirement.GET_CACHED);
        if (column == null) return null;
        ColumnIntervalManifest manifest = describeColumnIntervals(x, z, minCubeY, maxCubeY);
        for (ColumnIntervalManifest.Interval interval : manifest.getIntervals()) {
            if (interval.getState() == ColumnIntervalManifest.State.PROVEN_EMPTY
                || interval.getState() == ColumnIntervalManifest.State.STRUCTURALLY_CULLED) continue;
            for (int cubeY = interval.getMinCubeY(); cubeY <= interval.getMaxCubeY(); cubeY++) {
                ICube candidate = ((IColumn) column).getLoadedCube(cubeY);
                if (!(candidate instanceof Cube cube)
                    || !cube.isInitializedToLevel(CubeInitLevel.Generated)
                    || !cube.isFullyPopulated()
                    || !cube.isInitialLightingDone()) return null;
            }
        }

        LoadedColumnSnapshot blocks = CCAPI.snapshotLoadedColumn(column);
        LodColumnSnapshot base = worldGenerator instanceof ISpeculativeColumnGenerator generator
            ? generator.generateSpeculativeColumn(new SpeculativeColumnRequest(
                x, z, minCubeY << 4, (maxCubeY << 4) + 15, DecorationDetail.COMPLETE))
            : null;
        return new StableColumnSnapshot(manifest, blocks, base, worldServer.getTotalWorldTime());
    }

    /** Queues low-priority terrain generation for a non-empty interval (for example a LOD consumer). */
    public List<EagerCubeLoadRequest> loadIntervalEagerly(int x, int z, int minCubeY, int maxCubeY) {
        ColumnIntervalManifest manifest = describeColumnIntervals(x, z, minCubeY, maxCubeY);
        List<EagerCubeLoadRequest> requests = new ArrayList<>();
        for (ColumnIntervalManifest.Interval interval : manifest.getIntervals()) {
            if (interval.getState() == ColumnIntervalManifest.State.PROVEN_EMPTY) continue;
            for (int y = interval.getMinCubeY(); y <= interval.getMaxCubeY(); y++)
                requests.add(loadCubeEagerly(x, y, z, Requirement.GENERATE, EagerLoadProvenance.LOD));
        }
        return requests;
    }

    private EagerCubeLoadRequest loadCubeEagerly(int x, int y, int z, Requirement effort,
        EagerLoadProvenance provenance) {
        CubePos pos = new CubePos(x, y, z);

        ChunkCoordIntPair coord = new ChunkCoordIntPair(x, z);

        EagerCubeLoadContainer container = eagerLoads.get(coord);

        if (container == null) {
            container = new EagerCubeLoadContainer(coord);
            eagerLoads.put(coord, container);
            eagerLoadOrder.add(coord);
        }

        EagerCubeLoadRequest request = new EagerCubeLoadRequest(pos, effort, provenance);

        container.add(request);

        cubeLoader.preloadCube(pos, CubeInitLevel.fromRequirement(effort));

        return request;
    }

    public enum EagerLoadProvenance {
        EXPLICIT,
        PLAYER_VIEW,
        LOD
    }

    @Nullable
    @Override
    public Cube getCube(int cubeX, int cubeY, int cubeZ, Requirement effort) {
        Cube cube = cubeLoader.getCube(cubeX, cubeY, cubeZ, effort);
        return cube == null ? emptyCube : cube;
    }

    @Override
    public boolean cubeExists(int cubeX, int cubeY, int cubeZ) {
        return cubeLoader.cubeExists(cubeX, cubeY, cubeZ);
    }

    @Nullable
    @Override
    public Chunk getColumn(int columnX, int columnZ, Requirement effort) {
        return cubeLoader.getColumn(columnX, columnZ, effort);
    }

    public String dumpLoadedCubes() {
        StringBuilder sb = new StringBuilder(10000).append("\n");
        for (Chunk chunk : this.loadedChunks) {
            if (chunk == null) {
                sb.append("column = null\n");
                continue;
            }
            sb.append("Column[")
                .append(chunk.xPosition)
                .append(", ")
                .append(chunk.zPosition)
                .append("] {");
            boolean isFirst = true;
            for (ICube cube : ((IColumn) chunk).getLoadedCubes()) {
                if (!isFirst) {
                    sb.append(", ");
                }
                isFirst = false;
                if (cube == null) {
                    sb.append("cube = null");
                    continue;
                }
                sb.append("Cube[")
                    .append(cube.getY())
                    .append("]");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    @Override
    @Nonnull
    public ICubeLoader getCubeLoader() {
        return cubeLoader;
    }
}
