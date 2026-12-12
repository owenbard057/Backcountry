package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Actual, untouched terrain/tree acceptance in matched disposable dimensions. */
public final class TropicalTreeGameTest {
    private record Site(String name,int chunkX,int chunkZ) {}
    private record Voxel(boolean log,Direction.Axis axis,boolean persistent) {}
    private record Snapshot(Map<BlockPos,Voxel> all,Map<BlockPos,Voxel> interior,int minY,int maxY) {}
    private record Counts(int logs,int leaves,int roots,int palmRoots,int boundaryPairs) {}
    private record Fixture(ServerLevel level,Site site,Snapshot before,Counts counts) {}
    private static final int[][] STEPS={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static ServerLevel level(GameTestHelper helper,String name) {
        return Objects.requireNonNull(helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id(name))),"Missing matched tropical test dimension "+name);
    }
    private static WorldgenContext world(ServerLevel level){return((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();}
    private static boolean soil(BlockState state){return state.is(Blocks.DIRT)||state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.MOSS_BLOCK)||state.is(Blocks.PODZOL)||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.SAND);}
    private static List<Site> sites(WorldgenContext world) {
        Site canopy=null,palm=null;
        // Far from the other acceptance fixtures: both dimensions begin with untouched chunks.
        search:for(int x=-18_000;x<=-12_000;x+=32)for(int z=-18_000;z<=-12_000;z+=32) {
            int y=world.terrain.elevationAt(x,z);if(y<65||y>155||world.terrain.slopeAt(x,z)>.20)continue;
            var surface=world.surface.sampleAt(x,z);if(surface.water().wet()||world.terrain.tropical().geographyAt(x,z).crater()>0)continue;
            if(canopy==null&&y>100&&!surface.top().is(Blocks.SAND)&&soil(surface.top()))canopy=new Site("canopy",Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(palm==null&&y<=71&&surface.top().is(Blocks.SAND))palm=new Site("palms",Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(canopy!=null&&palm!=null&&Math.max(Math.abs(canopy.chunkX-palm.chunkX),Math.abs(canopy.chunkZ-palm.chunkZ))>=8)break search;
            if(canopy!=null&&palm!=null)palm=null;
        }
        check(canopy!=null&&palm!=null,"Missing isolated negative-edge canopy and coastal palm fixtures");return List.of(canopy,palm);
    }
    private static void generate(ServerLevel level,Site site,boolean reverse) {
        List<int[]> requests=new ArrayList<>();
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++) {
            int x=site.chunkX+dx,z=site.chunkZ+dz;
            check(!level.hasChunk(x,z),"Order fixture was already loaded before its controlled 25-chunk batch: "+site+" "+x+","+z);
            requests.add(new int[]{x,z});
        }
        if(reverse)Collections.reverse(requests);
        for(var request:requests)level.getChunk(request[0],request[1]);
        for(var request:requests)level.setChunkForced(request[0],request[1],true);
    }
    private static void unforce(ServerLevel level,Site site){for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)level.setChunkForced(site.chunkX+dx,site.chunkZ+dz,false);}
    private static boolean interior(Site site,BlockPos p){return Math.abs(Math.floorDiv(p.getX(),16)-site.chunkX)<=1&&Math.abs(Math.floorDiv(p.getZ(),16)-site.chunkZ)<=1;}
    private static Snapshot snapshot(ServerLevel level,Site site) {
        var world=world(level);int x0=(site.chunkX-2)*16,z0=(site.chunkZ-2)*16,min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for(int x=x0;x<x0+80;x++)for(int z=z0;z<z0+80;z++){int bed=world.hydrology.columnAt(x,z).bedY();min=Math.min(min,bed-3);max=Math.max(max,bed+42);}
        Map<BlockPos,Voxel> all=new HashMap<>(),inner=new HashMap<>();
        for(int x=x0;x<x0+80;x++)for(int z=z0;z<z0+80;z++)for(int y=min;y<=max;y++) {
            var p=new BlockPos(x,y,z);var state=level.getBlockState(p);Voxel voxel;
            if(state.is(Blocks.JUNGLE_LOG))voxel=new Voxel(true,state.getValue(RotatedPillarBlock.AXIS),false);
            else if(state.is(Blocks.JUNGLE_LEAVES))voxel=new Voxel(false,Direction.Axis.Y,state.getValue(LeavesBlock.PERSISTENT));
            else continue;
            all.put(p,voxel);if(interior(site,p))inner.put(p,voxel);
        }
        return new Snapshot(all,inner,min,max);
    }
    private static boolean rooted(ServerLevel level,WorldgenContext world,BlockPos p) {
        int bed=world.hydrology.columnAt(p.getX(),p.getZ()).bedY();
        if(p.getY()!=bed+1||!soil(world.surface.sampleAt(p.getX(),p.getZ()).top()))return false;
        // The stable base can bury a log in the original top soil. Follow only that column
        // down to real soil/sand; elevated branch logs are never mistaken for rooted trunks.
        var below=p.below();
        for(int depth=0;depth<4;depth++,below=below.below()) {
            var state=level.getBlockState(below);
            // A stable base may consume the only soil block above bedrock. That is
            // still a grounded trunk; reject air and fluid below the buried base.
            if(!state.is(Blocks.JUNGLE_LOG))return state.isSolid()&&level.getFluidState(below).isEmpty();
        }
        return false;
    }
    private static Counts supported(ServerLevel level,Site site,Snapshot snapshot) {
        var world=world(level);Set<BlockPos> rooted=new HashSet<>();int palmRoots=0;
        for(var e:snapshot.all.entrySet())if(e.getValue().log&&rooted(level,world,e.getKey())) {
            rooted.add(e.getKey());if(world.surface.sampleAt(e.getKey().getX(),e.getKey().getZ()).top().is(Blocks.SAND))palmRoots++;
        }
        Set<BlockPos> connected=new HashSet<>(rooted);ArrayDeque<BlockPos> queue=new ArrayDeque<>(rooted);
        while(!queue.isEmpty()) {
            var p=queue.remove();for(var d:STEPS){var n=p.offset(d[0],d[1],d[2]);var v=snapshot.all.get(n);if(v!=null&&v.log&&connected.add(n))queue.add(n);}
        }
        Map<BlockPos,Integer> distances=new HashMap<>();queue.clear();
        // Leaf support must ultimately reach rooted wood, including when a detached collar
        // branch happens to sit near an otherwise healthy tree.
        for(var p:connected){distances.put(p,0);queue.add(p);}
        while(!queue.isEmpty()) {
            var p=queue.remove();int next=distances.get(p)+1;if(next>6)continue;
            for(var d:STEPS){var n=p.offset(d[0],d[1],d[2]);var voxel=snapshot.all.get(n);if(voxel!=null&&!voxel.log&&!distances.containsKey(n)){distances.put(n,next);queue.add(n);}}
        }
        int logs=0,leaves=0,boundaryPairs=0;
        for(var e:snapshot.interior.entrySet()) {
            var p=e.getKey();var v=e.getValue();
            if(v.log){logs++;check(connected.contains(p),"Actual floating log/branch has no face-connected soil/sand-rooted trunk: "+site+" "+p);}
            else {
                leaves++;check(!v.persistent,"Actual tree uses permanent leaves instead of natural log support: "+site+" "+p);
                if(!distances.containsKey(p)) {
                    var nearby=snapshot.all.entrySet().stream().filter(q->q.getValue().log&&Math.abs(q.getKey().getX()-p.getX())+Math.abs(q.getKey().getY()-p.getY())+Math.abs(q.getKey().getZ()-p.getZ())<=10).map(q->q.getKey()+" connected="+connected.contains(q.getKey())+" root="+rooted.contains(q.getKey())).toList();
                    Backcountry.LOGGER.error("TROPICAL LEAF DIAGNOSTIC point={} state={} nearestLogs={} roots={}",p,level.getBlockState(p),nearby,rooted.size());
                    var columns=snapshot.all.entrySet().stream().filter(q->q.getValue().log&&!connected.contains(q.getKey())&&Math.abs(q.getKey().getX()-p.getX())+Math.abs(q.getKey().getZ()-p.getZ())<=8).map(q->new BlockPos(q.getKey().getX(),0,q.getKey().getZ())).distinct().toList();
                    for(var column:columns){int bed=world.hydrology.columnAt(column.getX(),column.getZ()).bedY();var at=new BlockPos(column.getX(),bed,column.getZ());Backcountry.LOGGER.error("TROPICAL ROOT DIAGNOSTIC at={} top={} above={} below={} modelTop={}",at,level.getBlockState(at),level.getBlockState(at.above()),level.getBlockState(at.below()),world.surface.sampleAt(at.getX(),at.getZ()).top());}
                }
                check(distances.containsKey(p),"Actual leaf lacks a real log path within six face-neighbor steps: "+site+" "+p);
                var state=level.getBlockState(p);check(state.getValue(LeavesBlock.DISTANCE)<=6,"Actual naturally supported leaf is marked for decay: "+site+" "+p);
            }
            if(Math.floorMod(p.getX(),16)==0&&snapshot.interior.containsKey(p.west())||Math.floorMod(p.getZ(),16)==0&&snapshot.interior.containsKey(p.north()))boundaryPairs++;
        }
        check(logs>30&&leaves>150&&rooted.size()>3&&boundaryPairs>10,"Tree/negative-edge fixture has insufficient coverage: "+site+" logs="+logs+" leaves="+leaves+" roots="+rooted.size()+" seams="+boundaryPairs);
        if(site.name.equals("palms"))check(palmRoots>0,"Coastal fixture contains no actual sand-rooted palms");
        return new Counts(logs,leaves,rooted.size(),palmRoots,boundaryPairs);
    }
    private static void same(Site site,Snapshot first,Snapshot second,String phase) {
        if(first.interior.equals(second.interior))return;
        Set<BlockPos> positions=new HashSet<>(first.interior.keySet());positions.addAll(second.interior.keySet());
        for(var p:positions)check(Objects.equals(first.interior.get(p),second.interior.get(p)),"Tree placement differs "+phase+" at negative chunk edge: "+site+" "+p+" first="+first.interior.get(p)+" second="+second.interior.get(p));
    }
    @GameTest(maxTicks=2400) public void rootedTreesSurviveTicksAndNegativeGenerationOrders(GameTestHelper helper) {
        var forward=level(helper,"test_tropical");var reverse=level(helper,"test_tropical_reverse");
        check(forward.getSeed()==reverse.getSeed(),"Order dimensions must have the same actual seed");
        check(world(forward).environmentRevision==2&&world(reverse).environmentRevision==2&&world(forward).terrainRevision==world(reverse).terrainRevision,"Order dimensions have mismatched tropical generator revisions");
        List<Fixture> fixtures=new ArrayList<>();
        for(var site:sites(world(forward))) {
            check(site.chunkX<0&&site.chunkZ<0,"Tree fixture does not exercise negative chunk edges");
            generate(forward,site,false);generate(reverse,site,true);
            var first=snapshot(forward,site);var second=snapshot(reverse,site);
            same(site,first,second,"after forward/reverse 25-chunk generation");
            for(var level:List.of(forward,reverse)) {
                var before=level==forward?first:second;var counts=supported(level,site,before);fixtures.add(new Fixture(level,site,before,counts));
                // Exercise vanilla leaf distance propagation across the fully generated collar.
                for(var e:before.all.entrySet())if(!e.getValue().log)level.scheduleTick(e.getKey(),Blocks.JUNGLE_LEAVES,1);
            }
            Backcountry.LOGGER.info("TROPICAL TREE BEFORE seed={} site={} forward={} reverse={} batchChunks=25 innerChunks=9",forward.getSeed(),site,fixtures.get(fixtures.size()-2).counts,fixtures.getLast().counts);
        }
        helper.runAtTickTime(180,()->{
            for(var fixture:fixtures) {
                // Explicit random ticks make the survival check independent of player proximity.
                for(var e:fixture.before.interior.entrySet())if(!e.getValue().log) {
                    var state=fixture.level.getBlockState(e.getKey());if(state.is(Blocks.JUNGLE_LEAVES))state.randomTick(fixture.level,e.getKey(),fixture.level.getRandom());
                }
                var after=snapshot(fixture.level,fixture.site);same(fixture.site,fixture.before,after,"after 180 scheduled ticks and explicit leaf random ticks");
                var counts=supported(fixture.level,fixture.site,after);check(counts.leaves==fixture.counts.leaves,"Natural foliage decayed after ticks");
                Backcountry.LOGGER.info("TROPICAL TREE AFTER seed={} dimension={} site={} counts={} ticks=180",fixture.level.getSeed(),fixture.level.dimension().identifier(),fixture.site,counts);
                unforce(fixture.level,fixture.site);
            }
            helper.succeed();
        });
    }
}
