package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import java.util.*;

public final class TropicalGameTest {
    private static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    private static ServerLevel level(GameTestHelper helper){return Objects.requireNonNull(helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_tropical"))));}
    private static void chunks(ServerLevel level,int x,int z,int radius){for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)level.getChunk(Math.floorDiv(x,16)+dx,Math.floorDiv(z,16)+dz);}
    @GameTest(maxTicks=2400) public void islandStreamAndCascadeReachOcean(GameTestHelper helper) throws ReflectiveOperationException {
        var level=level(helper);var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        var field=com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);
        var watershed=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)field.get(w.hydrology);
        com.owenbard.backcountry_wilds.hydrology.engine.ConnectedDrainage.Course selected=null;
        search:for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++)for(var course:watershed.coursesAt(cx,cz)) {
            var end=course.points().getLast();var terminal=w.hydrology.columnAt((int)Math.round(end.x()),(int)Math.round(end.z()));
            boolean cascade=false;
            for(int i=1;i<course.points().size();i++) {
                var a=course.points().get(i-1);var b=course.points().get(i);
                cascade|=w.hydrology.columnAt((int)Math.round((a.x()+b.x())/2),(int)Math.round((a.z()+b.z())/2)).waterfall();
            }
            if(course.length()>=200&&cascade&&terminal.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.OCEAN){selected=course;break search;}
        }
        check(selected!=null,"No complete island stream fixture");
        var sources=new ArrayList<BlockPos>();var banks=new ArrayList<BlockPos>();var forced=new HashSet<net.minecraft.world.level.ChunkPos>();int falls=0;
        for(int i=1;i<selected.points().size();i++) {
            var a=selected.points().get(i-1);var b=selected.points().get(i);
            int x=(int)Math.round((a.x()+b.x())/2),z=(int)Math.round((a.z()+b.z())/2);chunks(level,x,z,1);
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){int cx=(x>>4)+dx,cz=(z>>4)+dz;if(forced.add(new net.minecraft.world.level.ChunkPos(cx,cz)))level.setChunkForced(cx,cz,true);}
            var water=w.hydrology.columnAt(x,z);check(water.wet(),"Dry island stream segment");
            var p=new BlockPos(x,water.waterY(),z);check(level.getFluidState(p).is(FluidTags.WATER),"Missing actual island stream "+p);sources.add(p);level.scheduleTick(p,Fluids.WATER,1);
            if(water.waterfall())falls++;
            else for(int side:new int[]{-1,1}) {
                double dx=b.x()-a.x(),dz=b.z()-a.z(),norm=Math.max(.001,Math.hypot(dx,dz)),width=Math.max(a.width(),b.width())+3;
                int bx=x+(int)Math.round(-dz/norm*width*side),bz=z+(int)Math.round(dx/norm*width*side);
                var bank=w.hydrology.columnAt(bx,bz);if(bank.wet())continue;
                var wall=new BlockPos(bx,water.waterY(),bz);check(!level.getBlockState(wall).isAir()&&level.getFluidState(wall).isEmpty(),"Unsealed stream wall "+wall);banks.add(wall);
            }
        }
        var end=selected.points().getLast();var ocean=new BlockPos((int)Math.round(end.x()),64,(int)Math.round(end.z()));chunks(level,ocean.getX(),ocean.getZ(),1);
        check(level.getFluidState(ocean).is(FluidTags.WATER)&&falls>0&&!banks.isEmpty(),"Missing actual sea terminal / cascades / bank coverage");final int cascadeCount=falls;
        helper.runAtTickTime(180,()->{
            for(var p:sources)check(level.getFluidState(p).is(FluidTags.WATER),"Stream drained after fluid ticks "+p);
            for(var p:banks)check(level.getFluidState(p).isEmpty(),"Stream breached dry side wall "+p);
            check(level.getFluidState(ocean).isSource(),"Stream lacks stable ocean terminal");
            for(var c:forced)level.setChunkForced(c.x(),c.z(),false);
            Backcountry.LOGGER.info("TROPICAL STREAM ACTUAL seed={} wetSegments={} cascades={} sealedBanks={} ocean={} ticks=180",w.seed,sources.size(),cascadeCount,banks.size(),ocean);helper.succeed();
        });
    }
    @GameTest(maxTicks=2400) public void tropicalCodecCoralAndJungle(GameTestHelper helper) {
        var level=level(helper);var gen=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();var w=gen.context();
        var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());var json=ChunkGenerator.CODEC.encodeStart(ops,gen).getOrThrow();
        var reload=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        reload.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        check(reload.context().environmentRevision==2&&reload.context().terrainRevision==1,"Tropical codec lost revisions");
        int rx=0,rz=0,jx=0,jz=0,px=0,pz=0;boolean reef=false,jungle=false,palms=false;
        for(int x=-2400;x<=2400;x+=24)for(int z=-2400;z<=2400;z+=24) {
            int h=w.terrain.elevationAt(x,z);var g=w.terrain.tropical().geographyAt(x,z);
            if(!reef&&h>=46&&h<=57&&g.reef()>.55&&w.terrain.slopeAt(x,z)<.25){rx=x;rz=z;reef=true;}
            if(!jungle&&h>90&&h<180&&w.terrain.slopeAt(x,z)<.25&&g.volcanic()<.05){jx=x;jz=z;jungle=true;}
            if(!palms&&h>=65&&h<=70&&w.surface.sampleAt(x,z).top().is(Blocks.SAND)&&w.terrain.slopeAt(x,z)<.20){px=x;pz=z;palms=true;}
            if(reef&&jungle&&palms)break;
        }
        check(reef&&jungle&&palms,"Missing reef/jungle/beach acceptance sites");
        int coral=0,logs=0,leaves=0,ground=0,moss=0,ores=0,caves=0;
        long[] costs=new long[3];int[][] sites={{rx,rz},{jx,jz},{px,pz}};
        for(int i=0;i<sites.length;i++) {
            int x=sites[i][0],z=sites[i][1];long start=System.nanoTime();chunks(level,x,z,2);costs[i]=System.nanoTime()-start;
            for(int bx=x-24;bx<=x+24;bx++)for(int bz=z-24;bz<=z+24;bz++) {
                int bed=w.hydrology.columnAt(bx,bz).bedY();
                if(i==0)for(int y=bed;y<=64;y++){var block=level.getBlockState(new BlockPos(bx,y,bz));if(block.is(BlockTags.CORAL_BLOCKS))coral++;}
                else for(int y=bed;y<=bed+38;y++) {
                    var block=level.getBlockState(new BlockPos(bx,y,bz));
                    if(block.is(Blocks.JUNGLE_LOG))logs++;if(block.is(Blocks.JUNGLE_LEAVES))leaves++;
                    if(block.is(Blocks.FERN)||block.is(Blocks.LARGE_FERN)||block.is(Blocks.AZALEA)||block.is(Blocks.SHORT_GRASS))ground++;
                    if(block.is(Blocks.MOSS_BLOCK))moss++;
                }
                if(i==1&&((bx-x)%4==0)&&((bz-z)%4==0))for(int y=-48;y<24;y++) {
                    var block=level.getBlockState(new BlockPos(bx,y,bz));if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE)||block.is(BlockTags.IRON_ORES)||block.is(Blocks.DIAMOND_ORE)||block.is(Blocks.DEEPSLATE_DIAMOND_ORE))ores++;
                    if(block.isAir())caves++;
                }
            }
        }
        check(coral>20,"Native coral missing on reef: "+coral);check(logs>80&&leaves>500&&ground>100&&moss>20,"Sparse/missing tropical ecology "+logs+"/"+leaves+"/"+ground+"/"+moss);
        check(ores>10&&caves>10,"Underground survival resources missing");
        Backcountry.LOGGER.info("TROPICAL ACTUAL seed={} reef={},{} jungle={},{} palms={},{} coral={} logs={} leaves={} ground={} moss={} ores={} caveAir={} batch25chunk_ms={}",w.seed,rx,rz,jx,jz,px,pz,coral,logs,leaves,ground,moss,ores,caves,Arrays.toString(Arrays.stream(costs).mapToDouble(n->n/1e6).toArray()));
        helper.succeed();
    }
    @GameTest(maxTicks=2400) public void tropicalSeaAndLavaContained(GameTestHelper helper) {
        var level=level(helper);var gen=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();var w=gen.context();
        TropicalIslandLandform.Island volcano=null;
        search:for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){var i=w.terrain.tropical().islandAt(x,z);if(i.volcano()){volcano=i;break search;}}
        check(volcano!=null,"No volcanic fixture");int vx=(int)Math.round(volcano.x()),vz=(int)Math.round(volcano.z());
        chunks(level,vx,vz,6);int plane=w.terrain.lavaPlaneAt(vx,vz);check(plane>100,"Missing contained crater lava plane");
        List<BlockPos> sources=new ArrayList<>(),rim=new ArrayList<>();
        for(int x=vx-25;x<=vx+25;x+=3)for(int z=vz-25;z<=vz+25;z+=3)if(w.terrain.lavaPlaneAt(x,z)>=0) {
            var p=new BlockPos(x,plane,z);check(level.getFluidState(p).is(FluidTags.LAVA),"Missing actual crater lava "+p);sources.add(p);level.scheduleTick(p,Fluids.LAVA,1);
            check(gen.getBaseColumn(x,z,level,level.getChunkSource().randomState()).getBlock(plane).is(Blocks.LAVA),"Lava base query disagreement");
        }
        for(int i=0;i<48;i++) {
            double a=i*Math.PI/24;var p=new BlockPos(vx+(int)Math.round(Math.cos(a)*60),plane,vz+(int)Math.round(Math.sin(a)*60));
            check(!level.getBlockState(p).isAir()&&level.getFluidState(p).isEmpty(),"Crater rim hole "+p);rim.add(p);
        }
        for(int x=vx-72;x<=vx+72;x++)for(int z=vz-72;z<=vz+72;z++) {
            if(w.terrain.lavaPlaneAt(x,z)>=0)continue;
            boolean edge=false;for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})edge|=w.terrain.lavaPlaneAt(x+d[0],z+d[1])>=0;
            if(edge) {
                var p=new BlockPos(x,plane,z);
                check(!level.getBlockState(p).isAir()&&level.getFluidState(p).isEmpty(),"Lava reservoir has an exposed side / unfilled crater shelf "+p);
                rim.add(p);
            }
        }
        int ox=0,oz=0;boolean found=false;
        ocean:for(int x=0;x<=2000;x+=64)for(int z=0;z<=2000;z+=64)if(w.terrain.elevationAt(x,z)<25){ox=x;oz=z;found=true;break ocean;}
        check(found,"Missing deep ocean fixture");chunks(level,ox,oz,2);
        List<BlockPos> sea=new ArrayList<>();
        for(int x=ox-12;x<=ox+12;x+=3)for(int z=oz-12;z<=oz+12;z+=3) {
            var water=w.hydrology.columnAt(x,z);check(water.wet()&&water.waterY()==64,"Uneven sea model");var p=new BlockPos(x,64,z);
            check(level.getFluidState(p).is(FluidTags.WATER)&&level.getFluidState(p).isSource(),"Missing sea source");sea.add(p);level.scheduleTick(p,Fluids.WATER,1);
            int floor=water.bedY();check(!level.getBlockState(new BlockPos(x,floor,z)).isAir()&&level.getFluidState(new BlockPos(x,floor,z)).isEmpty(),"Unsealed seabed");
            check(gen.getBaseColumn(x,z,level,level.getChunkSource().randomState()).getBlock(floor).is(Blocks.STONE),"Seafloor base-column mismatch");
        }
        final int seaX=ox,seaZ=oz;
        for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++)level.setChunkForced((vx>>4)+dx,(vz>>4)+dz,true);
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)level.setChunkForced((seaX>>4)+dx,(seaZ>>4)+dz,true);
        helper.runAtTickTime(180,()-> {
            for(var p:sources)check(level.getFluidState(p).is(FluidTags.LAVA),"Lava lost after ticks");
            for(var p:rim)check(level.getFluidState(p).isEmpty(),"Lava escaped rim after ticks");
            for(var p:sea)check(level.getFluidState(p).isSource(),"Ocean drained after ticks");
            for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++)level.setChunkForced((vx>>4)+dx,(vz>>4)+dz,false);
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)level.setChunkForced((seaX>>4)+dx,(seaZ>>4)+dz,false);
            Backcountry.LOGGER.info("TROPICAL FLUID seed={} lava={},{} plane={} sources={} rim={} sea={} ticks=180",w.seed,vx,vz,plane,sources.size(),rim.size(),sea.size());helper.succeed();
        });
    }
}
