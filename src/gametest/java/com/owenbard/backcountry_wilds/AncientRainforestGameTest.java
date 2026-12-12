package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class AncientRainforestGameTest {
    @GameTest(maxTicks=6000) public void forestCoastAndOffshore(net.minecraft.gametest.framework.GameTestHelper helper){
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("ancient_test")));
        if(level==null)throw new AssertionError("Missing rainforest fixture");
        var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        int[] forest=null,coast=null,stack=null,beach=null;
        for(int x=-2400;x<=2400;x+=32)for(int z=-2400;z<=2400;z+=32){var g=w.terrain.rainforest().coastAt(x,z);double h=w.terrain.rainforest().sampleAt(x,z).height();
            if(stack==null&&g.stack()>.8&&h>84)stack=new int[]{x,z};
            if(coast==null&&g.distance()>12&&g.distance()<40&&g.headland()>.7)coast=new int[]{x,z};
            if(beach==null&&g.beach()>.9&&g.distance()>45&&g.distance()<130&&g.stack()<.1&&h<63.5)beach=new int[]{x,z};
            if(forest==null&&g.distance()>300&&g.distance()<900&&h>80&&h<180&&w.terrain.slopeAt(x,z)<.2){var s=w.surface.sampleAt(x,z);if(!s.water().wet()&&s.soilDepth()>0&&s.vegetation().canopyDensity()>.7)forest=new int[]{x,z};}}
        if(forest==null||coast==null||stack==null||beach==null)throw new AssertionError("Natural rainforest scenes missing");
        int logs=0,leaves=0,moss=0,ferns=0,tallest=0,dark=0,water=0,sand=0,tidal=0;var costs=new java.util.ArrayList<Double>();
        for(int scene=0;scene<4;scene++){int[] p=new int[][]{forest,coast,stack,beach}[scene];
            for(int cx=Math.floorDiv(p[0],16)-1;cx<=Math.floorDiv(p[0],16)+1;cx++)for(int cz=Math.floorDiv(p[1],16)-1;cz<=Math.floorDiv(p[1],16)+1;cz++){
                long start=System.nanoTime();var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);costs.add((System.nanoTime()-start)/1e6);
                var stamp=WorldgenVersionStamp.version(chunk);if(stamp==null||stamp.layout()!=6||stamp.environment()!=8)throw new AssertionError("Wrong rainforest revision");
                for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++){
                    var c=w.hydrology.columnAt(x,z);if(c.wet()){water++;if(!chunk.getBlockState(new BlockPos(x,c.bedY(),z)).isSolid())throw new AssertionError("Unsealed coastal water bed");}
                    if(scene==3){if(chunk.getBlockState(new BlockPos(x,c.bedY(),z)).is(Blocks.SAND))sand++;var shore=w.terrain.rainforest().coastAt(x,z);if(shore.distance()>20&&shore.beach()>.8&&c.wet()&&chunk.getBlockState(new BlockPos(x,64,z)).is(Blocks.WATER))tidal++;}
                    for(int y=c.bedY();y<=c.bedY()+60;y++){var state=chunk.getBlockState(new BlockPos(x,y,z));if(scene==0){if(state.is(BlockTags.LOGS)){logs++;tallest=Math.max(tallest,y-c.bedY());}if(state.is(BlockTags.LEAVES))leaves++;if(state.is(Blocks.MOSS_BLOCK)||state.is(Blocks.MOSS_CARPET))moss++;if(state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN))ferns++;}else if(state.is(Blocks.ANDESITE)||state.is(Blocks.DEEPSLATE)||state.is(Blocks.TUFF))dark++;}
                }
            }
            System.out.println("RAINFOREST ACTUAL scene="+scene+" location="+java.util.Arrays.toString(p));
        }
        if(logs<100||leaves<300||moss<100||ferns<50||tallest<28||dark<100||water<50||sand<50||tidal<10)throw new AssertionError("Rainforest incomplete logs="+logs+" leaves="+leaves+" moss="+moss+" ferns="+ferns+" tallest="+tallest+" rock="+dark+" ocean="+water+" sand="+sand+" tidePools="+tidal);
        costs.sort(Double::compare);System.out.println("RAINFOREST ACTUAL PASS logs="+logs+" leaves="+leaves+" moss="+moss+" ferns="+ferns+" tallest="+tallest+" dark="+dark+" water="+water+" sand="+sand+" tidePools="+tidal+" medianRequestMs="+costs.get(costs.size()/2)+" totalRequestMs="+costs.stream().mapToDouble(Double::doubleValue).sum());helper.succeed();
    }
}
