package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * Developer-only chunk generation benchmark for the current or historical Wilds preset.
 * Runs the real noise fill, surface paint, landscape decoration and crystal
 * cavern decoration on fixed chunk grids, prints per-stage timings and writes a block
 * signature per chunk, so an optimisation can be checked for identical output.
 *
 * <p>Vanilla carvers, features and structures need a live server and are not run.
 */
public final class ChunkGenBench {
    private static final long SEED=8675309;
    private static final List<String> PROVINCES=List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide",
        "tropical_archipelago","meadow_plains","cascade_wilderness","ancient_rainforest","high_plateau","appalachian_highlands");
    private static final int GRID=5;
    private record Recipe(int layout, int environment, int terrain) {
        private static final Recipe CURRENT = new Recipe(WorldgenRevisions.LAYOUT, WorldgenRevisions.ENVIRONMENT, WorldgenRevisions.TERRAIN);
        private static final Recipe LEGACY = new Recipe(8, 12, 15);
    }

    private record Area(String name,int chunkX,int chunkZ) {}
    private static final class Stages { long biomes,noise,surface,landscape,caverns; }

    private final net.minecraft.core.HolderLookup.Provider lookup=VanillaRegistries.createLookup();
    private PalettedContainerFactory containers;
    private Holder<Biome> plains;
    private final Recipe recipe;
    private final LevelHeightAccessor height;
    private final StructureManager noStructures=new StructureManager(null,null,null) {
        @Override public List<net.minecraft.world.level.levelgen.structure.StructureStart> startsForStructure(ChunkPos pos,
            java.util.function.Predicate<net.minecraft.world.level.levelgen.structure.Structure> filter) { return List.of(); }
    };

    private final IdMapper<Holder<Biome>> biomeIds=new IdMapper<>();
    private final Map<net.minecraft.resources.ResourceKey<Biome>,Holder.Reference<Biome>> modBiomes=new java.util.concurrent.ConcurrentHashMap<>();
    /** Vanilla biomes from the built-in lookup; the mod's data-pack biomes as stand-alone holders (worldgen never reads their values). */
    private final net.minecraft.core.HolderGetter<Biome> biomeGetter;

    private ChunkGenBench(Recipe recipe) {
        this.recipe=recipe;
        this.height=LevelHeightAccessor.create(BackcountryChunkGenerator.MIN_Y,BackcountryChunkGenerator.heightFor(recipe.terrain()));
        var biomes=lookup.lookupOrThrow(Registries.BIOME);
        biomes.listElements().forEach(biomeIds::add);
        var plains=biomes.getOrThrow(Biomes.PLAINS);
        biomeGetter=new net.minecraft.core.HolderGetter<>() {
            @Override public java.util.Optional<Holder.Reference<Biome>> get(net.minecraft.resources.ResourceKey<Biome> key) {
                var vanilla=biomes.get(key);
                if(vanilla.isPresent())return vanilla;
                return java.util.Optional.of(modBiomes.computeIfAbsent(key,k->{
                    var holder=Holder.Reference.createStandAlone(biomes,k);
                    try {
                        var bind=Holder.Reference.class.getDeclaredMethod("bindValue",Object.class);
                        bind.setAccessible(true);bind.invoke(holder,plains.value());
                    } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
                    synchronized(biomeIds){biomeIds.add(holder);}
                    return holder;
                }));
            }
            @Override public java.util.Optional<net.minecraft.core.HolderSet.Named<Biome>> get(net.minecraft.tags.TagKey<Biome> tag) { return biomes.get(tag); }
        };
        this.plains=plains;
        // Register every mod biome before the palette strategy fixes its id range.
        try(var files=Files.list(Path.of("src/main/resources/data/backcountry_wilds/worldgen/biome"))) {
            files.map(p->p.getFileName().toString()).filter(n->n.endsWith(".json")).sorted().forEach(n->biomeGetter.getOrThrow(
                net.minecraft.resources.ResourceKey.create(Registries.BIOME,com.owenbard.backcountry_wilds.Backcountry.id(n.substring(0,n.length()-5)))));
        } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        containers=new PalettedContainerFactory(Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY),Blocks.AIR.defaultBlockState(),null,
            Strategy.createForBiomes(biomeIds),plains,null);
    }

    private BackcountryChunkGenerator generator() {
        var generator=new BackcountryChunkGenerator(biomeGetter,lookup.lookupOrThrow(Registries.NOISE),
            lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD),"all",PROVINCES,
            recipe.layout(),recipe.environment(),recipe.terrain());
        // The generator binds its world before building vanilla structure placement, which needs
        // bound biome tags that a built-in lookup cannot provide. Structures are not benchmarked.
        try { generator.createState(lookup.lookupOrThrow(Registries.STRUCTURE_SET),null,SEED); }
        catch(UnsupportedOperationException structurePlacementNeedsTags) { generator.context(); }
        return generator;
    }

    public static void run(String tag) throws Exception {
        var bench=new ChunkGenBench(tag.endsWith("legacy") ? Recipe.LEGACY : tag.endsWith("r23") ? new Recipe(10,14,23) : tag.endsWith("r24") ? new Recipe(11,15,24) : tag.endsWith("r25") ? new Recipe(11,15,25) : tag.endsWith("r27") ? new Recipe(11,17,27) : tag.endsWith("r28") ? new Recipe(12,18,28) : Recipe.CURRENT);
        System.out.printf("CHUNKBENCH recipe=%d/%d/%d%n",bench.recipe.layout(),bench.recipe.environment(),bench.recipe.terrain());
        var areas=bench.areas();
        if(tag.startsWith("areas"))return;
        if(tag.startsWith("par")){bench.throughput(tag,areas);return;}
        if(tag.startsWith("contig")){bench.contiguous(tag);return;}
        if(tag.startsWith("mem")){bench.memory(tag);return;}
        if(tag.startsWith("rings")){bench.rings(tag);return;}
        // Warm-up pass on a separate generator so JIT state is comparable across runs.
        bench.pass(bench.generator(),areas,false);
        var stages=new Stages();
        var generator=bench.generator();
        long start=System.nanoTime();
        var signatures=bench.pass(generator,areas,true,stages);
        double wall=(System.nanoTime()-start)/1e6;
        int chunks=areas.size()*GRID*GRID;
        System.out.printf(Locale.ROOT,"CHUNKBENCH %s chunks=%d wallMs=%.0f perChunkMs=%.2f biomes=%.0f noise=%.0f surface=%.0f landscape=%.0f caverns=%.0f (ms; decoration over %d inner chunks)%n",
            tag,chunks,wall,wall/chunks,stages.biomes/1e6,stages.noise/1e6,stages.surface/1e6,stages.landscape/1e6,stages.caverns/1e6,areas.size()*(GRID-2)*(GRID-2));
        // Thread safety: four workers on a fresh generator must reproduce the serial noise and surface output.
        bench.parallelCheck(areas);
        var out=new StringBuilder();
        signatures.forEach((k,v)->out.append(k).append(' ').append(String.format("%016x",v)).append('\n'));
        long all=1;for(long v:signatures.values())all=Hash64.mix(all*31+v);
        Path folder=Path.of("build/perf");Files.createDirectories(folder);
        Files.writeString(folder.resolve("chunkbench-"+tag+".txt"),out);
        System.out.printf("CHUNKBENCH SIGNATURE %s %016x (%d chunks, written to build/perf/chunkbench-%s.txt)%n",tag,all,signatures.size(),tag);
    }

    private List<Area> areas() {
        var world=new WorldgenContext(SEED,"all",PROVINCES,recipe.layout(),recipe.environment(),recipe.terrain());
        var caverns=new CrystalCaverns(world);
        List<Area> areas=new ArrayList<>();
        // Witnesses on seed 8675309. Layout 9 shifted the mountains by several cells.
        boolean legacy=recipe.equals(Recipe.LEGACY);
        int summitX=legacy?-7740:-10246,summitZ=legacy?5386:9911;
        areas.add(new Area("summit",Math.floorDiv(summitX,16)-GRID/2,Math.floorDiv(summitZ,16)-GRID/2));
        areas.add(new Area("origin",-GRID/2,-GRID/2));
        // The first two crystal caverns found near the origin, centred on their main hall.
        int found=0;
        for(int r=0;r<6&&found<2;r++)for(int cx=-r;cx<=r&&found<2;cx++)for(int cz=-r;cz<=r&&found<2;cz++) {
            if(Math.max(Math.abs(cx),Math.abs(cz))!=r)continue;
            var cavern=caverns.cavernInCell(cx,cz);
            if(cavern.isEmpty())continue;
            areas.add(new Area("cavern"+found,Math.floorDiv(cavern.get().x(),16)-GRID/2,Math.floorDiv(cavern.get().z(),16)-GRID/2));
            found++;
        }
        // A range flank away from the main summit.
        var ranges=world.terrain.majorRanges().orElseThrow();
        outer:
        for(int gx=-3;gx<=3;gx++)for(int gz=-3;gz<=3;gz++) {
            var range=ranges.rangeForCell(gx,gz);
            if(range.isEmpty()||Math.abs(range.get().summitX()-summitX)<3000)continue;
            areas.add(new Area("range",(int)Math.floor((range.get().summitX()+400)/16)-GRID/2,(int)Math.floor(range.get().summitZ()/16)-GRID/2));
            break outer;
        }
        if (!legacy) {
            var red=world.terrain.redCanyon();
            outer:
            for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
                var place=red.placeInCell(gx,gz);
                if(place==null||!place.id().startsWith("canyon_"))continue;
                areas.add(new Area("real-canyon",Math.floorDiv(place.x(),16)-GRID/2,Math.floorDiv(place.z(),16)-GRID/2));
                break outer;
            }
        }
        for(var a:areas)System.out.println("CHUNKBENCH area "+a.name()+" chunk="+a.chunkX()+","+a.chunkZ());
        return areas;
    }

    private Map<String,Long> pass(BackcountryChunkGenerator generator,List<Area> areas,boolean record) throws Exception {
        return pass(generator,areas,record,new Stages());
    }

    private ProtoChunk noiseAndSurface(BackcountryChunkGenerator generator,int cx,int cz,Stages stages) {
        var chunk=new ProtoChunk(new ChunkPos(cx,cz),UpgradeData.EMPTY,height,containers,null);
        long t0=System.nanoTime();
        generator.createBiomes(null,Blender.empty(),noStructures,chunk).join();
        long t1=System.nanoTime();
        generator.fillFromNoise(Blender.empty(),null,noStructures,chunk).join();
        long t2=System.nanoTime();
        generator.paintSurface(chunk);
        long t3=System.nanoTime();
        stages.biomes+=t1-t0;stages.noise+=t2-t1;stages.surface+=t3-t2;
        return chunk;
    }

    private Map<String,Long> pass(BackcountryChunkGenerator generator,List<Area> areas,boolean record,Stages stages) throws Exception {
        Map<String,Long> signatures=new LinkedHashMap<>();
        for(var area:areas) {
            Map<Long,ProtoChunk> grid=new LinkedHashMap<>();
            for(int dx=0;dx<GRID;dx++)for(int dz=0;dz<GRID;dz++) {
                int cx=area.chunkX()+dx,cz=area.chunkZ()+dz;
                grid.put(ChunkPos.pack(cx,cz),noiseAndSurface(generator,cx,cz,stages));
            }
            for(int dx=1;dx<GRID-1;dx++)for(int dz=1;dz<GRID-1;dz++) {
                var chunk=grid.get(ChunkPos.pack(area.chunkX()+dx,area.chunkZ()+dz));
                var level=level(grid);
                long t0=System.nanoTime();
                generator.decorator().decorate(level,chunk);
                long t1=System.nanoTime();
                generator.caverns().decorate(level,chunk);
                long t2=System.nanoTime();
                stages.landscape+=t1-t0;stages.caverns+=t2-t1;
            }
            for(var e:grid.entrySet())signatures.put(area.name()+":"+ChunkPos.getX(e.getKey())+","+ChunkPos.getZ(e.getKey()),hash(e.getValue()));
        }
        return signatures;
    }

    /**
     * Server-like throughput: every chunk's biomes, noise and surface at once on eight workers,
     * after a serial warm-up on a separate generator. Prints wall time and a signature of the
     * noise-and-surface output, which must match between runs of any revision.
     */
    private void throughput(String tag,List<Area> areas) throws Exception {
        var warm=generator();
        for(int d=0;d<GRID;d++)noiseAndSurface(warm,areas.getFirst().chunkX()+d,areas.getFirst().chunkZ(),new Stages());
        var generator=generator();
        var pool=Executors.newFixedThreadPool(8);
        Map<Long,Long> hashes=new java.util.concurrent.ConcurrentSkipListMap<>();
        long start=System.nanoTime();
        try {
            List<Future<?>> tasks=new ArrayList<>();
            for(var area:areas)for(int dx=0;dx<GRID;dx++)for(int dz=0;dz<GRID;dz++) {
                int cx=area.chunkX()+dx,cz=area.chunkZ()+dz;
                tasks.add(pool.submit(()->hashes.put(ChunkPos.pack(cx,cz),hash(noiseAndSurface(generator,cx,cz,new Stages())))));
            }
            for(var task:tasks)task.get(900,TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        double wall=(System.nanoTime()-start)/1e6;
        long all=1;for(long v:hashes.values())all=Hash64.mix(all*31+v);
        System.out.printf(Locale.ROOT,"CHUNKBENCH THROUGHPUT %s chunks=%d workers=8 wallMs=%.0f chunksPerSecond=%.2f noiseSurfaceSignature=%016x%n",
            tag,hashes.size(),wall,hashes.size()/(wall/1000),all);
    }

    /**
 * Gameplay-like load: a contiguous 24x24 chunk square around the origin on eight workers,
 * nearest chunks first, the way a player's view distance fills in.
 */
private void contiguous(String tag) throws Exception {
    var generator=generator();
    var threads=new java.util.concurrent.CopyOnWriteArrayList<Thread>();
    var pool=Executors.newFixedThreadPool(8,task->{var t=new Thread(task);threads.add(t);return t;});
    var mx=java.lang.management.ManagementFactory.getThreadMXBean();
    int r=12;
    var order=new ArrayList<int[]>();
    for(int cx=-r;cx<r;cx++)for(int cz=-r;cz<r;cz++)order.add(new int[]{cx,cz});
    order.sort(java.util.Comparator.comparingInt(c->c[0]*c[0]+c[1]*c[1]));
    Map<Long,Long> hashes=new java.util.concurrent.ConcurrentSkipListMap<>();
    var os=(com.sun.management.OperatingSystemMXBean)java.lang.management.ManagementFactory.getOperatingSystemMXBean();long cpu0=os.getProcessCpuTime();
    long start=System.nanoTime();
    try {
        List<Future<?>> tasks=new ArrayList<>();
        for(var c:order)tasks.add(pool.submit(()->hashes.put(ChunkPos.pack(c[0],c[1]),hash(noiseAndSurface(generator,c[0],c[1],new Stages())))));
        int done=0;long firstHundred=0;
        for(var task:tasks){task.get(900,TimeUnit.SECONDS);if(++done==100)firstHundred=System.nanoTime()-start;}
        double wall=(System.nanoTime()-start)/1e6;
        long cpu=0;for(var t:threads)cpu+=Math.max(0,mx.getThreadCpuTime(t.threadId()));
        System.out.printf(Locale.ROOT,"CHUNKBENCH CPU workerCpuMs=%.0f processCpuMs=%.0f%n",cpu/1e6,(os.getProcessCpuTime()-cpu0)/1e6);
        long all=1;for(long v:hashes.values())all=Hash64.mix(all*31+v);
        System.out.printf(Locale.ROOT,"CHUNKBENCH CONTIGUOUS %s chunks=%d workers=8 first100Ms=%.0f wallMs=%.0f chunksPerSecond=%.2f signature=%016x%n",
            tag,hashes.size(),firstHundred/1e6,wall,hashes.size()/(wall/1000),all);
    } finally { pool.shutdownNow(); }
}

/**
 * Memory under a play-like load: chunk workers fill a contiguous square while, with "dh" in the
 * tag, a second pool of workers samples the surface over a wide ring the way Distant Horizons'
 * detailed LOD tiles do (one column every four blocks over 64-chunk tiles). Prints retained heap
 * after a full collection, GC time, and the largest classes.
 */
/**
 * Stronghold rings as the game computes them on every world load (ChunkGeneratorStructureState
 * .generateRingPositions: 128 biome searches of radius 112 on the worker pool), with the preferred
 * biomes of our stronghold_biased_to tag. Prints the time and a signature of the 128 positions.
 */
private void rings(String tag) throws Exception {
    var generator=generator();
    var source=generator.getBiomeSource();
    var preferred=new java.util.HashSet<Holder<Biome>>();
    var json=Files.readString(Path.of("src/main/resources/data/minecraft/tags/worldgen/biome/stronghold_biased_to.json"));
    var m=java.util.regex.Pattern.compile("backcountry_wilds:([a-z_0-9]+)").matcher(json);
    while(m.find())preferred.add(biomeGetter.getOrThrow(net.minecraft.resources.ResourceKey.create(Registries.BIOME,com.owenbard.backcountry_wilds.Backcountry.id(m.group(1)))));
    int distance=32,count=Integer.getInteger("bench.ringCount",128),spread=3;
    var random=net.minecraft.util.RandomSource.create();random.setSeed(SEED);
    double angle=random.nextDouble()*Math.PI*2;int inCircle=0,circle=0;
    int threads=Integer.getInteger("bench.ringThreads",Runtime.getRuntime().availableProcessors()-1);
    var pool=Executors.newFixedThreadPool(threads);
    var futures=new ArrayList<Future<long[]>>();
    long start=System.nanoTime();
    for(int i=0;i<count;i++) {
        double dist=4*distance+distance*circle*6+(random.nextDouble()-.5)*distance*2.5;
        int ix=(int)Math.round(Math.cos(angle)*dist),iz=(int)Math.round(Math.sin(angle)*dist);
        var biomeRandom=random.fork();
        futures.add(pool.submit(()->{
            long t0=System.nanoTime();
            var found=source.findBiomeHorizontal(net.minecraft.core.SectionPos.sectionToBlockCoord(ix,8),0,net.minecraft.core.SectionPos.sectionToBlockCoord(iz,8),112,preferred::contains,biomeRandom,null);
            long ms=(System.nanoTime()-t0)/1_000_000;
            return found==null?new long[]{ix,iz,0,ms}:new long[]{found.getFirst().getX()>>4,found.getFirst().getZ()>>4,1,ms};
        }));
        angle+=Math.PI*2/spread;inCircle++;
        if(inCircle==spread){circle++;inCircle=0;spread+=2*spread/(circle+1);spread=Math.min(spread,count-i);angle+=random.nextDouble()*Math.PI*2;}
    }
    long sig=1;int hits=0;long maxMs=0,sumMs=0;
    for(var f:futures){var r=f.get();sig=Hash64.mix(sig*31+r[0]*1_000_003L+r[1]);hits+=r[2];maxMs=Math.max(maxMs,r[3]);sumMs+=r[3];}
    pool.shutdown();
    System.out.printf(Locale.ROOT,"CHUNKBENCH RINGS threads=%d wallMs=%.0f taskSumMs=%d maxTaskMs=%d biomeHits=%d/%d signature=%016x%n",
        threads,(System.nanoTime()-start)/1e6,sumMs,maxMs,hits,count,sig);
}

private void memory(String tag) throws Exception {
    boolean dh=tag.contains("dh");
    int chunkWorkers=8,dhWorkers=dh?12:0;
    var generator=generator();
    var world=generator.context();
    var gcs=java.lang.management.ManagementFactory.getGarbageCollectorMXBeans();
    long gc0=0,gcCount0=0;for(var g:gcs){gc0+=g.getCollectionTime();gcCount0+=g.getCollectionCount();}
    var maxPause=new java.util.concurrent.atomic.AtomicLong();var pauses=new java.util.concurrent.ConcurrentHashMap<String,long[]>();
    for(var g:gcs)((javax.management.NotificationEmitter)g).addNotificationListener((n,h)->{
        if(!n.getType().equals(com.sun.management.GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION))return;
        var info=com.sun.management.GarbageCollectionNotificationInfo.from((javax.management.openmbean.CompositeData)n.getUserData());
        long d=info.getGcInfo().getDuration();var k=info.getGcName()+"/"+info.getGcCause();
        pauses.computeIfAbsent(k,x->new long[3]);synchronized(pauses){var a=pauses.get(k);a[0]++;a[1]+=d;a[2]=Math.max(a[2],d);}
        if(!info.getGcName().contains("Concurrent"))maxPause.accumulateAndGet(d,Math::max);
    },null,null);
    // "churn": every task runs on a new thread, as when pooled workers time out and are replaced.
    java.util.concurrent.ExecutorService pool=tag.contains("churn")?new java.util.concurrent.ThreadPoolExecutor(chunkWorkers,chunkWorkers,0,TimeUnit.SECONDS,new java.util.concurrent.LinkedBlockingQueue<>(),task->{var t=new Thread(task);t.setUncaughtExceptionHandler((th,e)->{});return t;}){
        @Override protected void afterExecute(Runnable r,Throwable t){throw new RuntimeException("retire worker");}
    }:Executors.newFixedThreadPool(chunkWorkers);
    var dhPool=dh?Executors.newFixedThreadPool(dhWorkers):null;
    int r=12;
    var order=new ArrayList<int[]>();
    for(int cx=-r;cx<r;cx++)for(int cz=-r;cz<r;cz++)order.add(new int[]{cx,cz});
    order.sort(java.util.Comparator.comparingInt(c->c[0]*c[0]+c[1]*c[1]));
    Map<Long,Long> hashes=new java.util.concurrent.ConcurrentSkipListMap<>();
    long start=System.nanoTime();
    var peak=new java.util.concurrent.atomic.AtomicLong();
    var memBean=java.lang.management.ManagementFactory.getMemoryMXBean();
    var sampler=Executors.newSingleThreadScheduledExecutor();
    sampler.scheduleAtFixedRate(()->peak.accumulateAndGet(memBean.getHeapMemoryUsage().getUsed(),Math::max),0,50,TimeUnit.MILLISECONDS);
    try {
        List<Future<?>> tasks=new ArrayList<>();
        for(var c:order)tasks.add(pool.submit(()->hashes.put(ChunkPos.pack(c[0],c[1]),hash(noiseAndSurface(generator,c[0],c[1],new Stages())))));
        if(dh) {
            // 64-chunk (1024-block) tiles in rings out to about 6 km, one column every 4 blocks.
            var tiles=new ArrayList<int[]>();
            for(int tx=-6;tx<6;tx++)for(int tz=-6;tz<6;tz++)tiles.add(new int[]{tx,tz});
            tiles.sort(java.util.Comparator.comparingInt(c->c[0]*c[0]+c[1]*c[1]));
            for(var t:tiles)tasks.add(dhPool.submit(()->{
                long h=0;
                for(int x=0;x<1024;x+=4)for(int z=0;z<1024;z+=4)h+=world.surface.sampleAt(t[0]*1024+x,t[1]*1024+z).water().bedY();
                return h;
            }));
        }
        for(var task:tasks)task.get(3600,TimeUnit.SECONDS);
    } finally { pool.shutdownNow(); if(dhPool!=null)dhPool.shutdownNow(); sampler.shutdownNow(); }
    double wall=(System.nanoTime()-start)/1e6;
    long gc1=0,gcCount1=0;for(var g:gcs){gc1+=g.getCollectionTime();gcCount1+=g.getCollectionCount();}
    long all=1;for(long v:hashes.values())all=Hash64.mix(all*31+v);
    // Workers are done but this generator is still live, so everything it keeps is retained.
    System.gc();System.gc();
    long retained=memBean.getHeapMemoryUsage().getUsed();
    System.out.printf(Locale.ROOT,"CHUNKBENCH MEMORY %s chunkWorkers=%d dhWorkers=%d wallMs=%.0f peakHeapMb=%d retainedMb=%d gcMs=%d gcs=%d signature=%016x%n",
        tag,chunkWorkers,dhWorkers,wall,peak.get()>>20,retained>>20,gc1-gc0,gcCount1-gcCount0,all);
    System.out.println("CHUNKBENCH MAXPAUSE ms="+maxPause.get());
    pauses.forEach((k,a)->System.out.printf(Locale.ROOT,"CHUNKBENCH GC %s count=%d totalMs=%d maxMs=%d%n",k,a[0],a[1],a[2]));
    for(var p:java.lang.management.ManagementFactory.getMemoryPoolMXBeans())if(p.getName().contains("Old"))System.out.println("CHUNKBENCH OLDGEN peakMb="+(p.getPeakUsage().getUsed()>>20));
    var histogram=(String)java.lang.management.ManagementFactory.getPlatformMBeanServer().invoke(
        new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"),"gcClassHistogram",
        new Object[]{new String[0]},new String[]{String[].class.getName()});
    histogram.lines().limit(28).forEach(l->System.out.println("CHUNKBENCH HISTO "+l));
    java.lang.ref.Reference.reachabilityFence(generator);
}

private void parallelCheck(List<Area> areas) throws Exception {
        var serialGenerator=generator();
        var area=areas.get(2);
        Map<Long,Long> serial=new LinkedHashMap<>();
        for(int dx=0;dx<GRID;dx++)for(int dz=0;dz<GRID;dz++)
            serial.put(ChunkPos.pack(area.chunkX()+dx,area.chunkZ()+dz),hash(noiseAndSurface(serialGenerator,area.chunkX()+dx,area.chunkZ()+dz,new Stages())));
        var generator=generator();
        var pool=Executors.newFixedThreadPool(4);
        try {
            List<Future<long[]>> tasks=new ArrayList<>();
            // Reverse order on half the workers so cache fill order differs from the serial pass.
            for(int dx=GRID-1;dx>=0;dx--)for(int dz=GRID-1;dz>=0;dz--) {
                int cx=area.chunkX()+dx,cz=area.chunkZ()+dz;
                tasks.add(pool.submit(()->new long[]{ChunkPos.pack(cx,cz),hash(noiseAndSurface(generator,cx,cz,new Stages()))}));
            }
            for(var task:tasks) {
                long[] result=task.get(300,TimeUnit.SECONDS);
                if(serial.get(result[0])!=result[1])throw new AssertionError("Parallel chunk differs from serial at "+ChunkPos.getX(result[0])+","+ChunkPos.getZ(result[0]));
            }
        } finally { pool.shutdownNow(); }
        System.out.println("CHUNKBENCH PARALLEL PASS chunks="+serial.size()+" workers=4 identical to serial");
    }

    private static long hash(ChunkAccess chunk) {
        long h=0x5eed;
        for(var section:chunk.getSections()) {
            var states=section.getStates();
            for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++)h=h*0x100000001b3L+Block.getId(states.get(x,y,z));
        }
        return Hash64.mix(h);
    }

    /** Just enough of a WorldGenLevel for the Backcountry decorators: block reads and writes on the generated grid. */
    private WorldGenLevel level(Map<Long,ProtoChunk> grid) {
        return (WorldGenLevel)Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),new Class<?>[]{WorldGenLevel.class},(proxy,method,args)->{
            switch(method.getName()) {
                case "getBlockState" -> {
                    var pos=(BlockPos)args[0];var chunk=grid.get(ChunkPos.pack(pos.getX()>>4,pos.getZ()>>4));
                    return chunk==null||pos.getY()<height.getMinY()||pos.getY()>height.getMaxY()?Blocks.AIR.defaultBlockState():chunk.getBlockState(pos);
                }
                case "getFluidState" -> {
                    var pos=(BlockPos)args[0];var chunk=grid.get(ChunkPos.pack(pos.getX()>>4,pos.getZ()>>4));
                    return chunk==null?Blocks.AIR.defaultBlockState().getFluidState():chunk.getFluidState(pos);
                }
                case "setBlock" -> {
                    var pos=(BlockPos)args[0];var chunk=grid.get(ChunkPos.pack(pos.getX()>>4,pos.getZ()>>4));
                    if(chunk==null||pos.getY()<height.getMinY()||pos.getY()>height.getMaxY())return false;
                    chunk.setBlockState(pos,(BlockState)args[1]);
                    return true;
                }
                case "getMinY" -> { return height.getMinY(); }
                case "getMaxY" -> { return height.getMaxY(); }
                case "getHeight" -> { return method.getParameterCount()==0?height.getHeight():null; }
                case "hashCode" -> { return System.identityHashCode(proxy); }
                case "equals" -> { return proxy==args[0]; }
                case "toString" -> { return "ChunkGenBench level"; }
                default -> throw new UnsupportedOperationException("ChunkGenBench level does not support "+method);
            }
        });
    }
}
