package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.nio.file.*;
import java.util.*;

/** Timed terrain-column sampling only: no CSV formatting, hydrology or client rendering in timers. */
final class TerrainPerformanceChecks {
    static void run() throws Exception {
        var report=new StringBuilder("province,revision,columns,cold_chunk_median_ms,cold_chunk_p95_ms,warm_chunk_median_ms,heap_delta_mib\n");
        for(String name:TerrainUpgradeChecks.PROVINCES)for(int revision=0;revision<=1;revision++) {
            // Warm the VM separately; each measured world still starts with empty worker caches.
            var warmup=new WorldgenContext(42,name,null,0,1,revision);
            for(int x=0;x<64;x++)for(int z=0;z<64;z++)warmup.terrain.sampleAt(x,z);
            System.gc();long before=usedHeap();
            var world=new WorldgenContext(8675309,name,null,0,1,revision);
            List<Double> cold=new ArrayList<>(),warm=new ArrayList<>();double checksum=0;
            for(int cz=-4;cz<4;cz++)for(int cx=-4;cx<4;cx++) {
                long start=System.nanoTime();
                for(int z=cz*16;z<cz*16+16;z++)for(int x=cx*16;x<cx*16+16;x++)checksum+=world.terrain.sampleAt(x,z).preciseElevation();
                cold.add((System.nanoTime()-start)/1e6);start=System.nanoTime();
                for(int z=cz*16;z<cz*16+16;z++)for(int x=cx*16;x<cx*16+16;x++)checksum+=world.terrain.sampleAt(x,z).preciseElevation();
                warm.add((System.nanoTime()-start)/1e6);
            }
            System.gc();double heap=(usedHeap()-before)/1048576.0;
            TerrainUpgradeChecks.check(Double.isFinite(checksum),"Non-finite measured terrain");
            cold.sort(Double::compare);warm.sort(Double::compare);
            report.append(String.format(Locale.ROOT,"%s,%d,16384,%.4f,%.4f,%.4f,%.2f%n",name,revision,cold.get(32),cold.get(60),warm.get(32),heap));
            // Keep the world reachable through the memory observation.
            TerrainUpgradeChecks.check(world.terrain.elevationAt(0,0)>0,"Measured world lost");
        }
        Files.createDirectories(Path.of("docs","terrain-upgrade-evidence"));
        Files.writeString(Path.of("docs","terrain-upgrade-evidence","terrain-throughput.csv"),report);System.out.println(report);
    }
    private static long usedHeap(){var r=Runtime.getRuntime();return r.totalMemory()-r.freeMemory();}
}
