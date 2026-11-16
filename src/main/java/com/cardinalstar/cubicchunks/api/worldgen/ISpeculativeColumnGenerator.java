package com.cardinalstar.cubicchunks.api.worldgen;

import com.cardinalstar.cubicchunks.api.world.LodColumnSnapshot;

/** Pure generator preview. Results are never authoritative over a stable real-world snapshot. */
public interface ISpeculativeColumnGenerator {

    LodColumnSnapshot generateSpeculativeColumn(SpeculativeColumnRequest request);
}
