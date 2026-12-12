package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
/** Repeated fixed inputs; excludes report formatting from timers. No altered production flags. */
public final class OptimizationProbe {
    private static final String[] FAMILIES={"granite_highlands","northern_divide","red_canyon_country","great_northern_forest","meadow_plains","tropical_archipelago","cascade_wilderness","all"};
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void run(String tag)throws Exception{
        var folder=Path.of("docs/optimization-evidence");Files.createDirectories(folder);
        var csv=new StringBuilder("seed,family,cold_total_ms,cold_median_ms,cold_p95_ms,warm_median_ms,signature,regional_builds,heap_mib\n");
        boolean photoAudit=tag.startsWith("photo-audit-");
        boolean production=tag.equals("production");
        for(long seed:new long[]{42,8675309,-271828})for(String family:production||photoAudit?new String[]{"all"}:FAMILIES){
            var w=new WorldgenContext(seed,family,null,photoAudit?7:production?5:4,photoAudit?9:production?7:6,photoAudit?6:5);var cold=new ArrayList<Double>();var warm=new ArrayList<Double>();long signature=1;
            int[][] sites={{0,0},{16,0},{-16,0},{1008,512},{1024,512},{-1024,512},{2400,-2400},{2416,-2400}};
            for(var site:sites){long start=System.nanoTime();double[] expected=new double[256];int i=0;
                for(int z=site[1];z<site[1]+16;z++)for(int x=site[0];x<site[0]+16;x++)expected[i++]=w.terrain.sampleAt(x,z).preciseElevation();cold.add((System.nanoTime()-start)/1e6);
                start=System.nanoTime();i=0;for(int z=site[1];z<site[1]+16;z++)for(int x=site[0];x<site[0]+16;x++){double h=w.terrain.sampleAt(x,z).preciseElevation();check(Double.doubleToLongBits(h)==Double.doubleToLongBits(expected[i++]),"Warm cache changed terrain");signature=signature*31+Double.doubleToLongBits(h);}warm.add((System.nanoTime()-start)/1e6);
            }
            // Ready-page reuse must return identical values from other chunk workers.
            double[] expected=new double[16];for(int i=0;i<16;i++)expected[i]=w.terrain.sampleAt(i*53,31+i*47).preciseElevation();
            var pool=Executors.newFixedThreadPool(4);try{var tasks=new ArrayList<Future<?>>();for(int t=0;t<4;t++)tasks.add(pool.submit(()->{for(int i=15;i>=0;i--)check(Double.doubleToLongBits(w.terrain.sampleAt(i*53,31+i*47).preciseElevation())==Double.doubleToLongBits(expected[i]),"Cross-worker terrain mismatch");}));for(var t:tasks)t.get(120,TimeUnit.SECONDS);}finally{pool.shutdownNow();check(pool.awaitTermination(10,TimeUnit.SECONDS),"Workers did not finish");}
            double total=cold.stream().mapToDouble(Double::doubleValue).sum();cold.sort(Double::compare);warm.sort(Double::compare);System.gc();var rt=Runtime.getRuntime();double heap=(rt.totalMemory()-rt.freeMemory())/1048576.0;
            csv.append(String.format(Locale.ROOT,"%d,%s,%.4f,%.4f,%.4f,%.4f,%016x,%d,%.2f%n",seed,family,total,cold.get(4),cold.get(7),warm.get(4),signature,w.terrain.regionalStats().builds(),heap));
            System.out.println("PROBE "+tag+" seed="+seed+" family="+family+" coldTotalMs="+total+" signature="+Long.toHexString(signature));
        }
        Files.writeString(folder.resolve(tag+"-terrain.csv"),csv);System.out.println("PASS fixed-input terrain matrix, negative/page borders, warm caches and four-worker order checks");
    }
}
