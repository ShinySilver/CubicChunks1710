package com.cardinalstar.cubicchunks.api.world;

import java.util.Collections;

import net.minecraft.world.biome.BiomeGenBase;

import org.jetbrains.annotations.Nullable;

import com.cardinalstar.cubicchunks.api.worldgen.ChunkPreviewRequest;
import com.cardinalstar.cubicchunks.api.worldgen.DecorationDetail;
import com.cardinalstar.cubicchunks.api.worldgen.IChunkPreviewGenerator;
import com.cardinalstar.cubicchunks.api.worldgen.ISpeculativeColumnGenerator;
import com.cardinalstar.cubicchunks.api.worldgen.SpeculativeColumnRequest;
import com.cardinalstar.cubicchunks.server.CubeProviderServer;

/** LOD data for one cubic world. Preview operations never load or generate live cubes. */
public final class LodSource {

    private final CubeProviderServer provider;
    private final ISpeculativeColumnGenerator columns;

    public LodSource(CubeProviderServer provider) {
        this.provider = provider;
        var generator = provider.getWorldGenerator();
        this.columns = generator instanceof ISpeculativeColumnGenerator preview ? preview : null;
    }

    public boolean supportsPreview() {
        return columns != null;
    }

    /** Server-thread-only readiness check and immutable copy of loaded data. */
    @Nullable
    public StableColumnSnapshot captureLoadedColumn(int chunkX, int chunkZ, int minCubeY, int maxCubeY) {
        return provider.snapshotStableColumn(chunkX, chunkZ, minCubeY, maxCubeY);
    }

    /** Describes the cube interval without materializing it. */
    public ColumnIntervalManifest describeColumnIntervals(int chunkX, int chunkZ, int minCubeY, int maxCubeY) {
        return provider.describeColumnIntervals(chunkX, chunkZ, minCubeY, maxCubeY);
    }

    /** Worker-safe preview, or null when the generator does not support column previews. */
    @Nullable
    public LodColumnSnapshot previewChunkColumns(int chunkX, int chunkZ, int minY, int maxY,
        DecorationDetail detail) {
        return columns == null ? null
            : columns.generateSpeculativeColumn(new SpeculativeColumnRequest(chunkX, chunkZ, minY, maxY, detail));
    }

    /** Worker-safe preview. Older generators fall back to their full terrain snapshot. */
    @Nullable
    public ChunkPreview<?, ?> previewChunk(ChunkPreviewRequest request) {
        if (columns instanceof IChunkPreviewGenerator preview) return preview.previewChunk(request);
        LodColumnSnapshot snapshot = previewChunkColumns(request.chunkX(), request.chunkZ(), request.minY(),
            request.maxY(), request.detail());
        if (snapshot == null) return null;
        return new ChunkPreview<>(new ChunkPreview.TerrainColumns() {
            @Override
            public BiomeGenBase biomeAt(int x, int z) {
                return snapshot.getBiome(x, z);
            }

            @Override
            public LodColumnSnapshot.Run[] runsAt(int x, int z) {
                return snapshot.getColumn(x, z).getRuns();
            }
        }, (x, z) -> Collections.emptyList(), DecorationDetail.TERRAIN);
    }
}
