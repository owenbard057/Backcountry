package com.owenbard.backcountry_wilds;
import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Disposable actual chunks: mixed forest populations, saved revisions and alpine water seals. */
public final class BorderWaterGameTest {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    @GameTest(maxTicks=3600) public void mixedForestAndTarns(GameTestHelper helper){
        long started=System.nanoTime();int pine=0,jungle=0,water=0;
        for(String family:new String[]{"mixed","divide","granite"}){
            var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("fixes_"+family)));
            check(level!=null,"Missing current border fixture");var gen=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();var w=gen.context();
            var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());var encoded=ChunkGenerator.CODEC.encodeStart(ops,gen).getOrThrow();
            var restored=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
            check(encoded.getAsJsonObject().get("environment_revision").getAsInt()==6&&encoded.getAsJsonObject().get("terrain_revision").getAsInt()==5,"Current saved revisions lost");
            int tx=0,tz=0;boolean found=false;
            if(family.equals("mixed")){
                for(int x=-6000;x<=6000&&!found;x+=64)for(int z=-1024;z<=1024&&!found;z+=128){
                    double t=w.vegetation.ecology().influenceAt(x,z,TerrainStyle.TROPICAL_ARCHIPELAGO),d=w.surface.divideInfluence(x,z);
                    if(t<.1||t>.35||d>.8)continue;int h=w.terrain.elevationAt(x,z);if(h<=120||h>=225||w.terrain.slopeAt(x,z)>=.4)continue;var s=w.surface.sampleAt(x,z);
                    if(!s.water().wet()&&s.water().bedY()>120&&s.water().bedY()<225&&s.slope()<.4&&s.top().is(Blocks.GRASS_BLOCK)){tx=x;tz=z;found=true;}
                }
            }else{
                for(int cx=-3;cx<=3&&!found;cx++)for(int cz=-3;cz<=3&&!found;cz++){
                    var candidate=w.terrain.alpineBasins().descriptorAt(cx,cz);
                    if(candidate.isPresent()){tx=candidate.get().x();tz=candidate.get().z();found=true;}
                }
            }
            check(found,"No bounded natural test site for "+family);
            for(int cx=Math.floorDiv(tx,16)-1;cx<=Math.floorDiv(tx,16)+1;cx++)for(int cz=Math.floorDiv(tz,16)-1;cz<=Math.floorDiv(tz,16)+1;cz++){
                var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);var stamp=WorldgenVersionStamp.version(chunk);
                check(stamp!=null&&stamp.environment()==6&&stamp.terrain()==5,"Current chunk lacks revision stamp");
                for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++){
                    var column=w.hydrology.columnAt(x,z);int bed=column.bedY();
                    check(gen.getBaseColumn(x,z,level,level.getChunkSource().randomState()).getBlock(bed).isSolid(),"Geographic cap lacks solid support at "+x+","+bed+","+z);
                    if(column.wet())check(chunk.getBlockState(new BlockPos(x,bed,z)).isSolid(),"Actual sealed lake/stream floor lacks support at "+x+","+bed+","+z+" state="+chunk.getBlockState(new BlockPos(x,bed,z)));
                    if(!family.equals("mixed")&&column.wet()&&w.terrain.alpineLakePlaneAt(x,z)>=0){
                        water++;for(int y=bed+1;y<=column.waterY();y++){
                            var state=chunk.getBlockState(new BlockPos(x,y,z));
                            check(!state.isAir(),"Air hole in actual alpine lake water/ice fill");
                        }
                    }
                    if(family.equals("mixed"))for(int y=bed+1;y<=bed+48;y++){
                        var state=chunk.getBlockState(new BlockPos(x,y,z));if(state.is(Blocks.SPRUCE_LOG))pine++;if(state.is(Blocks.JUNGLE_LOG))jungle++;
                        if(y>=295&&w.vegetation.ecology().influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE)>.5)
                            check(!state.is(BlockTags.LOGS)&&!state.is(BlockTags.LEAVES),"Foreign crown escapes Divide cutoff");
                    }
                }
            }
            System.out.println("BORDER ACTUAL "+family+" site="+tx+","+tz);
        }
        check(pine>0&&jungle>0,"Forest transition did not contain both real tree populations: pine="+pine+" jungle="+jungle);
        check(water>100,"Actual tarn water missing");
        System.out.println("PASS actual forest/tarns pineLogs="+pine+" jungleLogs="+jungle+" lakeColumns="+water+" fixtureMs="+(System.nanoTime()-started)/1000000);helper.succeed();
    }
}
