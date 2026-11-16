package com.cardinalstar.cubicchunks.api.worldgen;

import com.cardinalstar.cubicchunks.api.world.LodColumnSnapshot;

/** Optional fast path for LOD consumers. Implementations must return immutable data. */
/** @deprecated use {@link ISpeculativeColumnGenerator}; this name did not state that results are non-authoritative. */
@Deprecated
public interface IColumnLodGenerator extends ISpeculativeColumnGenerator {

    LodColumnSnapshot generateLodColumn(int columnX, int columnZ, int minimumBlockY, int maximumBlockY);

    @Override
    default LodColumnSnapshot generateSpeculativeColumn(SpeculativeColumnRequest request) {
        return generateLodColumn(request.getColumnX(), request.getColumnZ(), request.getMinimumBlockY(),
            request.getMaximumBlockY());
    }
}
