package com.cardinalstar.cubicchunks.api.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Immutable, run-length encoded, generator-derived state for a cubic column. */
public final class ColumnIntervalManifest {

    public static final int FORMAT_VERSION = 1;
    private final int policyRevision;
    private final List<Interval> intervals;

    private ColumnIntervalManifest(int policyRevision, List<Interval> intervals) {
        this.policyRevision = policyRevision;
        this.intervals = Collections.unmodifiableList(new ArrayList<Interval>(intervals));
        validate(this.intervals);
    }

    public int getPolicyRevision() { return policyRevision; }
    public List<Interval> getIntervals() { return intervals; }

    public Interval at(int cubeY) {
        for (Interval interval : intervals) if (interval.contains(cubeY)) return interval;
        return null;
    }

    public NBTTagCompound writeToNbt() {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("Version", FORMAT_VERSION);
        root.setInteger("Policy", policyRevision);
        NBTTagList runs = new NBTTagList();
        for (Interval interval : intervals) {
            NBTTagCompound run = new NBTTagCompound();
            run.setInteger("MinY", interval.minCubeY);
            run.setInteger("MaxY", interval.maxCubeY);
            run.setByte("State", (byte) interval.state.ordinal());
            runs.appendTag(run);
        }
        root.setTag("Runs", runs);
        return root;
    }

    public static ColumnIntervalManifest readFromNbt(NBTTagCompound root) {
        if (root.getInteger("Version") != FORMAT_VERSION) throw new IllegalArgumentException("Unsupported interval manifest");
        Builder builder = builder(root.getInteger("Policy"));
        NBTTagList runs = root.getTagList("Runs", 10);
        for (int i = 0; i < runs.tagCount(); i++) {
            NBTTagCompound run = runs.getCompoundTagAt(i);
            int ordinal = run.getByte("State") & 255;
            if (ordinal >= State.values().length) throw new IllegalArgumentException("Unknown interval state " + ordinal);
            builder.add(run.getInteger("MinY"), run.getInteger("MaxY"), State.values()[ordinal]);
        }
        return builder.build();
    }

    public static Builder builder(int policyRevision) { return new Builder(policyRevision); }

    private static void validate(List<Interval> intervals) {
        int previous = Integer.MIN_VALUE;
        for (Interval interval : intervals) {
            if (interval.minCubeY > interval.maxCubeY || interval.minCubeY <= previous)
                throw new IllegalArgumentException("Intervals must be ordered, non-overlapping runs");
            previous = interval.maxCubeY;
        }
    }

    public enum State {
        /** Generator proof that this run contains only air. */
        PROVEN_EMPTY,
        /** Deterministically sealed terrain that player reachability may avoid materializing. */
        STRUCTURALLY_CULLED,
        /** The run may contain visible terrain and may be generated on request. */
        READY,
        /** Terrain data is known to exist; used when overlaying loaded or persisted cube state. */
        PRESENT
    }

    public static final class Interval {
        private final int minCubeY, maxCubeY;
        private final State state;

        private Interval(int minCubeY, int maxCubeY, State state) {
            this.minCubeY = minCubeY;
            this.maxCubeY = maxCubeY;
            this.state = state;
        }

        public int getMinCubeY() { return minCubeY; }
        public int getMaxCubeY() { return maxCubeY; }
        public State getState() { return state; }
        public boolean contains(int cubeY) { return cubeY >= minCubeY && cubeY <= maxCubeY; }

        @Override public String toString() { return minCubeY + ".." + maxCubeY + ":" + state; }
    }

    public static final class Builder {
        private final int policyRevision;
        private final List<Interval> intervals = new ArrayList<Interval>();

        private Builder(int policyRevision) { this.policyRevision = policyRevision; }

        public Builder add(int minCubeY, int maxCubeY, State state) {
            if (state == null) throw new NullPointerException("state");
            if (minCubeY > maxCubeY) throw new IllegalArgumentException("empty interval");
            if (!intervals.isEmpty()) {
                Interval last = intervals.get(intervals.size() - 1);
                if (minCubeY <= last.maxCubeY) throw new IllegalArgumentException("overlapping interval");
                if (minCubeY == last.maxCubeY + 1 && state == last.state) {
                    intervals.set(intervals.size() - 1, new Interval(last.minCubeY, maxCubeY, state));
                    return this;
                }
            }
            intervals.add(new Interval(minCubeY, maxCubeY, state));
            return this;
        }

        public ColumnIntervalManifest build() { return new ColumnIntervalManifest(policyRevision, intervals); }
    }
}
