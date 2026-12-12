package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;

/** Actual protected H0 -> shared-page isolation probe; deliberately excludes chunks and Hydrology. */
public final class AdvancedRegionalPerformance {
    private record Counters(long builds,long hits,long misses,long evictions,int cachedRegions) {}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static long field(Object record,String name)throws Exception{return ((Number)record.getClass().getMethod(name).invoke(record)).longValue();}
    private static Counters stats(Object terrain,Method stats)throws Exception {
        var value=stats.invoke(terrain);return new Counters(field(value,"builds"),field(value,"hits"),field(value,"misses"),field(value,"evictions"),(int)field(value,"cachedRegions"));
    }
    private static long liveHeapAfterGc()throws InterruptedException {
        System.gc();Thread.sleep(25);var runtime=Runtime.getRuntime();return runtime.totalMemory()-runtime.freeMemory();
    }
    private static void report(String phase,long elapsed,Counters before,Counters after) {
        System.out.println("REGIONAL ACTUAL phase="+phase+" elapsedMs="+elapsed/1e6+" buildsDelta="+(after.builds-before.builds)
            +" hitsDelta="+(after.hits-before.hits)+" missesDelta="+(after.misses-before.misses)+" evictionsDelta="+(after.evictions-before.evictions)+" cachedRegions="+after.cachedRegions);
    }
    public static void run()throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long baselineHeap=liveHeapAfterGc();
        var world=new WorldgenContext(0,"northern_divide",null,2,2,2);
        var terrain=world.terrain;var statsMethod=terrain.getClass().getMethod("regionalStats");
        var initial=stats(terrain,statsMethod);check(initial.builds==0&&initial.cachedRegions==0,"Probe world was not cold");
        long begin=System.nanoTime();var cold=terrain.detailFieldsAt(0,0);long elapsed=System.nanoTime()-begin;
        check(Double.isFinite(cold.finalHeight()),"Cold page produced non-finite terrain");
        var afterCold=stats(terrain,statsMethod);report("cold_page_0_0",elapsed,initial,afterCold);
        check(afterCold.builds==1&&afterCold.cachedRegions==1,"First detailed column did not publish exactly one page");

        begin=System.nanoTime();double signature=0;
        // 64x64 unique columns all remain inside one 1024-block page.
        for(int z=0;z<64;z++)for(int x=0;x<64;x++)signature+=terrain.detailFieldsAt(x*16,z*16).finalHeight();
        elapsed=System.nanoTime()-begin;check(Double.isFinite(signature),"Hot page produced non-finite terrain");
        var afterHot=stats(terrain,statsMethod);report("hot_4096_same_page_columns",elapsed,afterCold,afterHot);
        check(afterHot.builds==afterCold.builds&&afterHot.cachedRegions==1,"Hot detailed columns rebuilt their shared page");

        begin=System.nanoTime();terrain.detailFieldsAt(1024,512);elapsed=System.nanoTime()-begin;
        var afterAdjacent=stats(terrain,statsMethod);report("cold_adjacent_page_1_0",elapsed,afterHot,afterAdjacent);
        check(afterAdjacent.builds==afterHot.builds+1&&afterAdjacent.cachedRegions==2,"Adjacent detailed column did not publish one new page");
        begin=System.nanoTime();terrain.detailFieldsAt(-1,512);elapsed=System.nanoTime()-begin;
        var afterNegative=stats(terrain,statsMethod);report("cold_negative_page_minus1_0",elapsed,afterAdjacent,afterNegative);
        check(afterNegative.builds==afterAdjacent.builds+1&&afterNegative.cachedRegions==3,"Negative detailed column did not publish one new page");

        // Compute reference values on the caller thread before introducing separate worker caches.
        final int count=16;double[] expected=new double[count];
        for(int i=0;i<count;i++)expected[i]=terrain.detailFieldsAt(17+i*53,31+i*47).finalHeight();
        var beforeWorkers=stats(terrain,statsMethod);var workers=Executors.newFixedThreadPool(4);var start=new CountDownLatch(1);
        begin=System.nanoTime();
        try {
            List<Future<?>> results=new ArrayList<>();
            for(int worker=0;worker<4;worker++)results.add(workers.submit(()->{
                start.await();
                for(int i=count-1;i>=0;i--){double height=terrain.detailFieldsAt(17+i*53,31+i*47).finalHeight();
                    check(Double.doubleToLongBits(height)==Double.doubleToLongBits(expected[i]),"Worker-local upstream caches changed an actual detailed column");}
                return null;
            }));
            start.countDown();for(var result:results)result.get(120,TimeUnit.SECONDS);
        }finally{start.countDown();workers.shutdownNow();check(workers.awaitTermination(10,TimeUnit.SECONDS),"Regional performance workers did not terminate");}
        elapsed=System.nanoTime()-begin;var afterWorkers=stats(terrain,statsMethod);report("four_workers_same_ready_page",elapsed,beforeWorkers,afterWorkers);
        check(afterWorkers.builds==beforeWorkers.builds&&afterWorkers.cachedRegions==3,"Different workers rebuilt already-published pages");
        check(afterWorkers.hits>=beforeWorkers.hits+4*count,"Worker-local detailed caches did not reuse shared regional pages");
        check(afterWorkers.cachedRegions<=32,"Default regional ready-cache bound was exceeded");
        long liveHeap=liveHeapAfterGc();
        System.out.println("REGIONAL ACTUAL seed=0 family=northern_divide liveWorldHeapBytes="+liveHeap+" bootstrapBaselineHeapBytes="+baselineHeap+" liveWorldDeltaBytes="+(liveHeap-baselineHeap)+" signature="+Double.toHexString(signature));
        System.out.println("PASS actual protected-H0 page isolation, negative/adjacent ownership, hot reuse and cross-worker ready-page reuse; three cold page observations only, no percentile estimate");
    }
    public static void main(String[] args)throws Exception{run();}
}
