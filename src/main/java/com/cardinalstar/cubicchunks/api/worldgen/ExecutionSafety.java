package com.cardinalstar.cubicchunks.api.worldgen;

/** Scheduling guarantee declared by a feature adapter and enforced by its generation host. */
public enum ExecutionSafety {
    DETACHED_THREAD_SAFE,
    SERVER_THREAD_DETACHED,
    LIVE_WORLD_ONLY
}
