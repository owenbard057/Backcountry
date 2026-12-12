package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
/** Open wet/dry buffers are actual low-relief terrain, not a decoration-only mask. */
public final class ProvinceAdjacencyGameTest {
    @GameTest(maxTicks=6000) public void openClimateBuffers(net.minecraft.gametest.framework.GameTestHelper helper){
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("transition_test")));
        if(level==null)throw new AssertionError("Missing transition fixture");
        var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();int[] dry=null,wet=null;
        for(int x=-7400;x<=7400&&(dry==null||wet==null);x+=192)for(int z=-7400;z<=7400;z+=192){
            if(w.provinces.influenceAt(x,z,TerrainStyle.MEADOW_PLAINS)<.999)continue;
            var raw=w.provinces.underlyingInfluencesAt(x,z);double original=0,moisture=0,hot=0;
            for(var p:raw){if(p.province().terrain().style()==TerrainStyle.MEADOW_PLAINS)original+=p.weight();moisture+=p.weight()*p.province().climate().moisture();if(p.province().climate().temperature()>=.85)hot+=p.weight();}
            if(original>.001||hot<.2||hot>.8)continue;
            if((dry==null&&moisture<.41||wet==null&&moisture>.8)&&!w.hydrology.columnAt(x,z).wet()){
                if(moisture<.41)dry=new int[]{x,z};else wet=new int[]{x,z};
            }
        }
        if(dry==null||wet==null)throw new AssertionError("Missing wet/dry contrasting borders");
        for(var target:new int[][]{dry,wet}){int grass=0,logs=0,min=999,max=-999;
            for(int cx=Math.floorDiv(target[0],16)-1;cx<=Math.floorDiv(target[0],16)+1;cx++)for(int cz=Math.floorDiv(target[1],16)-1;cz<=Math.floorDiv(target[1],16)+1;cz++){
                var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);var stamp=WorldgenVersionStamp.version(chunk);
                if(stamp==null||stamp.layout()!=5||stamp.environment()!=7||stamp.terrain()!=5)throw new AssertionError("New layout stamp missing");
                for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++){
                    int y=w.hydrology.columnAt(x,z).bedY();min=Math.min(min,y);max=Math.max(max,y);
                    if(chunk.getBlockState(new BlockPos(x,y,z)).is(Blocks.GRASS_BLOCK))grass++;
                    for(int dy=1;dy<=28;dy++)if(chunk.getBlockState(new BlockPos(x,y+dy,z)).is(BlockTags.LOGS))logs++;
                }
            }
            if(grass<500||logs>100||max-min>32)throw new AssertionError("Buffer became forest/cliff/empty ground: grass="+grass+" logs="+logs+" relief="+(max-min));
            System.out.println("PASS ACTUAL TRANSITION x="+target[0]+" z="+target[1]+" grass="+grass+" logs="+logs+" relief="+(max-min)+" climate="+w.climate.sampleAt(target[0],target[1]));
        }
        helper.succeed();
    }
}
