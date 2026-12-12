package com.owenbard.backcountry_wilds.terrain.debug;

import java.lang.management.ManagementFactory;
import java.util.concurrent.atomic.LongAdder;

/** Opt-in counters shared by a world's density functions; disabled in normal gameplay. */
public final class TerrainDebugMetrics {
    public record Snapshot(long densityEvaluations,long heightEvaluations,long processCpuNanos,long usedHeapBytes) {}
    private final boolean enabled=Boolean.getBoolean("backcountry_wilds.profileTerrain");
    private final LongAdder density=new LongAdder(),height=new LongAdder();
    public void evaluation(boolean surfaceHeight){if(enabled)(surfaceHeight?height:density).increment();}
    public Snapshot snapshot() {
        long cpu=-1;
        if(ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean bean)cpu=bean.getProcessCpuTime();
        var runtime=Runtime.getRuntime();
        return new Snapshot(density.sum(),height.sum(),cpu,runtime.totalMemory()-runtime.freeMemory());
    }
}
