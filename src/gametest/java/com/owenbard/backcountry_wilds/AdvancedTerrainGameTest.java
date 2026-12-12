package com.owenbard.backcountry_wilds;

import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/** Actual terrain2 blocks in a disposable pure-Divide dimension; no synthetic support flags. */
public final class AdvancedTerrainGameTest {
    private record Site(int x,int z) {}
    private record Candidate(Site site,double slope) {}
    private record Cliff(Site site,List<BlockPos> voids) {}
    private record Lake(Site shore,BlockPos center) {}
    private record Foliage(Map<BlockPos,BlockState> all,Set<BlockPos> interior) {}
    private record FluidFixture(Set<BlockPos> sources,Set<BlockPos> banks) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static void evidence(String text) {
        System.out.println(text);
        try{java.nio.file.Files.writeString(java.nio.file.Path.of("advanced-actual-evidence.txt"),text+System.lineSeparator(),java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);}
        catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }
    private static BackcountryChunkGenerator generator(ServerLevel level){return (BackcountryChunkGenerator)level.getChunkSource().getGenerator();}
    private static ServerLevel level(GameTestHelper helper) {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("advanced_divide")));
        check(level!=null,"Missing pure advanced_divide fixture: layout2/environment2/terrain2");
        var w=generator(level).context();
        check(w.layoutRevision==2&&w.environmentRevision==2&&w.terrainRevision==2&&!w.uniformTerrain,"Advanced fixture revisions/material mode differ");
        check(w.provinces.registeredProvinces().size()==1&&w.provinces.registeredProvinces().iterator().next().id().getPath().equals("northern_divide"),"Advanced fixture is not pure Divide");
        return level;
    }
    private static void codec(ServerLevel level) {
        var g=generator(level);var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
        var json=ChunkGenerator.CODEC.encodeStart(ops,g).getOrThrow();
        var loaded=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        loaded.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        var w=loaded.context();check(w.terrainRevision==2&&w.layoutRevision==2&&w.environmentRevision==2,"Advanced saved revisions lost on codec reload");
        for(var p:List.of(new Site(-193,257),new Site(1025,-769)))
            check(w.terrain.baseSampleAt(p.x,p.z).equals(g.context().terrain.baseSampleAt(p.x,p.z)),"Advanced seed/macro changed on codec reload");
        var absent=json.deepCopy().getAsJsonObject();absent.remove("terrain_revision");
        var old=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,absent).getOrThrow();
        old.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        check(old.context().terrainRevision==0,"Missing saved terrain revision no longer uses legacy0");
    }
    private static DensityFunction density(WorldgenContext w) throws ReflectiveOperationException {
        var constructor=Class.forName("com.owenbard.backcountry_wilds.worldgen.TerrainDensity").getDeclaredConstructor(WorldgenContext.class,boolean.class);
        constructor.setAccessible(true);return (DensityFunction)constructor.newInstance(w,false);
    }
    private static Cliff cliff(WorldgenContext w) {
        var candidates=new ArrayList<Candidate>();
        // Cheap H0 prioritization; only a bounded set reaches the full surface/recess pipeline.
        for(int x=-1536;x<=1536;x+=128)for(int z=-1536;z<=1536;z+=128) {
            double h=w.terrain.baseSampleAt(x,z).preciseElevation();if(h<180||h>455)continue;
            double sx=Math.abs(w.terrain.baseSampleAt(x+8,z).preciseElevation()-h)/8;
            double sz=Math.abs(w.terrain.baseSampleAt(x,z+8).preciseElevation()-h)/8;
            candidates.add(new Candidate(new Site(x,z),Math.max(sx,sz)));
        }
        candidates.sort(Comparator.comparingDouble(Candidate::slope).reversed());Cliff best=null;
        for(var candidate:candidates.subList(0,Math.min(16,candidates.size()))) {
            var voids=new ArrayList<BlockPos>();var site=candidate.site;
            for(int x=site.x-7;x<=site.x+7;x+=2)for(int z=site.z-7;z<=site.z+7;z+=2) {
                var water=w.hydrology.columnAt(x,z);if(water.wet())continue;
                for(int y=Math.max(65,water.bedY()-64);y<=water.bedY()-3;y++)
                    if(w.surface.cliffRecessAt(x,y,z))voids.add(new BlockPos(x,y,z));
            }
            if(best==null||voids.size()>best.voids.size())best=new Cliff(site,List.copyOf(voids));
            if(voids.size()>=16)break;
        }
        check(best!=null&&best.voids.size()>=12,"Bounded advanced cliff search found too few genuine modeled recesses");return best;
    }
    private static boolean soil(BlockState state){return state.is(Blocks.DIRT)||state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.PODZOL)||state.is(Blocks.MOSS_BLOCK);}
    private static Site forest(WorldgenContext w) {
        // A different window avoids using the cliff's barren rock as an ecology fixture.
        for(int x=-3072;x<=3072;x+=192)for(int z=-3072;z<=3072;z+=192) {
            double h=w.terrain.baseSampleAt(x,z).preciseElevation();if(h<85||h>235)continue;
            var s=w.surface.sampleAt(x,z);
            if(!s.water().wet()&&s.slope()<.16&&soil(s.top())&&s.vegetation().canopyDensity()>.45)return new Site(x,z);
        }
        throw new AssertionError("Bounded advanced lowland search found no soil-rooted forest fixture");
    }
    private static Lake lake(WorldgenContext w) {
        for(int cx=-4;cx<=4;cx++)for(int cz=-4;cz<=4;cz++) {
            var chain=w.terrain.divide().chainAt(cx,cz);
            for(var basin:chain.basins()) {
                int bx=(int)Math.round(basin.x()),bz=(int)Math.round(basin.z());var center=w.hydrology.columnAt(bx,bz);
                if(!center.wet())continue;
                for(int direction=0;direction<24;direction++) {
                    double angle=direction*Math.PI/12;
                    for(int distance=(int)(basin.radius()*.35);distance<=basin.radius()*1.7;distance+=3) {
                        int x=bx+(int)Math.round(Math.cos(angle)*distance),z=bz+(int)Math.round(Math.sin(angle)*distance);
                        var water=w.hydrology.columnAt(x,z);
                        if(!water.wet()||water.waterfall()||water.waterY()!=center.waterY())continue;
                        for(var side:Direction.Plane.HORIZONTAL) {
                            int nx=x+side.getStepX(),nz=z+side.getStepZ();var bank=w.hydrology.columnAt(nx,nz);
                            if(!bank.wet()&&bank.bedY()>=water.waterY())return new Lake(new Site(x,z),new BlockPos(bx,center.waterY(),bz));
                        }
                    }
                }
            }
        }
        throw new AssertionError("Bounded advanced basin search found no accepted lake with a measurable dry shoreline");
    }
    private static List<ChunkPos> window(Site site) {
        var chunks=new ArrayList<ChunkPos>();int cx=Math.floorDiv(site.x,16),cz=Math.floorDiv(site.z,16);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)chunks.add(new ChunkPos(cx+dx,cz+dz));return chunks;
    }
    private static void stage(ServerLevel level,Site site,ChunkStatus status,boolean reverse) {
        var world=generator(level).context();var metrics=world.debugMetrics.snapshot();var regions=world.terrain.regionalStats();long begin=System.nanoTime();
        var chunks=window(site);if(reverse)Collections.reverse(chunks);
        for(var chunk:chunks) {
            var actual=level.getChunkSource().getChunk(chunk.x(),chunk.z(),status,true);
            var stamp=com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.version(actual);
            check(stamp!=null&&stamp.terrain()==2&&stamp.layout()==2&&stamp.environment()==2,"Generated advanced chunk lost version stamp "+chunk+" status="+status);
        }
        var after=world.debugMetrics.snapshot();var pageStats=world.terrain.regionalStats();
        evidence("ADVANCED CHUNK PROFILE site="+site+" status="+status+" requestedChunks="+chunks.size()+" elapsedMs="+(System.nanoTime()-begin)/1e6
            +" densityEvaluations="+(after.densityEvaluations()-metrics.densityEvaluations())+" heightEvaluations="+(after.heightEvaluations()-metrics.heightEvaluations())
            +" processCpuMs="+(after.processCpuNanos()-metrics.processCpuNanos())/1e6+" usedHeapBytes="+after.usedHeapBytes()
            +" pageBuilds="+(pageStats.builds()-regions.builds())+" pageHits="+(pageStats.hits()-regions.hits())+" pageMisses="+(pageStats.misses()-regions.misses())
            +" scope=includes-needed-neighbour-stages-warm-repeats-process-cpu");
    }
    private static BlockState actual(ServerLevel level,BlockPos p,ChunkStatus status) {
        // Level.getBlockState would implicitly request FULL, invalidating a SURFACE/CARVERS comparison.
        return level.getChunkSource().getChunk(Math.floorDiv(p.getX(),16),Math.floorDiv(p.getZ(),16),status,true).getBlockState(p);
    }
    private static void agreement(ServerLevel level,Cliff cliff,DensityFunction density,ChunkStatus stage) {
        var g=generator(level);var w=g.context();int caps=0;var columns=new HashMap<Long,NoiseColumn>();
        for(var p:cliff.voids) {
            check(density.compute(new DensityFunction.SinglePointContext(p.getX(),p.getY(),p.getZ()))<0,"Runtime advanced density refills modeled void "+stage+" "+p);
            long key=((long)p.getX()<<32)^(p.getZ()&0xffffffffL);
            var base=columns.computeIfAbsent(key,k->g.getBaseColumn(p.getX(),p.getZ(),level,level.getChunkSource().randomState()));
            check(base.getBlock(p.getY()).isAir(),"Base-column reconstruction refills advanced void "+stage+" "+p);
            check(actual(level,p,stage).isAir(),"Actual generated rock refills advanced void "+stage+" "+p);
        }
        for(int x=cliff.site.x-7;x<=cliff.site.x+7;x+=2)for(int z=cliff.site.z-7;z<=cliff.site.z+7;z+=2) {
            var water=w.hydrology.columnAt(x,z);if(water.wet())continue;
            var p=new BlockPos(x,water.bedY(),z);long key=((long)x<<32)^(z&0xffffffffL);
            final int bx=x,bz=z;var base=columns.computeIfAbsent(key,k->g.getBaseColumn(bx,bz,level,level.getChunkSource().randomState()));
            check(!w.surface.cliffRecessAt(x,p.getY(),z)&&density.compute(new DensityFunction.SinglePointContext(x,p.getY(),z))>0,"Published advanced top cap became a density void "+p);
            check(base.getBlock(p.getY()).isSolid()&&actual(level,p,stage).isSolid(),"Actual/base top cap is unsupported "+stage+" "+p);
            if(stage==ChunkStatus.SURFACE) {
                int expected=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,level.getChunkSource().randomState());
                var chunk=level.getChunkSource().getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16),stage,true);
                check(expected==water.bedY()+1&&chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x&15,z&15)+1==expected,"SURFACE heightmap/base height disagrees with supported cap "+p);
            }
            caps++;
        }
        check(caps>=20,"Insufficient actual supported-cap coverage");
        evidence("ADVANCED DENSITY ACTUAL stage="+stage+" seed="+w.seed+" site="+cliff.site+" voids="+cliff.voids.size()+" solidCaps="+caps);
    }
    private static void resources(ServerLevel level,Site site) {
        int coal=0,iron=0,caves=0,bedrock=0;
        for(var cp:window(site)) {
            var chunk=level.getChunk(cp.x(),cp.z());
            for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
                int x=cp.getMinBlockX()+dx,z=cp.getMinBlockZ()+dz;
                if(chunk.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK))bedrock++;
                for(int y=-59;y<=96;y++) {
                    var b=chunk.getBlockState(new BlockPos(x,y,z));
                    if(b.is(Blocks.COAL_ORE)||b.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(b.is(BlockTags.IRON_ORES))iron++;if(y<24&&b.isAir())caves++;
                }
            }
        }
        check(bedrock==2304&&coal>0&&iron>0&&caves>0,"Advanced terrain lost real delegated resources/caves: bedrock="+bedrock+" coal="+coal+" iron="+iron+" caves="+caves);
        Backcountry.LOGGER.info("ADVANCED RESOURCES ACTUAL bedrock={} coal={} iron={} caveAir={}",bedrock,coal,iron,caves);
    }
    private static Foliage foliage(ServerLevel level,Site site) {
        var w=generator(level).context();var all=new HashMap<BlockPos,BlockState>();var interior=new HashSet<BlockPos>();
        int centerX=Math.floorDiv(site.x,16),centerZ=Math.floorDiv(site.z,16);
        for(var cp:window(site))for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
            int x=cp.getMinBlockX()+dx,z=cp.getMinBlockZ()+dz,bed=w.hydrology.columnAt(x,z).bedY();
            for(int y=bed-3;y<=bed+45;y++) {
                var p=new BlockPos(x,y,z);var b=level.getBlockState(p);
                if(!b.is(BlockTags.LOGS)&&!b.is(BlockTags.LEAVES))continue;
                all.put(p,b);if(cp.x()==centerX&&cp.z()==centerZ)interior.add(p);
            }
        }
        return new Foliage(Map.copyOf(all),Set.copyOf(interior));
    }
    private static void roots(ServerLevel level,Foliage foliage) {
        var w=generator(level).context();var grounded=new HashSet<BlockPos>();
        for(var e:foliage.all.entrySet())if(e.getValue().is(BlockTags.LOGS)) {
            var p=e.getKey();int bed=w.hydrology.columnAt(p.getX(),p.getZ()).bedY();
            if(p.getY()!=bed+1||!soil(w.surface.sampleAt(p.getX(),p.getZ()).top()))continue;
            var below=p.below();for(int depth=0;depth<4;depth++,below=below.below()) {
                var b=level.getBlockState(below);if(b.is(BlockTags.LOGS))continue;
                if(b.isSolid()&&level.getFluidState(below).isEmpty())grounded.add(p);break;
            }
        }
        check(grounded.size()>=2,"Advanced forest fixture lacks actual grounded trunks");
        var logs=new HashSet<>(grounded);var queue=new ArrayDeque<>(grounded);
        while(!queue.isEmpty()) {
            // Native broadleaf branches climb diagonally. Corner/edge contact is
            // structural wood continuity; vanilla leaf support below still uses
            // strictly six face-neighbor steps and actual decay ticks.
            var p=queue.remove();for(int dx=-1;dx<=1;dx++)for(int dy=-1;dy<=1;dy++)for(int dz=-1;dz<=1;dz++) {
                var n=p.offset(dx,dy,dz);var b=foliage.all.get(n);
                if(b!=null&&b.is(BlockTags.LOGS)&&logs.add(n))queue.add(n);
            }
        }
        var distance=new HashMap<BlockPos,Integer>();queue.clear();for(var p:logs){distance.put(p,0);queue.add(p);}
        while(!queue.isEmpty()) {
            var p=queue.remove();int next=distance.get(p)+1;if(next>6)continue;
            for(var direction:Direction.values()) {
                var n=p.relative(direction);var b=foliage.all.get(n);
                if(b!=null&&b.is(BlockTags.LEAVES)&&!distance.containsKey(n)){distance.put(n,next);queue.add(n);}
            }
        }
        int leafCount=0,logCount=0;
        for(var p:foliage.interior) {
            var b=foliage.all.get(p);
            if(b.is(BlockTags.LOGS)){logCount++;check(logs.contains(p),"Actual advanced log has no grounded wood path "+p);}
            else {leafCount++;check(!b.getValue(LeavesBlock.PERSISTENT)&&distance.containsKey(p),"Actual advanced leaf lacks rooted six-step support "+p);}
        }
        check(logCount>8&&leafCount>25,"Advanced forest fixture has insufficient real foliage");
        Backcountry.LOGGER.info("ADVANCED ROOTS ACTUAL grounded={} interiorLogs={} interiorLeaves={}",grounded.size(),logCount,leafCount);
    }
    private static FluidFixture water(ServerLevel level,Lake lake) {
        var w=generator(level).context();var sources=new HashSet<BlockPos>();var banks=new HashSet<BlockPos>();
        for(int x=lake.shore.x-12;x<=lake.shore.x+12;x++)for(int z=lake.shore.z-12;z<=lake.shore.z+12;z++) {
            var water=w.hydrology.columnAt(x,z);if(!water.wet()||water.waterfall()||water.waterY()!=lake.center.getY())continue;
            var p=new BlockPos(x,water.waterY(),z);check(level.getFluidState(p).is(FluidTags.WATER),"Actual advanced reservoir lacks source water "+p);
            check(level.getBlockState(new BlockPos(x,water.bedY(),z)).isSolid(),"Advanced reservoir floor has a rock void "+p);sources.add(p);
            level.scheduleTick(p,Fluids.WATER,1);
            for(var direction:Direction.Plane.HORIZONTAL) {
                int nx=x+direction.getStepX(),nz=z+direction.getStepZ();var bank=w.hydrology.columnAt(nx,nz);if(bank.wet())continue;
                var edge=new BlockPos(nx,water.waterY(),nz);
                check(bank.bedY()>=water.waterY()&&level.getBlockState(edge).isSolid()&&level.getFluidState(edge).isEmpty(),"Advanced density/carvers breached actual dry lake wall "+edge);
                check(!w.surface.cliffRecessAt(nx,edge.getY(),nz),"Protected lake wall classified as rock void "+edge);banks.add(edge);
            }
        }
        check(sources.size()>20&&banks.size()>5,"Actual advanced lake fixture lacks wet/bank coverage");return new FluidFixture(Set.copyOf(sources),Set.copyOf(banks));
    }
    private static void upperAlpine(ServerLevel level){
        var w=generator(level).context();Site summit=null;double highest=0;
        for(int x=-1536;x<=1536;x+=192)for(int z=-1536;z<=1536;z+=192){double h=w.terrain.baseSampleAt(x,z).preciseElevation();
            if(h>highest){highest=h;summit=new Site(x,z);}}
        check(summit!=null&&highest>340,"Missing bounded upper-alpine fixture");stage(level,summit,ChunkStatus.FULL,false);
        int columns=0,blocks=0;
        for(var cp:window(summit))for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++){
            int x=cp.getMinBlockX()+dx,z=cp.getMinBlockZ()+dz;int limit=(int)Math.ceil(w.vegetation.alpineEcology().upperLimitAt(x,z));
            int top=w.hydrology.columnAt(x,z).bedY()+35;if(top<=limit)continue;columns++;
            for(int y=limit;y<=top;y++){
                var state=level.getBlockState(new BlockPos(x,y,z));
                boolean vegetation=state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES)||state.is(BlockTags.FLOWERS)
                    ||state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN)||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS)
                    ||state.is(Blocks.AZALEA)||state.is(Blocks.FLOWERING_AZALEA)||state.is(Blocks.SWEET_BERRY_BUSH);
                check(!vegetation,"Actual vegetation crossed alpine limit at "+x+","+y+","+z);blocks++;
            }
        }
        check(columns>1000&&blocks>5000,"Upper-alpine vegetation check lacks actual coverage");
        evidence("ADVANCED ALPINE ACTUAL summit="+summit+" height="+highest+" bareColumns="+columns+" examinedBlocks="+blocks);
    }
    @GameTest(maxTicks=3600) public void frozenGlacialLakeActualCover(GameTestHelper helper){
        var level=level(helper);var w=generator(level).context();Site chosen=null;
        search:for(int cx=-6;cx<=6;cx++)for(int cz=-6;cz<=6;cz++)for(var basin:w.terrain.divide().chainAt(cx,cz).basins()){
            if(basin.level()<315)continue;int x=(int)Math.round(basin.x()),z=(int)Math.round(basin.z());var water=w.hydrology.columnAt(x,z);
            if(water.wet()&&!w.surface.waterBlockAt(x,water.waterY(),z,water).is(Blocks.WATER)){
                int icePreview=0,snowPreview=0,px=Math.floorDiv(x,16)*16-12,pz=Math.floorDiv(z,16)*16-12;
                for(int ax=px;ax<px+40;ax+=4)for(int az=pz;az<pz+40;az+=4){
                    var v=w.hydrology.columnAt(ax,az);if(!v.wet())continue;var cover=w.surface.waterBlockAt(ax,v.waterY(),az,v);
                    if(cover.is(Blocks.PACKED_ICE))icePreview++;if(cover.is(Blocks.SNOW_BLOCK))snowPreview++;
                }
                if(icePreview>10&&snowPreview>10){chosen=new Site(x,z);break search;}
            }
        }
        check(chosen!=null,"No accepted very high frozen lake fixture");stage(level,chosen,ChunkStatus.FULL,false);
        var covers=new HashMap<BlockPos,BlockState>();int ice=0,snow=0,deep=0;
        int sx=Math.floorDiv(chosen.x,16)*16-12,sz=Math.floorDiv(chosen.z,16)*16-12;
        for(int x=sx;x<sx+40;x+=2)for(int z=sz;z<sz+40;z+=2){
            var water=w.hydrology.columnAt(x,z);if(!water.wet())continue;int plane=water.waterY();var expected=w.surface.waterBlockAt(x,plane,z,water);
            if(expected.is(Blocks.WATER))continue;var p=new BlockPos(x,plane,z);var actual=level.getBlockState(p);
            check(actual.equals(expected),"Actual glacial cover differs from shared water layer "+p);covers.put(p,actual);
            var column=generator(level).getBaseColumn(x,z,level,level.getChunkSource().randomState());
            check(column.getBlock(plane).equals(actual),"Frozen base column differs from actual cover "+p);
            check(generator(level).getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,level.getChunkSource().randomState())==plane+1,"Frozen highest solid surface query misses ice plane");
            if(actual.is(Blocks.SNOW_BLOCK))snow++;else if(actual.is(Blocks.PACKED_ICE))ice++;
            if(water.bedY()<plane-2){check(level.getFluidState(p.below(2)).is(FluidTags.WATER),"Glacial cover replaced all deep water");deep++;}
            if(water.bedY()<plane-1)check(level.getBlockState(p.below()).is(Blocks.PACKED_ICE),"Actual snow has no ice support");
        }
        check(ice>10&&snow>10&&deep>10,"Frozen lake lacks partial ice/snow and deep-water coverage ice="+ice+" snow="+snow+" deep="+deep);
        var forced=window(chosen);for(var cp:forced)level.setChunkForced(cp.x(),cp.z(),true);
        int actualIce=ice,actualSnow=snow,actualDeep=deep;
        helper.runAtTickTime(120,()->{
            for(var e:covers.entrySet())check(level.getBlockState(e.getKey()).equals(e.getValue()),"Frozen glacial cover changed after ticks "+e.getKey());
            for(var cp:forced)level.setChunkForced(cp.x(),cp.z(),false);
            evidence("ADVANCED GLACIAL ACTUAL ticks=120 ice="+actualIce+" snow="+actualSnow+" deepWater="+actualDeep+" covers="+covers.size());helper.succeed();
        });
    }
    @GameTest(maxTicks=3600) public void advancedDensityResourcesRootsAndContainedLakes(GameTestHelper helper) throws ReflectiveOperationException {
        if(Boolean.getBoolean("backcountry_wilds.probeGameTest"))throw new AssertionError("ADVANCED_CURRENT_PROBE source="+getClass().getProtectionDomain().getCodeSource().getLocation()+" cwd="+System.getProperty("user.dir"));
        var level=level(helper);var w=generator(level).context();codec(level);upperAlpine(level);
        var cliff=cliff(w);var forest=forest(w);var lake=lake(w);var rock=density(w);
        evidence("ADVANCED ACTUAL FIXTURES seed="+w.seed+" cliff="+cliff.site+" predictedVoids="+cliff.voids.size()+" forest="+forest+" lakeShore="+lake.shore+" lakeCenter="+lake.center+" windows=3x9");
        Backcountry.LOGGER.info("ADVANCED ACTUAL FIXTURES seed={} cliff={} predictedVoids={} forest={} lakeShore={} lakeCenter={} requestedWindows=3x9",w.seed,cliff.site,cliff.voids.size(),forest,lake.shore,lake.center);
        stage(level,cliff.site,ChunkStatus.SURFACE,false);agreement(level,cliff,rock,ChunkStatus.SURFACE);
        stage(level,cliff.site,ChunkStatus.CARVERS,true);agreement(level,cliff,rock,ChunkStatus.CARVERS);
        stage(level,cliff.site,ChunkStatus.FULL,false);agreement(level,cliff,rock,ChunkStatus.FULL);resources(level,cliff.site);
        stage(level,forest,ChunkStatus.FULL,true);stage(level,lake.shore,ChunkStatus.FULL,false);
        var forced=new HashSet<ChunkPos>();forced.addAll(window(forest));forced.addAll(window(lake.shore));
        for(var cp:forced)level.setChunkForced(cp.x(),cp.z(),true);
        var before=foliage(level,forest);roots(level,before);var fluid=water(level,lake);
        for(var e:before.all.entrySet())if(e.getValue().is(BlockTags.LEAVES))level.scheduleTick(e.getKey(),e.getValue().getBlock(),1);
        helper.runAtTickTime(180,()->{
            for(var p:before.interior)if(before.all.get(p).is(BlockTags.LEAVES)) {
                var b=level.getBlockState(p);if(b.is(BlockTags.LEAVES))b.randomTick(level,p,level.getRandom());
            }
            var after=foliage(level,forest);roots(level,after);
            for(var p:before.interior) {
                var a=before.all.get(p);var b=after.all.get(p);
                check(b!=null&&a.getBlock()==b.getBlock(),"Actual advanced foliage disappeared after scheduled/random leaf ticks "+p);
                if(b.is(BlockTags.LEAVES))check(b.getValue(LeavesBlock.DISTANCE)<=6,"Actual advanced leaf marked for decay after ticks "+p);
            }
            for(var p:fluid.sources)check(level.getFluidState(p).is(FluidTags.WATER)&&level.getFluidState(p).isSource(),"Actual advanced reservoir drained after ticks "+p);
            for(var p:fluid.banks)check(level.getFluidState(p).isEmpty()&&level.getBlockState(p).isSolid(),"Actual advanced reservoir spilled through wall after ticks "+p);
            for(var cp:forced)level.setChunkForced(cp.x(),cp.z(),false);
            boolean noSave=level.noSave;
            try{level.noSave=false;level.getChunkSource().save(true);}finally{level.noSave=noSave;}
            Backcountry.LOGGER.info("ADVANCED ACTUAL AFTER ticks=180 waterSources={} dryBanks={} foliageInterior={} forcedChunks={}",fluid.sources.size(),fluid.banks.size(),before.interior.size(),forced.size());helper.succeed();
            evidence("ADVANCED ACTUAL AFTER ticks=180 waterSources="+fluid.sources.size()+" dryBanks="+fluid.banks.size()+" foliageInterior="+before.interior.size()+" forcedChunks="+forced.size());
        });
    }
}
