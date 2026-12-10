package com.cardinalstar.cubicchunks.api.worldgen;

import com.cardinalstar.cubicchunks.api.world.ChunkPreview;

/** Optional detached generation of run-backed or dense terrain with decoration. */
public interface IChunkPreviewGenerator extends ISpeculativeColumnGenerator {

    ChunkPreview<?, ?> previewChunk(ChunkPreviewRequest request);
}
