package com.owenbard.backcountry_wilds;

import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** Real blocks, vanilla underground resources, and saved fourth-province membership. */
public final class NorthernDivideGameTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    @GameTest public void divideResourcesWaterSnowAndSavedSet(GameTestHelper helper) {
        var server=helper.getLevel().getServer();
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_divide")));
        var all=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_four")));
        check(level!=null&&all!=null,"Divide test dimensions absent");
        var generator=(BackcountryChunkGenerator)all.getChunkSource().getGenerator();
        var ops=RegistryOps.create(JsonOps.INSTANCE,all.registryAccess());
        var encoded=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        check(encoded.getAsJsonObject().getAsJsonArray("province_set").size()==4,"Fourth province not serialized");
        var decoded=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        decoded.createState(all.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),all.getChunkSource().randomState(),all.getSeed());
        check(decoded.context().provinces.registeredProvinces().size()==4,"Fourth province lost on reload");
        check(decoded.context().layoutRevision==1&&decoded.context().provinces.settings().cellSize()==12000,"New footprint not saved on reload");
        check(decoded.context().environmentRevision==1,"New water/palette revision lost on reload");
        var old=encoded.deepCopy().getAsJsonObject();old.remove("layout_revision");
        old.remove("environment_revision");
        var legacy=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,old).getOrThrow();
        legacy.createState(all.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),all.getChunkSource().randomState(),all.getSeed());
        check(legacy.context().layoutRevision==0&&legacy.context().provinces.settings().cellSize()==24000,"Old saved layout changed");
        check(legacy.context().environmentRevision==0,"Old saved hydrology/palette changed");
        var dispatcher=server.getCommands().getDispatcher();
        var source=server.createCommandSourceStack().withLevel(all);
        try {
            check(dispatcher.execute("backcountry_wilds provinces",source)==1,"Province list not registered");
            check(dispatcher.execute("backcountry_wilds where",source)==1,"Province description not registered");
            for(String name:java.util.List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide"))
                check(dispatcher.execute("backcountry_wilds locate "+name,source)==1,"Real locate command failed: "+name);
            check(dispatcher.execute("backcountry_wilds locate unknown",source)==0,"Unknown province command not handled");
        }catch(com.mojang.brigadier.exceptions.CommandSyntaxException e){throw new AssertionError("Province commands unavailable",e);}
        var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        int px=0,pz=0;boolean found=false;
        search:for(int x=-4096;x<=4096;x+=128)for(int z=-4096;z<=4096;z+=128) {
            var s=world.surface.sampleAt(x,z);
            if(s.soilDepth()>0&&s.vegetation().canopyDensity()>.55&&s.slope()<.2&&!s.water().wet()){px=x;pz=z;found=true;break search;}
        }
        check(found,"No traversable Divide forest");
        int wood=0,coal=0,iron=0,diamond=0,caves=0;
        for(int cx=Math.floorDiv(px,16)-1;cx<=Math.floorDiv(px,16)+1;cx++)for(int cz=Math.floorDiv(pz,16)-1;cz<=Math.floorDiv(pz,16)+1;cz++) {
            var chunk=level.getChunk(cx,cz);
            for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
                int x=cx*16+dx,z=cz*16+dz;var col=world.hydrology.columnAt(x,z);
                check(chunk.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK),"Divide lost bedrock");
                for(int y=-59;y<=col.bedY()+22;y++) {
                    var block=chunk.getBlockState(new BlockPos(x,y,z));
                    if(block.is(net.minecraft.tags.BlockTags.LOGS))wood++;
                    if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(block.is(net.minecraft.tags.BlockTags.IRON_ORES))iron++;
                    if(block.is(Blocks.DIAMOND_ORE)||block.is(Blocks.DEEPSLATE_DIAMOND_ORE))diamond++;
                    if(y<24&&block.isAir())caves++;
                }
            }
        }
        check(wood>0&&coal>0&&iron>0&&diamond>0&&caves>0,"Divide missing survival resources");
        int lakes=0,streams=0;
        search:for(int cx=-4;cx<=4;cx++)for(int cz=-4;cz<=4;cz++) {
            var chain=world.terrain.divide().chainAt(cx,cz);if(chain.basins().isEmpty())continue;
            for(var basin:chain.basins()) {
                int x=(int)Math.round(basin.x()),z=(int)Math.round(basin.z());
                var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                var water=world.hydrology.columnAt(x,z);
                check(water.wet()&&chunk.getBlockState(new BlockPos(x,water.waterY(),z)).is(Blocks.WATER),"Glacial lake not filled in actual chunk");lakes++;
            }
            for(var reach:chain.route()) {
                int x=(int)Math.round(reach.x()),z=(int)Math.round(reach.z());var d=world.terrain.divide().sampleAt(x,z);
                if(d.streamLevel()<0)continue;var water=world.hydrology.columnAt(x,z);
                var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                check(water.wet()&&chunk.getBlockState(new BlockPos(x,water.waterY(),z)).is(Blocks.WATER),"Lake-chain creek has actual dry gap");streams++;
            }
            if(lakes>=3&&streams>0)break search;
        }
        check(lakes>=3&&streams>0,"Actual Divide lake chain absent");
        int snow=0,barren=0;
        search:for(int x=-6000;x<=6000;x+=96)for(int z=-6000;z<=6000;z+=96) {
            var s=world.surface.sampleAt(x,z);if(world.terrain.elevationAt(x,z)<425||!s.snow())continue;
            var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
            for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
                int bx=chunk.getPos().getMinBlockX()+dx,bz=chunk.getPos().getMinBlockZ()+dz;var surface=world.surface.sampleAt(bx,bz);int y=surface.water().bedY();
                if(world.terrain.elevationAt(bx,bz)<420)continue;
                check(surface.vegetation().canopyDensity()==0,"Summit forest");barren++;
                if(chunk.getBlockState(new BlockPos(bx,y+1,bz)).is(Blocks.SNOW)) {
                    check(!chunk.getBlockState(new BlockPos(bx,y,bz)).isAir(),"Floating Divide snow");snow++;
                }
            }
            if(snow>10)break search;
        }
        check(snow>10&&barren>10,"No supported barren snow summit");
        int snowBlocks=0;
        search:for(int x=-6000;x<=6000;x+=48)for(int z=-6000;z<=6000;z+=48) {
            int depth=world.surface.snowDepthAt(x,z);if(depth==0)continue;
            var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
            for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
                int bx=chunk.getPos().getMinBlockX()+dx,bz=chunk.getPos().getMinBlockZ()+dz,bed=world.hydrology.columnAt(bx,bz).bedY();
                for(int y=bed+1;y<=bed+3;y++)if(chunk.getBlockState(new BlockPos(bx,y,bz)).is(Blocks.SNOW_BLOCK)) {
                    check(!chunk.getBlockState(new BlockPos(bx,y-1,bz)).isAir(),"Floating snow deposit");snowBlocks++;
                }
            }
            if(snowBlocks>20)break search;
        }
        check(snowBlocks>20,"Missing full snow-block deposits on real ledges");
        Backcountry.LOGGER.info("DIVIDE SHELTERED SNOW BLOCKS {}",snowBlocks);
        Backcountry.LOGGER.info("DIVIDE REAL BLOCKS wood={} coal={} iron={} diamond={} caveAir={} lakes={} streamSamples={} snow={} barren={}",wood,coal,iron,diamond,caves,lakes,streams,snow,barren);
        helper.succeed();
    }
}
