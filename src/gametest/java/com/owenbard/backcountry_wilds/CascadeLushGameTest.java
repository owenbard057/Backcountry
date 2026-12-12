package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
/** New ecology in real chunks, including the newly forested upper slope. */
public final class CascadeLushGameTest {
    @GameTest(maxTicks=6000) public void lushUpperForestAndWater(net.minecraft.gametest.framework.GameTestHelper helper){
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("cascade_lush_test")));
        CascadeGameTest.validate(helper,level,7);
        var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        int px=0,pz=0;double best=0;
        for(int x=-1800;x<=1800;x+=64)for(int z=-1800;z<=1800;z+=64){int h=w.terrain.elevationAt(x,z);if(h<330||h>=370||w.terrain.slopeAt(x,z)>.75)continue;var s=w.surface.sampleAt(x,z);double density=s.vegetation().canopyDensity();if(s.soilDepth()>0&&!s.water().wet()&&density>best){best=density;px=x;pz=z;}}
        if(best<.08)throw new AssertionError("No newly suitable upper Cascade forest");
        int logs=0,snow=0;
        for(int cx=Math.floorDiv(px,16)-2;cx<=Math.floorDiv(px,16)+2;cx++)for(int cz=Math.floorDiv(pz,16)-2;cz<=Math.floorDiv(pz,16)+2;cz++){
            var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);
            for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++){
                int y=w.hydrology.columnAt(x,z).bedY();
                for(int dy=1;dy<=30;dy++){var b=chunk.getBlockState(new BlockPos(x,y+dy,z));if(b.is(Blocks.SPRUCE_LOG))logs++;if(y<370&&b.is(Blocks.SNOW_BLOCK))snow++;}
            }
        }
        if(logs<10||snow!=0)throw new AssertionError("Upper Cascade greenery missing or low snow persists: logs="+logs+" snow="+snow);
        System.out.println("PASS CASCADE UPPER FOREST x="+px+" z="+pz+" logs="+logs+" snow="+snow+" suitableCanopy="+best);helper.succeed();
    }
}
