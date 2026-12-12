package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import java.util.*;

/** Actual source water and dry bank blocks after scheduled fluid ticks. */
public final class ConnectedWaterGameTest {
    private record Bank(net.minecraft.server.level.ServerLevel level,BlockPos pos) {}
    @GameTest(maxTicks=1200) public void dryCourseBanksSurviveCarvers(GameTestHelper helper) {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("water_granite")));
        if(level==null||level.getSeed()!=0)throw new AssertionError("Missing seed-zero bank fixture");
        var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        var bank=new BlockPos(-5788,110,724);var planned=w.hydrology.columnAt(bank.getX(),bank.getZ());
        Backcountry.LOGGER.info("DRY BANK MODEL seed={} bank={} planned={} neighbors={}",level.getSeed(),bank,planned,
            List.of(w.hydrology.columnAt(bank.getX()-1,bank.getZ()),w.hydrology.columnAt(bank.getX()+1,bank.getZ()),w.hydrology.columnAt(bank.getX(),bank.getZ()-1),w.hydrology.columnAt(bank.getX(),bank.getZ()+1)));
        if(planned.wet())throw new AssertionError("Bank fixture is not modeled dry");
        for(var status:List.of(net.minecraft.world.level.chunk.status.ChunkStatus.SURFACE,net.minecraft.world.level.chunk.status.ChunkStatus.CARVERS,net.minecraft.world.level.chunk.status.ChunkStatus.FULL)) {
            var chunk=level.getChunkSource().getChunk(Math.floorDiv(bank.getX(),16),Math.floorDiv(bank.getZ(),16),status,true);
            Backcountry.LOGGER.info("DRY BANK STAGE requested={} actual={} block={}",status,chunk.getPersistedStatus(),chunk.getBlockState(bank));
            if(status!=net.minecraft.world.level.chunk.status.ChunkStatus.SURFACE&&(!chunk.getFluidState(bank).isEmpty()||chunk.getBlockState(bank).isAir()))
                throw new AssertionError("Carvers broke modeled dry bank at fluid-contact plane "+bank);
        }
        helper.succeed();
    }
    @GameTest(maxTicks=1200) public void connectedCoursesContainFluid(GameTestHelper helper) throws Exception {
        var banks=new ArrayList<Bank>();var forced=new ArrayList<Bank>();int sources=0;
        for(String mode:List.of("granite","northern","red")) {
            var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("water_"+mode)));
            if(level==null)throw new AssertionError("Missing fresh water dimension");
            var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();int x=0,z=0;boolean found=false;
            if(!mode.equals("red")) {
                var field=w.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);
                var watershed=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)field.get(w.hydrology);
                search:for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++)for(var course:watershed.coursesAt(cx,cz)) {
                    var p=course.points().get(course.points().size()/2);x=(int)Math.round(p.x());z=(int)Math.round(p.z());found=true;break search;
                }
            }else {
                search:for(int bx=-8192;bx<=8192;bx+=16)for(int bz=-8192;bz<=8192;bz+=128) {
                    if(Math.abs(w.terrain.redCanyon().tributaries().majorFieldAt(bx,bz))>.001)continue;
                    if(w.hydrology.columnAt(bx,bz).type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.RIVER){x=bx;z=bz;found=true;break search;}
                }
            }
            if(!found)throw new AssertionError("No real river fixture for "+mode);
            Backcountry.LOGGER.info("CONNECTED FLUID generating {} at {},{}",mode,x,z);
            int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16);
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++) {
                level.getChunk(cx+dx,cz+dz);level.setChunkForced(cx+dx,cz+dz,true);forced.add(new Bank(level,new BlockPos(cx+dx,0,cz+dz)));
            }
            int sampled=0;
            for(int bx=x-20;bx<=x+20;bx++)for(int bz=z-20;bz<=z+20;bz++) {
                var water=w.hydrology.columnAt(bx,bz);if(!water.wet()||water.waterfall())continue;
                var pos=new BlockPos(bx,water.waterY(),bz);
                if(!level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER))throw new AssertionError("Missing actual river water "+mode+" "+pos+" actual="+level.getBlockState(pos)+" planned="+water);
                level.scheduleTick(pos,Fluids.WATER,1);sampled++;sources++;
                for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                    var bank=w.hydrology.columnAt(bx+d[0],bz+d[1]);if(bank.wet())continue;
                    var bp=new BlockPos(bx+d[0],water.waterY(),bz+d[1]);
                    if(bank.bedY()<water.waterY()||level.getBlockState(bp).isAir()||!level.getFluidState(bp).isEmpty()) {
                        var contact=bp;
                        Backcountry.LOGGER.error("FLUID BANK DIAGNOSTIC mode={} seed={} revision={} water={} bank={} top={} contact={} contactBlock={} belowTop={} aboveTop={}",
                            mode,w.seed,w.terrainRevision,water,bank,bp,contact,level.getBlockState(contact),level.getBlockState(bp.below()),level.getBlockState(bp.above()));
                        throw new AssertionError("Missing solid river bank "+bp);
                    }
                    banks.add(new Bank(level,bp));
                }
            }
            if(sampled<20)throw new AssertionError("River fixture too small "+mode);
            Backcountry.LOGGER.info("CONNECTED FLUID {} generated sources={}",mode,sampled);
        }
        final int count=sources;
        helper.runAtTickTime(120,()-> {
            for(var bank:banks)if(!bank.level.getFluidState(bank.pos).isEmpty())throw new AssertionError("Fluid spilled over dry river bank "+bank.pos);
            for(var chunk:forced)chunk.level.setChunkForced(chunk.pos.getX(),chunk.pos.getZ(),false);
            Backcountry.LOGGER.info("CONNECTED ACTUAL FLUID sources={} dry-bank checks={} ticks=120",count,banks.size());helper.succeed();
        });
    }
}
