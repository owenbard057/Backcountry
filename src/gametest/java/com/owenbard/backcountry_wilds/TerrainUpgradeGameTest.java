package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import java.util.*;

public final class TerrainUpgradeGameTest {
    private record CliffCandidate(int x,int z,double slope) {}
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    @GameTest(maxTicks=2400) public void comparableChunkGenerationCosts(GameTestHelper helper) {
        var server=helper.getLevel().getServer();
        var old=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("water_granite")));
        var upgraded=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("terrain_granite")));
        check(old!=null&&upgraded!=null&&old.getSeed()==upgraded.getSeed(),"Missing comparable seeded dimensions");
        // Warm both pipelines away from the measured cold region; alternate pair order
        // so the upgraded dimension cannot always benefit from running second.
        old.getChunk(-900,900);upgraded.getChunk(-900,900);
        var before=new ArrayList<Double>();var after=new ArrayList<Double>();
        for(int z=0;z<4;z++)for(int x=0;x<4;x++) {
            for(int turn=0;turn<2;turn++) {
                boolean legacy=((x+z+turn)&1)==0;long start=System.nanoTime();
                (legacy?old:upgraded).getChunk(800+x,-800+z);
                (legacy?before:after).add((System.nanoTime()-start)/1e6);
            }
        }
        before.sort(Double::compare);after.sort(Double::compare);
        Backcountry.LOGGER.info("UPGRADE CHUNK COST requests=16 legacy_median_ms={} upgraded_median_ms={} legacy_p95_ms={} upgraded_p95_ms={}",
            before.get(8),after.get(8),before.get(15),after.get(15));helper.succeed();
    }
    @GameTest(maxTicks=2400) public void upgradedCodecAndActualColumns(GameTestHelper helper) {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("terrain_all")));
        check(level!=null,"Missing terrain-upgrade fixture");var generator=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();
        var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());var encoded=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        var decoded=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        decoded.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        check(decoded.context().layoutRevision==2&&decoded.context().terrainRevision==1&&decoded.context().environmentRevision==1,"Upgrade revisions lost on reload");
        var legacyJson=encoded.deepCopy().getAsJsonObject();legacyJson.remove("terrain_revision");
        var legacy=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,legacyJson).getOrThrow();
        legacy.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        check(legacy.context().terrainRevision==0,"Missing terrain revision changes old saves");
        int columns=0,recesses=0,coal=0,iron=0,caves=0;
        for(String name:List.of("granite","red","northern","divide")) {
            var provinceLevel=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("terrain_"+name)));
            check(provinceLevel!=null,"Missing upgraded province dimension");
            var g=(BackcountryChunkGenerator)provinceLevel.getChunkSource().getGenerator();var w=g.context();
            int bx=0,bz=0;double best=-1;var candidates=new ArrayList<CliffCandidate>();
            for(int x=-1024;x<=1024;x+=64)for(int z=-1024;z<=1024;z+=64) {
                double slope=w.terrain.slopeAt(x,z);candidates.add(new CliffCandidate(x,z,slope));if(slope>best){best=slope;bx=x;bz=z;}
            }
            candidates.sort(Comparator.comparingDouble(CliffCandidate::slope).reversed());int verified=0;
            for(var candidate:candidates.subList(0,Math.min(32,candidates.size()))) {
                int predicted=0;
                for(int dx=-8;dx<=8;dx+=4)for(int dz=-8;dz<=8;dz+=4) {
                    int x=candidate.x()+dx,z=candidate.z()+dz,bed=w.hydrology.columnAt(x,z).bedY();
                    for(int y=Math.max(65,bed-32);y<bed;y++)if(w.surface.cliffRecessAt(x,y,z))predicted++;
                }
                if(predicted>verified){verified=predicted;bx=candidate.x();bz=candidate.z();}
                if(verified>=10)break;
            }
            Backcountry.LOGGER.info("UPGRADE GEO FIXTURE province={} x={} z={} predicted={} seed={}",name,bx,bz,verified,level.getSeed());
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)provinceLevel.getChunk(Math.floorDiv(bx,16)+dx,Math.floorDiv(bz,16)+dz);
            for(int x=bx-8;x<bx+8;x+=2)for(int z=bz-8;z<bz+8;z+=2) {
                var water=w.hydrology.columnAt(x,z);var column=g.getBaseColumn(x,z,provinceLevel,provinceLevel.getChunkSource().randomState());columns++;
                for(int y=65;y<water.bedY();y++)if(w.surface.cliffRecessAt(x,y,z)) {
                    recesses++;check(column.getBlock(y).isAir(),"Base-column query refills a recess");
                    check(provinceLevel.getBlockState(new BlockPos(x,y,z)).isAir(),"Actual chunk refills a recess");
                }
                for(int y=-48;y<24;y++) {
                    var block=provinceLevel.getBlockState(new BlockPos(x,y,z));
                    if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(block.is(Blocks.IRON_ORE)||block.is(Blocks.DEEPSLATE_IRON_ORE))iron++;
                    if(block.isAir())caves++;
                }
            }
        }
        Backcountry.LOGGER.info("UPGRADE ACTUAL columns={} recesses={} coal={} iron={} caves={}",columns,recesses,coal,iron,caves);
        check(columns==256&&recesses>10,"New geology not exercised in real chunks");
        check(coal>0&&iron>0&&caves>0,"Delegated ores/caves disappeared");
        helper.succeed();
    }
    @GameTest(maxTicks=2400) public void sharedCoursesContainFluid(GameTestHelper helper) throws Exception {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("terrain_granite")));
        var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        var field=w.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);
        var watershed=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)field.get(w.hydrology);
        int x=0,z=0;boolean found=false;
        search:for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++)for(var course:watershed.coursesAt(cx,cz)) {
            var p=course.points().get(course.points().size()/2);x=(int)Math.round(p.x());z=(int)Math.round(p.z());found=true;break search;
        }
        check(found,"No shared-drainage real-water fixture");int chunkX=Math.floorDiv(x,16),chunkZ=Math.floorDiv(z,16);
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){level.getChunk(chunkX+dx,chunkZ+dz);level.setChunkForced(chunkX+dx,chunkZ+dz,true);}
        var banks=new ArrayList<BlockPos>();int samples=0;
        for(int bx=x-18;bx<=x+18;bx++)for(int bz=z-18;bz<=z+18;bz++) {
            var water=w.hydrology.columnAt(bx,bz);if(!water.wet()||water.waterfall())continue;
            var pos=new BlockPos(bx,water.waterY(),bz);check(!level.getFluidState(pos).isEmpty(),"Missing actual shared-drainage water");
            level.scheduleTick(pos,Fluids.WATER,1);samples++;
            for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                var bank=w.hydrology.columnAt(bx+d[0],bz+d[1]);if(bank.wet())continue;
                var bp=new BlockPos(bx+d[0],water.waterY(),bz+d[1]);
                check(bank.bedY()>=water.waterY()&&!level.getBlockState(bp).isAir()&&level.getFluidState(bp).isEmpty(),"Missing solid shared-water bank at contact plane "+bp);
                banks.add(bp);
            }
        }
        check(samples>20,"Shared water fixture too small");final int count=samples;
        helper.runAtTickTime(120,()->{
            for(var bank:banks)check(level.getFluidState(bank).isEmpty(),"Shared water spilled after fluid ticks at "+bank);
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)level.setChunkForced(chunkX+dx,chunkZ+dz,false);
            Backcountry.LOGGER.info("UPGRADE FLUID sources={} dry banks={} ticks=120",count,banks.size());helper.succeed();
        });
    }
}
