package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.detail.*;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Canonical global analysis, immutable regional publication, lifetime bounds and versioned pits. */
public final class AdvancedRegionalChecks {
    private static final String NAME="com.owenbard.backcountry_wilds.terrain.regional.RegionalTerrainCache";
    private static final String[] FIELDS={"height","slope","curvature","flowX","flowZ","accumulation","ridge","valley","erosionPotential","depositionPotential","gullyPotential","receivingFlow"};
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static final class Cache {
        final Object cache;final Method sample,stats;
        Cache(long seed,RegionalTopography topology,int capacity)throws Exception {
            Class<?> type;
            try{type=Class.forName(NAME);}catch(ClassNotFoundException missing){throw new AssertionError("Shared immutable regional cache is not implemented",missing);}
            cache=type.getConstructor(long.class,RegionalTopography.class,int.class).newInstance(seed,topology,capacity);
            sample=type.getMethod("sampleAt",int.class,int.class);stats=type.getMethod("stats");
        }
        Object at(int x,int z)throws Exception {try{return sample.invoke(cache,x,z);}catch(InvocationTargetException e){if(e.getCause() instanceof Exception failure)throw failure;throw e;}}
        long count(String name)throws Exception {return ((Number)stats.invoke(cache).getClass().getMethod(name).invoke(stats.invoke(cache))).longValue();}
    }
    private static double value(Object sample,String name)throws Exception{return ((Number)sample.getClass().getMethod(name).invoke(sample)).doubleValue();}
    public static void main(String[] args)throws Exception {
        if(args.length==0)run();else if(args[0].equals("pits"))pits();else if(args[0].equals("forkjoin"))forkJoinWait();else cache();
    }
    public static void run()throws Exception {cache();pits();}
    private static void cache()throws Exception {
        seams();eviction();singleFlight();forkJoinWait();interruptWait();failures();performance();
        System.out.println("PASS regional canonical samples, interpolation, negative seams, reverse order, single-flight publication and bounded eviction");
    }
    private static BaseTopography valley(){return(x,z)->200+x*.015+Math.abs(z)*.11;}
    private static void seams()throws Exception {
        int[][] points={{-1025,-65},{-1024,-64},{-1023,-63},{-65,1023},{-64,1024},{-63,1025},{-1,-1},{0,0},{1,1},{1023,-1025},{1024,-1024},{1025,-1023},{65536,-65536}};
        for(long seed:new long[]{8675309,-271828,314159265}) {
            var topography=new RegionalTopography(seed,valley());var forward=new Cache(seed,topography,8);
            var reverse=new Cache(seed,new RegionalTopography(seed,valley()),8);List<Object> expected=new ArrayList<>();
            for(var point:points){var sample=forward.at(point[0],point[1]);expected.add(sample);finite(sample);}
            for(int i=points.length-1;i>=0;i--)check(expected.get(i).equals(reverse.at(points[i][0],points[i][1])),"Regional sample depends on page/cache order at "+Arrays.toString(points[i]));
            for(int x:new int[]{-1024,0,1024})for(int z:new int[]{-64,0,64}) {
                var sample=forward.at(x,z);var m=topography.metricsAt(x,z);var d=topography.sampleAt(x,z);
                exact(value(sample,"height"),topography.regionalHeightAt(x,z),"Page grid changes global height");
                exact(value(sample,"slope"),m.slope(),"Page grid changes global slope");exact(value(sample,"curvature"),m.curvature(),"Page grid changes global curvature");
                exact(value(sample,"ridge"),m.ridge(),"Page grid changes global ridge");exact(value(sample,"valley"),d.valley(),"Page grid changes global valley");
                exact(value(sample,"accumulation"),d.accumulation(),"Page grid becomes a runoff outlet");
                exact(value(sample,"flowX"),d.flowX(),"Page grid changes global flowX");exact(value(sample,"flowZ"),d.flowZ(),"Page grid changes global flowZ");
                exact(value(sample,"erosionPotential"),d.erosionPotential(),"Page grid changes erosion");exact(value(sample,"gullyPotential"),d.gullyPotential(),"Page grid changes gullies");exact(value(sample,"receivingFlow"),d.receivingFlow(),"Page grid changes receiving flow");
            }
            Object a=forward.at(-1024,0),b=forward.at(-960,0),c=forward.at(-1024,64),d=forward.at(-960,64),middle=forward.at(-992,32);
            for(String field:FIELDS) {
                double averaged=(value(a,field)+value(b,field)+value(c,field)+value(d,field))/4;
                check(Math.abs(value(middle,field)-averaged)<1e-10,"Regional field is not interpolated: "+field);
            }
            for(int z:new int[]{-65,-1,63}) {
                check(Math.abs(value(forward.at(-1024,z),"height")-value(forward.at(-1025,z),"height"))<1,"Negative page seam jumps");
                check(Math.abs(value(forward.at(-1023,z),"height")-value(forward.at(-1024,z),"height"))<1,"Positive side of negative page seam jumps");
            }
        }
    }
    private static void finite(Object sample)throws Exception {
        for(String field:FIELDS)check(Double.isFinite(value(sample,field)),"Non-finite regional field "+field);
        for(String field:new String[]{"ridge","valley","erosionPotential","depositionPotential","gullyPotential","receivingFlow"})check(value(sample,field)>=0&&value(sample,field)<=1,"Potential outside 0..1: "+field);
    }
    private static void exact(double actual,double expected,String message){check(Double.doubleToLongBits(actual)==Double.doubleToLongBits(expected),message+": "+actual+" / "+expected);}
    private static void eviction()throws Exception {
        var cache=new Cache(42,new RegionalTopography(42,valley()),2);Object original=cache.at(-17,-33);
        cache.at(2048,17);cache.at(-17,-33);cache.at(4096,17);
        check(cache.count("builds")==3&&cache.count("cachedRegions")==2&&cache.count("evictions")==1,"Ready-region capacity/eviction counters are wrong");
        cache.at(-17,-33);check(cache.count("builds")==3,"Access-order LRU evicted the recently used page");
        cache.at(2048,17);check(cache.count("builds")==4&&cache.count("evictions")==2,"Evicted page did not reconstruct");
        check(original.equals(cache.at(-17,-33)),"Rebuilt/retained immutable page changed values");
        check(cache.count("hits")+cache.count("misses")==7,"Hit/miss counters do not describe every request");
    }
    private static void singleFlight()throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var first=new AtomicBoolean(true);
        BaseTopography source=(x,z)->{
            if(first.compareAndSet(true,false)){entered.countDown();try{if(!release.await(20,TimeUnit.SECONDS))throw new AssertionError("Regional builder was not released");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}}
            return 200+x*.015;
        };
        var cache=new Cache(42,new RegionalTopography(42,source),4);var executor=Executors.newFixedThreadPool(9);var start=new CountDownLatch(1);
        try {
            List<Future<Object>> same=new ArrayList<>();for(int i=0;i<8;i++)same.add(executor.submit(()->{start.await();return cache.at(-17,-33);}));start.countDown();
            check(entered.await(10,TimeUnit.SECONDS),"Cold regional builder did not start");
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(cache.count("misses")<8&&System.nanoTime()<deadline)Thread.sleep(1);
            check(cache.count("misses")==8&&cache.count("builds")==0&&cache.count("cachedRegions")==0,"Incomplete page was published / same-page joins were not counted");
            // A different page must complete while the first page's analysis is suspended.
            var other=executor.submit(()->cache.at(4096,33));finite(other.get(20,TimeUnit.SECONDS));
            check(cache.count("builds")==1,"Regional computation holds the cache lock");release.countDown();Object expected=same.getFirst().get(20,TimeUnit.SECONDS);
            for(var future:same)check(expected.equals(future.get(20,TimeUnit.SECONDS)),"Concurrent consumers saw different/partial pages");
            check(cache.count("builds")==2&&cache.count("cachedRegions")==2,"Same cold page was constructed more than once");
        }finally {release.countDown();executor.shutdownNow();check(executor.awaitTermination(10,TimeUnit.SECONDS),"Regional workers did not stop");}
    }
    private static void failures()throws Exception {
        var broken=new AtomicBoolean(true);var cache=new Cache(42,new RegionalTopography(42,(x,z)->{if(broken.get())throw new IllegalStateException("controlled region failure");return 100;}),2);
        try{cache.at(-1,-1);throw new AssertionError("Broken region builder succeeded");}catch(IllegalStateException expected){check(expected.getMessage().equals("controlled region failure"),"Region failure lost its cause");}
        check(cache.count("cachedRegions")==0&&cache.count("builds")==0,"Failed page was published");broken.set(false);finite(cache.at(-1,-1));
        check(cache.count("builds")==1&&cache.count("misses")==2,"Failed single-flight record prevents retry");
    }
    private static void forkJoinWait()throws Exception {
        var building=new CountDownLatch(1);var release=new CountDownLatch(1);var first=new AtomicBoolean(true);
        BaseTopography source=(x,z)->{
            if(first.compareAndSet(true,false)){building.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new AssertionError("Blocked builder timed out");}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new AssertionError(interrupted);}}
            return 100;
        };
        var cache=new Cache(42,new RegionalTopography(42,source),2);var builder=Executors.newSingleThreadExecutor();
        var pool=new ForkJoinPool(1);var columns=new BoundedCache<Integer>(8);var queued=new CountDownLatch(1);var nestedEntered=new CountDownLatch(1);
        var factoryThread=new AtomicReference<Thread>();var insideFactory=new AtomicBoolean();var reentered=new AtomicBoolean();
        var nested=new AtomicReference<CompletableFuture<Void>>();
        try {
            var built=builder.submit(()->cache.at(1,1));check(building.await(5,TimeUnit.SECONDS),"Controlled page builder did not start");
            var waiter=CompletableFuture.supplyAsync(()->columns.get(0,0,key->{
                factoryThread.set(Thread.currentThread());insideFactory.set(true);
                nested.set(CompletableFuture.runAsync(()->{
                    if(Thread.currentThread()==factoryThread.get()&&insideFactory.get())reentered.set(true);
                    columns.get(1,0,k->2);nestedEntered.countDown();
                },pool));queued.countDown();
                try{cache.at(1,1);return 1;}catch(Exception failure){throw new CompletionException(failure);}finally{insideFactory.set(false);}
            }),pool);
            check(queued.await(5,TimeUnit.SECONDS),"ForkJoin waiter did not enqueue controlled asynchronous work");
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(cache.count("misses")<2&&System.nanoTime()<deadline)Thread.sleep(1);
            check(cache.count("misses")==2,"ForkJoin waiter did not join the cold page");
            boolean nestedBeforePublication=nestedEntered.await(100,TimeUnit.MILLISECONDS);
            release.countDown();finite(built.get(5,TimeUnit.SECONDS));
            try{check(waiter.get(5,TimeUnit.SECONDS)==1,"Waiting cache factory changed its result");}
            catch(ExecutionException failure){throw new AssertionError("Regional wait re-entered worker-local cache factory; original cause="+failure.getCause(),failure);}
            nested.get().get(5,TimeUnit.SECONDS);
            check(!nestedBeforePublication&&!reentered.get(),"Regional page wait executes unrelated ForkJoin tasks inside a worker-local cache factory");
            check(cache.count("builds")==1,"ForkJoin contention duplicated the cold page");
            System.out.println("PASS ForkJoin regional wait preserves worker-local factory isolation and single-flight publication");
        }finally{release.countDown();builder.shutdownNow();pool.shutdownNow();check(builder.awaitTermination(5,TimeUnit.SECONDS)&&pool.awaitTermination(5,TimeUnit.SECONDS),"ForkJoin regression workers did not stop");}
    }
    private static void interruptWait()throws Exception {
        var building=new CountDownLatch(1);var release=new CountDownLatch(1);var first=new AtomicBoolean(true);
        var cache=new Cache(42,new RegionalTopography(42,(x,z)->{
            if(first.compareAndSet(true,false)){building.countDown();try{if(!release.await(5,TimeUnit.SECONDS))throw new AssertionError("Interrupt fixture builder timed out");}catch(InterruptedException failure){Thread.currentThread().interrupt();throw new AssertionError(failure);}}
            return 100;
        }),2);var workers=Executors.newFixedThreadPool(2);
        try {
            var built=workers.submit(()->cache.at(1,1));check(building.await(5,TimeUnit.SECONDS),"Interrupt fixture builder did not start");
            var waited=workers.submit(()->{Thread.currentThread().interrupt();var result=cache.at(1,1);check(Thread.currentThread().isInterrupted(),"Regional wait lost the incoming interrupt flag");return result;});
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(cache.count("misses")<2&&System.nanoTime()<deadline)Thread.sleep(1);
            check(cache.count("misses")==2&&!waited.isDone(),"Incoming interruption bypassed an incomplete regional page");
            release.countDown();check(built.get(5,TimeUnit.SECONDS).equals(waited.get(5,TimeUnit.SECONDS)),"Interrupted waiter saw different page values");
            check(cache.count("builds")==1,"Interrupted waiter duplicated its page");
        }finally{release.countDown();workers.shutdownNow();check(workers.awaitTermination(5,TimeUnit.SECONDS),"Interrupt fixture workers did not stop");}
    }
    private static void performance()throws Exception {
        for(boolean tiny:new boolean[]{false,true}) {
            var reads=new AtomicLong();BaseTopography source=(x,z)->{reads.incrementAndGet();return 200+x*.015+Math.abs(z)*.11;};
            var cache=new Cache(42,tiny?breached(42,source):new RegionalTopography(42,source),2);
            long cold=System.nanoTime();cache.at(1,1);cold=System.nanoTime()-cold;long before=reads.get();long hot=System.nanoTime();
            for(int i=0;i<4096;i++)cache.at(i%1024,(i*7)%1024);hot=System.nanoTime()-hot;
            check(reads.get()==before&&cache.count("builds")==1&&cache.count("hits")==4096,"Hot regional columns recompute the graph");
            System.out.println("REGIONAL COST synthetic valley tiny="+tiny+" coldMs="+cold/1e6+" hot4096Ms="+hot/1e6+" macroReads="+before+" retainedPages="+cache.count("cachedRegions")+" (hot timing includes reflection)");
        }
        var flat=new Cache(42,new RegionalTopography(42,(x,z)->100),1);check(value(flat.at(15,31),"depositionPotential")==0,"Flat reservoir invents receiving deposits");
    }
    private static RegionalTopography breached(long seed,BaseTopography source)throws Exception {
        try{return RegionalTopography.class.getConstructor(long.class,BaseTopography.class,boolean.class).newInstance(seed,source,true);}
        catch(NoSuchMethodException missing){throw new AssertionError("Revisioned globally determined tiny-pit handling is not implemented",missing);}
    }
    private static void pits()throws Exception {
        // A narrow face-noise notch at a known seed-42 sample site creates a real
        // one-cell raw sink; its two-step outlet lies below the original pit floor.
        BaseTopography shallow=(x,z)->200+x*.01-((x==-20&&z==-20)?6:0);
        var old=new RegionalTopography(42,shallow);var corrected=breached(42,shallow);int fixed=0;
        check(old.linkAt(0,0).sink(),"Controlled shallow pit fixture is vacuous");
        for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++) {
            var before=old.linkAt(gx,gz);var after=corrected.linkAt(gx,gz);
            if(before.sink()&&!after.sink()) {fixed++;check(after.start().height()-before.start().height()<=3.0000001,"Tiny-pit correction exceeded its bounded spill height");}
            check(after.sink()||after.end().height()<after.start().height(),"Corrected graph climbs or cycles");
        }
        check(fixed>0,"Controlled tiny artificial pit still traps downhill drainage");
        BaseTopography deep=(x,z)->200+x*.01-((x==-20&&z==-20)?100:0);
        var deepOld=new RegionalTopography(42,deep);var deepNew=breached(42,deep);int preserved=0;
        for(int gx=-3;gx<=3;gx++)for(int gz=-3;gz<=3;gz++)if(deepOld.linkAt(gx,gz).sink()) {
            double bottom=deepOld.nodeAt(gx,gz).height(),spill=Double.POSITIVE_INFINITY;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(dx!=0||dz!=0)spill=Math.min(spill,deepOld.nodeAt(gx+dx,gz+dz).height());
            if(spill-bottom>3){check(deepNew.nodeAt(gx,gz).equals(deepOld.nodeAt(gx,gz))&&deepNew.linkAt(gx,gz).sink(),"Meaningful deep basin was breached");preserved++;}
        }
        check(preserved>0,"Controlled deep-basin preservation fixture is vacuous");
        BaseTopography closed=(x,z)->200+x*.01-((x==-20&&z==-20)?9:0);
        var closedOld=new RegionalTopography(42,closed);var closedNew=breached(42,closed);
        check(closedOld.linkAt(0,0).sink()&&closedNew.nodeAt(0,0).equals(closedOld.nodeAt(0,0)),"Shallow basin without a bounded lower outlet was breached");
        var flat=breached(42,(x,z)->100);for(int gx=-2;gx<=2;gx++)for(int gz=-2;gz<=2;gz++){check(flat.linkAt(gx,gz).sink(),"Flat reservoir was turned into an outlet");exact(flat.nodeAt(gx,gz).height(),100,"Flat reservoir plane moved");}
        // The explicit disabled option remains bit-exact with the old two-argument path.
        var disabled=RegionalTopography.class.getConstructor(long.class,BaseTopography.class,boolean.class).newInstance(42,shallow,false);
        for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++)check(old.nodeAt(gx,gz).equals(((RegionalTopography)disabled).nodeAt(gx,gz))&&old.linkAt(gx,gz).equals(((RegionalTopography)disabled).linkAt(gx,gz)),"Disabled tiny-pit option changes legacy graph");
        var reverse=breached(42,shallow);for(int gx=4;gx>=-4;gx--)for(int gz=4;gz>=-4;gz--)check(corrected.nodeAt(gx,gz).equals(reverse.nodeAt(gx,gz))&&corrected.linkAt(gx,gz).equals(reverse.linkAt(gx,gz)),"Tiny-pit potential depends on query order");
        var concurrent=breached(42,shallow);var workers=Executors.newFixedThreadPool(4);
        try {
            List<Future<?>> results=new ArrayList<>();
            for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++) {
                int x=gx,z=gz;results.add(workers.submit(()->check(corrected.nodeAt(x,z).equals(concurrent.nodeAt(x,z))&&corrected.linkAt(x,z).equals(concurrent.linkAt(x,z)),"Concurrent raw-pit graph changes potential")));
            }
            for(var result:results)result.get(10,TimeUnit.SECONDS);
        }finally{workers.shutdownNow();check(workers.awaitTermination(10,TimeUnit.SECONDS),"Tiny-pit workers did not stop");}
        System.out.println("PASS bounded tiny-pit handling fixed="+fixed+" deeperBasins="+preserved+", flat reservoirs, strict descent, legacy disabled exact, reverse and concurrent sampling");
    }
}
