package com.cardinalstar.cubicchunks.api.worldgen;

/** A chunk-local footprint with exclusive X/Z upper bounds and inclusive world Y bounds. */
@com.github.bsideup.jabel.Desugar
public record ChunkPreviewRequest(int chunkX, int chunkZ, int minY, int maxY,
    int minX, int maxX, int minZ, int maxZ, int step, DecorationDetail detail) {

    public ChunkPreviewRequest {
        if (minY > maxY || minX < 0 || minX >= maxX || maxX > 16 || minZ < 0 || minZ >= maxZ || maxZ > 16
            || step <= 0 || detail == null) throw new IllegalArgumentException("Invalid chunk preview request");
    }
}
