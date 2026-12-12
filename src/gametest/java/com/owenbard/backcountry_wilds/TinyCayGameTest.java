package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import java.util.*;

/** Real generated cay surfaces and sparse, naturally supported palm crowns. */
public final class TinyCayGameTest {
    private static final int[][] STEPS={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private record Site(TropicalIslandLandform.Cay cay,int palms,int leaves,Set<BlockPos> crown) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    @GameTest(maxTicks=2400) public void smallCaysStayOpenWithSupportedSparsePalms(GameTestHelper helper) {
        ServerLevel level=Objects.requireNonNull(helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_tropical"))));
        var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        List<TropicalIslandLandform.Cay> selected=new ArrayList<>();
        search:for(int gx=-4;gx<=-2;gx++)for(int gz=-4;gz<=-2;gz++)for(var cay:world.terrain.tropical().smallCaysAt(gx,gz)) {
            int x=(int)Math.round(cay.x()),z=(int)Math.round(cay.z());
            if(world.terrain.tropical().geographyAt(x,z).smallCay()&&!world.hydrology.columnAt(x,z).wet())selected.add(cay);
            if(selected.size()==3)break search;
        }
        check(selected.size()==3,"Missing three actual tiny-cay fixtures");
        Set<ChunkPos> forced=new HashSet<>();
        for(var cay:selected) {
            int radius=(int)Math.ceil(cay.radius())+16;
            for(int cx=Math.floorDiv((int)cay.x()-radius,16);cx<=Math.floorDiv((int)cay.x()+radius,16);cx++)
                for(int cz=Math.floorDiv((int)cay.z()-radius,16);cz<=Math.floorDiv((int)cay.z()+radius,16);cz++) {
                    level.getChunk(cx,cz);if(forced.add(new ChunkPos(cx,cz)))level.setChunkForced(cx,cz,true);
                }
        }
        List<Site> before=new ArrayList<>();int palms=0;
        for(var cay:selected){var site=inspect(level,world,cay,true);before.add(site);palms+=site.palms;}
        check(palms>0,"All three actual tiny cays are bare");
        helper.runAtTickTime(180,()->{
            for(var old:before) {
                // Exercise natural decay even when the forced remote chunks have no player.
                for(var p:old.crown){var state=level.getBlockState(p);if(state.is(Blocks.JUNGLE_LEAVES))state.randomTick(level,p,level.getRandom());}
                var current=inspect(level,world,old.cay,false);
                check(current.palms==old.palms&&current.leaves==old.leaves,"Tiny-cay palms lost supported wood/foliage after ticks: "+old.cay);
            }
            for(var chunk:forced)level.setChunkForced(chunk.x(),chunk.z(),false);
            Backcountry.LOGGER.info("TINY CAYS ACTUAL seed={} cays={} palmCounts={} ticks=180",world.seed,before.size(),before.stream().map(Site::palms).toList());helper.succeed();
        });
    }
    private static Site inspect(ServerLevel level,WorldgenContext world,TropicalIslandLandform.Cay cay,boolean schedule) {
        int radius=(int)Math.ceil(cay.radius())+12,cx=(int)Math.round(cay.x()),cz=(int)Math.round(cay.z());
        Set<BlockPos> logs=new HashSet<>(),leaves=new HashSet<>(),roots=new HashSet<>();int sand=0,open=0,water=0;
        for(int x=cx-radius;x<=cx+radius;x++)for(int z=cz-radius;z<=cz+radius;z++) {
            var owner=world.terrain.tropical().smallCayAt(x,z);boolean own=owner!=null&&owner.salt()==cay.salt();
            int bed=world.hydrology.columnAt(x,z).bedY();
            if(own) {
                if(level.getBlockState(new BlockPos(x,bed,z)).is(Blocks.SAND))sand++;
                if(level.getBlockState(new BlockPos(x,bed+1,z)).isAir())open++;
            }else if(world.hydrology.columnAt(x,z).wet()&&level.getFluidState(new BlockPos(x,64,z)).is(FluidTags.WATER))water++;
            for(int y=63;y<115;y++) {
                var p=new BlockPos(x,y,z);var state=level.getBlockState(p);
                if(own) {
                    check(!state.is(BlockTags.LOGS)||state.is(Blocks.JUNGLE_LOG),"Actual tiny cay gained generic shrub/deadwood log: "+p+" "+state);
                    check(!state.is(BlockTags.LEAVES)||state.is(Blocks.JUNGLE_LEAVES),"Actual tiny cay gained generic shrub/tree leaves: "+p+" "+state);
                }
                if(state.is(Blocks.JUNGLE_LOG)) {
                    logs.add(p);
                    if(own&&y==bed+1&&world.surface.sampleAt(x,z).soilDepth()>0) {
                        var below=p.below();for(int depth=0;depth<4&&level.getBlockState(below).is(Blocks.JUNGLE_LOG);depth++)below=below.below();
                        check(level.getBlockState(below).isSolid()&&level.getFluidState(below).isEmpty(),"Floating actual cay root: "+p);roots.add(p);
                    }
                } else if(state.is(Blocks.JUNGLE_LEAVES))leaves.add(p);
                if(own)check(!state.is(Blocks.BAMBOO)&&!state.is(Blocks.FERN)&&!state.is(Blocks.LARGE_FERN)&&!state.is(Blocks.AZALEA)&&!state.is(Blocks.FLOWERING_AZALEA),"Actual tiny cay gained jungle ground cover: "+p);
            }
        }
        check(sand>50&&open>50&&water>50,"Cay lacks actual open pale beach or surrounding water: "+cay);
        Set<BlockPos> connected=new HashSet<>();int palms=0;
        for(var root:roots) {
            if(connected.contains(root))continue;palms++;ArrayDeque<BlockPos> queue=new ArrayDeque<>();queue.add(root);connected.add(root);
            while(!queue.isEmpty()){var p=queue.remove();for(var d:STEPS){var n=p.offset(d[0],d[1],d[2]);if(logs.contains(n)&&connected.add(n))queue.add(n);}}
        }
        check(palms<=4&&connected.size()<=palms*75,"Actual cay has dense jungle wood or too many palms: "+palms+" logs="+connected.size());
        Map<BlockPos,Integer> distances=new HashMap<>();ArrayDeque<BlockPos> queue=new ArrayDeque<>();
        for(var p:connected){queue.add(p);distances.put(p,0);}
        while(!queue.isEmpty()) {
            var p=queue.remove();int distance=distances.get(p)+1;if(distance>6)continue;
            for(var d:STEPS){var n=p.offset(d[0],d[1],d[2]);if(leaves.contains(n)&&!distances.containsKey(n)){distances.put(n,distance);queue.add(n);}}
        }
        int supportedLeaves=0;Set<BlockPos> crown=new HashSet<>();
        for(var p:leaves) {
            var owner=world.terrain.tropical().smallCayAt(p.getX(),p.getZ());
            if(owner!=null&&owner.salt()==cay.salt())check(distances.containsKey(p),"Actual cay leaf lacks rooted support within six steps: "+p);
            if(!distances.containsKey(p))continue;
            var state=level.getBlockState(p);check(!state.getValue(LeavesBlock.PERSISTENT)&&state.getValue(LeavesBlock.DISTANCE)<=6,"Cay crown uses unsupported/permanent leaves: "+p);
            supportedLeaves++;crown.add(p);if(schedule)level.scheduleTick(p,Blocks.JUNGLE_LEAVES,1);
        }
        check(supportedLeaves<=palms*450,"Actual tiny cay has oversized jungle crowns: "+supportedLeaves+"/"+palms);
        for(var p:logs) {
            var owner=world.terrain.tropical().smallCayAt(p.getX(),p.getZ());
            if(owner!=null&&owner.salt()==cay.salt())check(connected.contains(p),"Actual cay wood lacks a rooted face path: "+p);
        }
        return new Site(cay,palms,supportedLeaves,Set.copyOf(crown));
    }
}
