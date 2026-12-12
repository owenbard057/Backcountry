package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.chunk.status.ChunkStatus;
/** Actual chunks verify green wet forest, supported tarns and barren summits. */
public final class CascadeGameTest {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    @GameTest(maxTicks=3600) public void forestLakeAndSummit(GameTestHelper helper){
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("cascade_test")));
        validate(helper,level,6);
        helper.succeed();
    }
    public static void validate(GameTestHelper helper,net.minecraft.server.level.ServerLevel level,int environment){
        check(level!=null,"Missing Cascade fixture");var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        long fixtureStart=System.nanoTime();var costs=new java.util.ArrayList<Double>();
        int[] forest=null,lake=null,summit=null;
        for(int x=-1800;x<=1800&&(forest==null||summit==null);x+=96)for(int z=-1800;z<=1800;z+=96){
            int h=w.terrain.elevationAt(x,z);if(summit==null&&h>400)summit=new int[]{x,z};
            if(forest==null&&h<220&&w.terrain.slopeAt(x,z)<.25){var s=w.surface.sampleAt(x,z);if(!s.water().wet()&&s.soilDepth()>0&&s.vegetation().canopyDensity()>.7)forest=new int[]{x,z};}
        }
        for(int cx=-3;cx<=3&&lake==null;cx++)for(int cz=-3;cz<=3&&lake==null;cz++){var b=w.terrain.alpineBasins().descriptorAt(cx,cz);if(b.isPresent())lake=new int[]{b.get().x(),b.get().z()};}
        check(forest!=null&&lake!=null&&summit!=null,"Cascade natural sites missing");int logs=0,moss=0,ferns=0,water=0,snow=0,dark=0;
        for(int site=0;site<3;site++){int[] target=new int[][]{forest,lake,summit}[site];
            for(int cx=Math.floorDiv(target[0],16)-1;cx<=Math.floorDiv(target[0],16)+1;cx++)for(int cz=Math.floorDiv(target[1],16)-1;cz<=Math.floorDiv(target[1],16)+1;cz++){
                long chunkStart=System.nanoTime();var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);costs.add((System.nanoTime()-chunkStart)/1e6);var stamp=WorldgenVersionStamp.version(chunk);
                check(stamp!=null&&stamp.layout()==4&&stamp.environment()==environment&&stamp.terrain()==5,"Cascade chunk stamp lost");
                for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++){
                    var c=w.hydrology.columnAt(x,z);if(c.wet()){check(chunk.getBlockState(new BlockPos(x,c.bedY(),z)).isSolid(),"Unsealed actual Cascade water bed");if(site==1){water++;for(int y=c.bedY()+1;y<=c.waterY();y++)check(!chunk.getBlockState(new BlockPos(x,y,z)).isAir(),"Air gap in tarn");}}
                    for(int y=c.bedY();y<=c.bedY()+52;y++){var state=chunk.getBlockState(new BlockPos(x,y,z));
                        if(site==2){if(state.is(Blocks.SNOW_BLOCK))snow++;if(state.is(Blocks.DEEPSLATE)||state.is(Blocks.COBBLED_DEEPSLATE))dark++;}
                        if(site==0){if(state.is(Blocks.SPRUCE_LOG))logs++;if(state.is(Blocks.MOSS_BLOCK)||state.is(Blocks.MOSS_CARPET))moss++;if(state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN))ferns++;}
                        if(site==2&&c.bedY()>=w.vegetation.alpineEcology().upperLimitAt(x,z))check(!state.is(BlockTags.LOGS)&&!state.is(BlockTags.LEAVES),"Crown above Cascade treeline");
                    }
                }
            }
            System.out.println("CASCADE ACTUAL site="+site+" x="+target[0]+" z="+target[1]);
        }
        check(logs>100&&moss>20&&ferns>10&&water>100,"Actual Cascade ecology/water absent logs="+logs+" moss="+moss+" ferns="+ferns+" water="+water);
        check(snow>10&&dark>100,"Cascade actual summit lacks dark geology/snowfields snow="+snow+" dark="+dark);
        System.out.println("PASS CASCADE ACTUAL pineLogs="+logs+" moss="+moss+" ferns="+ferns+" lakeColumns="+water+" snowBlocks="+snow+" darkRock="+dark);
        costs.sort(Double::compare);System.out.println("CASCADE PERFORMANCE environment="+environment+" requests="+costs.size()+" medianMs="+costs.get(costs.size()/2)+" p95Ms="+costs.get((int)(costs.size()*.95))+" totalRequestMs="+costs.stream().mapToDouble(Double::doubleValue).sum()+" fixtureMs="+(System.nanoTime()-fixtureStart)/1e6+" metrics="+w.debugMetrics.snapshot()+" regions="+w.terrain.regionalStats());
    }
}
