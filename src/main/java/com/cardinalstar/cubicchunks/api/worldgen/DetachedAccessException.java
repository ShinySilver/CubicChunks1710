package com.cardinalstar.cubicchunks.api.worldgen;

/** A feature exceeded the read/write footprint it declared to CC. */
public final class DetachedAccessException extends RuntimeException {

    public DetachedAccessException(String message) {
        super(message);
    }
}
