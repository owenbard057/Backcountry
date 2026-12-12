package com.owenbard.backcountry_wilds.terrain.regional;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.detail.RegionalTopography;
import java.util.*;
import java.util.concurrent.CountDownLatch;

/** Shared immutable pages of the global graph; page boundaries never define drainage outlets. */
public final class RegionalTerrainCache {
    public static final int REGION_SIZE=1024,GRID_SPACING=64,DEFAULT_CAPACITY=32;
    private static final int CELLS=REGION_SIZE/GRID_SPACING,VERTICES=CELLS+1;
    public record Sample(double height,double slope,double curvature,double flowX,double flowZ,double accumulation,
                         double ridge,double valley,double erosionPotential,double depositionPotential,
                         double gullyPotential,double receivingFlow) {}
    /** Misses include callers joining an already-running build; builds count completed pages. */
    public record Stats(long builds,long hits,long misses,long evictions,int cachedRegions) {}
    // Array ownership stays private: construction finishes before a page is published.
    private record Page(Sample[] grid) {}
    private static final class Flight {
        final CountDownLatch done=new CountDownLatch(1);
        private Page result;
        private Throwable failure;
        void complete(Page result,Throwable failure){this.result=result;this.failure=failure;done.countDown();}
        Page await() {
            boolean interrupted=false;
            try {
                for(;;)try{done.await();break;}catch(InterruptedException ignored){interrupted=true;}
                if(failure!=null)throw propagate(failure);
                return result;
            }finally{if(interrupted)Thread.currentThread().interrupt();}
        }
    }
    private final long seed;
    private final RegionalTopography topography;
    private final int capacity;
    private final Object lock=new Object();
    private final LinkedHashMap<Long,Page> ready=new LinkedHashMap<>(DEFAULT_CAPACITY,.75f,true);
    private final Map<Long,Flight> pending=new HashMap<>();
    private long builds,hits,misses,evictions;

    public RegionalTerrainCache(long seed,RegionalTopography topography){this(seed,topography,DEFAULT_CAPACITY);}
    public RegionalTerrainCache(long seed,RegionalTopography topography,int capacity) {
        if(capacity<1)throw new IllegalArgumentException("Regional cache capacity must be positive");
        this.seed=seed;this.topography=Objects.requireNonNull(topography,"topography");this.capacity=capacity;
    }
    public long seed(){return seed;}
    public Stats stats(){synchronized(lock){return new Stats(builds,hits,misses,evictions,ready.size());}}
    public Sample sampleAt(int x,int z) {
        int rx=Math.floorDiv(x,REGION_SIZE),rz=Math.floorDiv(z,REGION_SIZE);
        var page=page(rx,rz);int px=Math.floorMod(x,REGION_SIZE),pz=Math.floorMod(z,REGION_SIZE);
        int gx=px/GRID_SPACING,gz=pz/GRID_SPACING;double tx=(px%GRID_SPACING)/(double)GRID_SPACING,tz=(pz%GRID_SPACING)/(double)GRID_SPACING;
        var a=page.grid[gz*VERTICES+gx];if(tx==0&&tz==0)return a;
        var b=page.grid[gz*VERTICES+gx+1];var c=page.grid[(gz+1)*VERTICES+gx];var d=page.grid[(gz+1)*VERTICES+gx+1];
        return new Sample(blend(a.height,b.height,c.height,d.height,tx,tz),blend(a.slope,b.slope,c.slope,d.slope,tx,tz),
            blend(a.curvature,b.curvature,c.curvature,d.curvature,tx,tz),blend(a.flowX,b.flowX,c.flowX,d.flowX,tx,tz),
            blend(a.flowZ,b.flowZ,c.flowZ,d.flowZ,tx,tz),blend(a.accumulation,b.accumulation,c.accumulation,d.accumulation,tx,tz),
            blend(a.ridge,b.ridge,c.ridge,d.ridge,tx,tz),blend(a.valley,b.valley,c.valley,d.valley,tx,tz),
            blend(a.erosionPotential,b.erosionPotential,c.erosionPotential,d.erosionPotential,tx,tz),
            blend(a.depositionPotential,b.depositionPotential,c.depositionPotential,d.depositionPotential,tx,tz),
            blend(a.gullyPotential,b.gullyPotential,c.gullyPotential,d.gullyPotential,tx,tz),
            blend(a.receivingFlow,b.receivingFlow,c.receivingFlow,d.receivingFlow,tx,tz));
    }
    private Page page(int rx,int rz) {
        long key=Hash64.mix(((long)rx<<32)^(rz&0xffffffffL));Flight flight;boolean builder=false;
        synchronized(lock) {
            var page=ready.get(key);if(page!=null){hits++;return page;}
            misses++;flight=pending.get(key);
            if(flight==null){flight=new Flight();pending.put(key,flight);builder=true;}
        }
        if(builder) {
            try {
                var page=build(rx,rz);
                synchronized(lock) {
                    ready.put(key,page);builds++;
                    while(ready.size()>capacity){var eldest=ready.entrySet().iterator();eldest.next();eldest.remove();evictions++;}
                    pending.remove(key);
                }
                flight.complete(page,null);return page;
            }catch(Throwable failure) {
                synchronized(lock){pending.remove(key);}
                flight.complete(null,failure);throw propagate(failure);
            }
        }
        // Builds are synchronous CPU-only H0 work, independent of queued chunk futures.
        // CompletableFuture.join helps async tasks on ForkJoin workers, re-entering their
        // active thread-local cache factories. A latch waits without running unrelated work.
        return flight.await();
    }
    private Page build(int rx,int rz) {
        int x=Math.multiplyExact(rx,REGION_SIZE),z=Math.multiplyExact(rz,REGION_SIZE);var grid=new Sample[VERTICES*VERTICES];
        for(int gz=0;gz<VERTICES;gz++)for(int gx=0;gx<VERTICES;gx++) {
            int px=Math.addExact(x,gx*GRID_SPACING),pz=Math.addExact(z,gz*GRID_SPACING);
            var m=topography.metricsAt(px,pz);var d=topography.sampleAt(px,pz);
            double deposition=m.valley()*d.valley()*d.receivingFlow()*(1-Math.clamp(m.slope()/.5,0,1));
            var sample=new Sample(topography.regionalHeightAt(px,pz),m.slope(),m.curvature(),d.flowX(),d.flowZ(),d.accumulation(),
                m.ridge(),d.valley(),d.erosionPotential(),deposition,d.gullyPotential(),d.receivingFlow());
            if(!finite(sample))throw new IllegalArgumentException("Non-finite regional terrain analysis");grid[gz*VERTICES+gx]=sample;
        }
        return new Page(grid);
    }
    private static boolean finite(Sample s) {
        return Double.isFinite(s.height)&&Double.isFinite(s.slope)&&Double.isFinite(s.curvature)&&Double.isFinite(s.flowX)
            &&Double.isFinite(s.flowZ)&&Double.isFinite(s.accumulation)&&Double.isFinite(s.ridge)&&Double.isFinite(s.valley)
            &&Double.isFinite(s.erosionPotential)&&Double.isFinite(s.depositionPotential)&&Double.isFinite(s.gullyPotential)&&Double.isFinite(s.receivingFlow);
    }
    private static RuntimeException propagate(Throwable failure) {
        if(failure instanceof RuntimeException runtime)return runtime;if(failure instanceof Error error)throw error;
        return new IllegalStateException("Regional terrain construction failed",failure);
    }
    private static double blend(double a,double b,double c,double d,double x,double z){return(a+(b-a)*x)*(1-z)+(c+(d-c)*x)*z;}
}
