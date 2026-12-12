package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class PlainsRockGameTest {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    @GameTest(maxTicks=3600) public void actualPlainsAndSubalpine(GameTestHelper helper) {
        int grass=0,trees=0;long start=System.nanoTime();
        for(String family:new String[]{"meadow_plains","northern_divide"}) {
            var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("new_"+family)));
            check(level!=null,"Missing current fixture");var gen=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();var w=gen.context();
            check(w.layoutRevision==3&&w.environmentRevision==5&&w.terrainRevision==4,"Current revisions lost");
            int tx=0,tz=0;boolean found=family.equals("meadow_plains");
            if(!found)for(int x=-1536;x<=1536&&!found;x+=64)for(int z=-1536;z<=1536&&!found;z+=64){
                var c=w.surface.sampleAt(x,z);if(c.water().bedY()>230&&c.water().bedY()<275&&!c.water().wet()&&c.top().is(Blocks.GRASS_BLOCK)&&c.slope()<.4&&c.vegetation().canopyDensity()>.08){tx=x;tz=z;found=true;}
            }
            check(found,"No naturally wooded subalpine shoulder in bounded fixture");
            int localTrees=0;
            for(int cx=Math.floorDiv(tx,16)-1;cx<=Math.floorDiv(tx,16)+1;cx++)for(int cz=Math.floorDiv(tz,16)-1;cz<=Math.floorDiv(tz,16)+1;cz++) {
                var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);var stamp=WorldgenVersionStamp.version(chunk);
                check(stamp!=null&&stamp.terrain()==4&&stamp.environment()==5,"New chunk lacks current revision stamp");
                for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++) {
                    int bed=w.hydrology.columnAt(x,z).bedY();
                    check(gen.getBaseColumn(x,z,level,level.getChunkSource().randomState()).getBlock(bed).isSolid(),"New geographic surface lost cap support");
                    for(int y=bed+1;y<=Math.max(bed+24,300);y++) {
                        var state=chunk.getBlockState(new BlockPos(x,y,z));
                        if(state.is(Blocks.TALL_GRASS))grass++;
                        if(state.is(BlockTags.LOGS)&&state.hasProperty(RotatedPillarBlock.AXIS)&&state.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.Y)localTrees++;
                        if(family.equals("northern_divide")&&y>=295)check(!state.is(BlockTags.LOGS)&&!state.is(BlockTags.LEAVES),"Actual Divide foliage exceeds Y295");
                    }
                }
            }
            if(family.equals("northern_divide")){check(localTrees>0,"Subalpine shoulder still lacks actual pine trees");trees+=localTrees;}
            System.out.println("CURRENT actual "+family+" x="+tx+" z="+tz+" treeLogs="+localTrees);
        }
        check(grass>300,"New plains lack dense actual tall grass: "+grass);
        System.out.println("PASS actual current chunks tallGrass="+grass+" subalpineLogs="+trees+" elapsedMs="+(System.nanoTime()-start)/1000000);helper.succeed();
    }
}
