package com.owenbard.backcountry_wilds;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

public final class RedCanyonGameTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    @GameTest public void mixedWorldAndRedResources(GameTestHelper helper) {
        var server=helper.getLevel().getServer();
        var red=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_red")));
        var mixed=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_mixed")));
        check(red!=null&&mixed!=null,"Mixed Backcountry and red test worlds were not loaded");
        var generator=(BackcountryChunkGenerator)mixed.getChunkSource().getGenerator();
        check(generator.context().provinces.registeredProvinces().size()==2,"Normal Backcountry world remains single-province");
        var ops=RegistryOps.create(JsonOps.INSTANCE,mixed.registryAccess());
        JsonElement encoded=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        check(encoded.getAsJsonObject().get("province").getAsString().equals("all"),"Mixed mode missing from saved generator");
        var decoded=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        decoded.createState(mixed.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),mixed.getChunkSource().randomState(),mixed.getSeed());
        var legacyJson=encoded.deepCopy().getAsJsonObject();legacyJson.remove("province");
        var legacy=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,legacyJson).getOrThrow();
        legacy.createState(mixed.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),mixed.getChunkSource().randomState(),mixed.getSeed());
        check(legacy.context().provinces.registeredProvinces().size()==1&&legacy.context().provinces.provinceAt(0,0).id().equals(Backcountry.id("granite_highlands")),"Old saved generator changed province");
        int interiors=0;
        for(boolean wantRed:new boolean[]{false,true}) {
            boolean found=false;
            search:for(int x=-48000;x<=48000;x+=1024)for(int z=-48000;z<=48000;z+=1024) {
                double weight=generator.context().surface.redInfluence(x,z);if(weight!=(wantRed?1:0))continue;
                check(decoded.context().terrain.elevationAt(x,z)==generator.context().terrain.elevationAt(x,z),"Reload changed mixed terrain");
                var chunk=mixed.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));var water=generator.context().hydrology.columnAt(x,z);
                check(!chunk.getBlockState(new BlockPos(x,water.bedY(),z)).isAir(),"Mixed province missing actual terrain");
                check(chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15)>=water.bedY(),"Mixed heightmap stale");
                found=true;interiors++;break search;
            }
            check(found,"A pure province interior is unreachable");
        }
        var rg=(BackcountryChunkGenerator)red.getChunkSource().getGenerator();var world=rg.context();
        int coal=0,iron=0,diamond=0,air=0,sandstone=0,columns=0;
        for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++) {
            var chunk=red.getChunk(cx,cz);
            for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
                int x=cx*16+dx,z=cz*16+dz;var w=world.hydrology.columnAt(x,z);columns++;
                check(chunk.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK),"Red bedrock missing");
                for(int y=-59;y<=w.bedY();y++) {
                    var block=chunk.getBlockState(new BlockPos(x,y,z));
                    if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(block.is(net.minecraft.tags.BlockTags.IRON_ORES))iron++;
                    if(block.is(Blocks.DIAMOND_ORE)||block.is(Blocks.DEEPSLATE_DIAMOND_ORE))diamond++;
                    if(y<24&&block.isAir())air++;
                    if(block.is(Blocks.RED_SANDSTONE)||block.is(Blocks.SANDSTONE))sandstone++;
                }
            }
        }
        check(coal>0&&iron>0&&diamond>0&&air>0&&sandstone>0,"Red resources/caves/geology missing");
        for(int cx=-24;cx<=24;cx++)for(int cz=-24;cz<=24;cz++) {
            var f=world.terrain.redCanyon().landmarkAt(cx,cz);
            check(f.kind()!=3&&!world.terrain.openingAt(f.x(),f.z()).present(),"Removed natural arch remains active");
        }
        Backcountry.LOGGER.info("RED ARCH REMOVAL TEST: no landmarks or cavities in 2401 cells");
        Backcountry.LOGGER.info("RED RESOURCE TEST: columns={}, coal={}, iron={}, diamond={}, caveAir={}, sandstone={}, mixed interiors={}",columns,coal,iron,diamond,air,sandstone,interiors);
        helper.succeed();
    }
    @GameTest public void dryCountryConiferModels(GameTestHelper helper) {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_red")));
        var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        var decorator=new LandscapeDecorator(world);
        try {
            var model=LandscapeDecorator.class.getDeclaredMethod("dryConifer",net.minecraft.world.level.WorldGenLevel.class,
                net.minecraft.world.level.chunk.ChunkAccess.class,int.class,int.class,int.class,int.class,long.class);model.setAccessible(true);
            for(int variant=0;variant<12;variant++) {
                int x=520+variant*16,z=520,height=3+variant%4,y=world.hydrology.columnAt(x,z).bedY()+1;
                var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++)for(int dy=0;dy<height+5;dy++)
                    level.setBlock(new BlockPos(x+dx,y+dy,z+dz),Blocks.AIR.defaultBlockState(),2);
                model.invoke(decorator,level,chunk,x,y,z,height,17L+variant*99);
                int leaves=0,logs=0,highestLeaf=-1,highestLog=-1;
                for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++)for(int dy=0;dy<height+5;dy++) {
                    var block=level.getBlockState(new BlockPos(x+dx,y+dy,z+dz));
                    if(block.is(Blocks.SPRUCE_LEAVES)){leaves++;highestLeaf=Math.max(highestLeaf,dy);}
                    if(block.is(Blocks.SPRUCE_LOG)){logs++;highestLog=Math.max(highestLog,dy);}
                }
                check(leaves>=12&&logs>=height&&highestLeaf>highestLog,"Dry conifer has a bare protruding tip or missing foliage");
                check(highestLog<=height,"Dry conifer reverted to tall mountain proportions");
                Backcountry.LOGGER.info("DRY CONIFER TEST height={} leaves={} logs={}",height,leaves,logs);
            }
        }catch(ReflectiveOperationException e){throw new AssertionError("Dry conifer fixture",e);}
        helper.succeed();
    }
    @GameTest public void actualWeatheredSandstoneFaces(GameTestHelper helper) {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_red")));
        var generator=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();var world=generator.context();int columns=0,recesses=0,grayFaces=0;
        search:for(int x=-8192;x<=8192;x+=32)for(int z=-8192;z<=8192;z+=32) {
            int h=world.terrain.elevationAt(x,z),bottom=world.surface.cliffBottomY(x,z);if(bottom>h-18)continue;
            var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));var column=generator.getBaseColumn(x,z,level,level.getChunkSource().randomState());
            int local=0;
            for(int y=Math.max(65,bottom);y<=world.hydrology.columnAt(x,z).bedY();y++)if(world.surface.cliffRecessAt(x,y,z)) {
                check(column.getBlock(y).isAir(),"Base column omits sandstone erosion");
                check(chunk.getBlockState(new BlockPos(x,y,z)).isAir(),"Actual sandstone wall did not retain its eroded block at "+x+","+y+","+z);
                recesses++;local++;
            }
            for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++) {
                int px=x+dx,pz=z+dz;
                for(int y=Math.max(65,bottom);y<world.hydrology.columnAt(px,pz).bedY()-2;y++) {
                    var position=new BlockPos(px,y,pz);var block=level.getBlockState(position);
                    if(block.is(Blocks.STONE))for(var direction:Direction.values())if(level.getBlockState(position.relative(direction)).isAir()){grayFaces++;break;}
                }
            }
            if(local>0)columns++;if(columns==32)break search;
        }
        check(columns==32&&recesses>100,"Actual walls remain smooth: columns="+columns+" recesses="+recesses);
        check(grayFaces==0,"Exposed sandstone recesses reveal unpainted gray rock: "+grayFaces);
        Backcountry.LOGGER.info("RED ACTUAL CLIFF WEATHERING: columns={} eroded blocks={}",columns,recesses);helper.succeed();
    }
    @GameTest public void sandstoneOppositeLoadOrders(GameTestHelper helper) {
        var server=helper.getLevel().getServer();
        var forward=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_red")));
        var reverse=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_red_reverse")));
        check(reverse!=null&&forward.getSeed()==reverse.getSeed(),"Matching reverse-order dimension missing");
        var world=((BackcountryChunkGenerator)forward.getChunkSource().getGenerator()).context();int cx=0,cz=0;boolean found=false;
        search:for(int x=12000;x<=18000;x+=32)for(int z=12000;z<=18000;z+=32) {
            int h=world.terrain.elevationAt(x,z);
            if(world.surface.cliffBottomY(x,z)<h-25){cx=Math.floorDiv(x,16);cz=Math.floorDiv(z,16);found=true;break search;}
        }
        check(found,"No cliff-border fixture found");
        for(int i=0;i<25;i++){forward.getChunk(cx+i/5-2,cz+i%5-2);reverse.getChunk(cx+2-i/5,cz+2-i%5);}
        java.util.List<java.util.Set<String>> ores=new java.util.ArrayList<>();int totalGray=0;
        for(var level:java.util.List.of(forward,reverse)) {
            var states=new java.util.HashSet<String>();int gray=0;
            for(int x=cx*16-16;x<cx*16+32;x++)for(int z=cz*16-16;z<cz*16+32;z++) {
                int top=world.hydrology.columnAt(x,z).bedY();
                for(int y=-59;y<top-2;y++) {
                    var position=new BlockPos(x,y,z);var block=level.getBlockState(position);
                    if(block.is(net.minecraft.tags.BlockTags.IRON_ORES)||block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE))states.add(x+","+y+","+z+":"+block);
                    if(y>=48&&block.is(Blocks.STONE))for(var direction:Direction.values())if(level.getBlockState(position.relative(direction)).isAir()){gray++;break;}
                }
            }
            totalGray+=gray;ores.add(states);
        }
        var difference=new java.util.HashSet<>(ores.getFirst());difference.removeAll(ores.getLast());
        var opposite=new java.util.HashSet<>(ores.getLast());opposite.removeAll(ores.getFirst());
        Backcountry.LOGGER.info("RED CLIFF ORDER DIAGNOSTIC: forward={} reverse={} differing={}/{} examples={} gray={}",ores.getFirst().size(),ores.getLast().size(),difference.size(),opposite.size(),difference.stream().limit(4).toList(),totalGray);
        // Control with repaint disabled also differs at195/198 ore positions:
        // vanilla neighboring vein features overlap in different orders. Require
        // abundant retained resources and comparable totals, not fake exactness.
        check(ores.getFirst().size()>2000&&ores.getLast().size()>2000
            &&Math.abs(ores.getFirst().size()-ores.getLast().size())<ores.getFirst().size()*.02,
            "Opposite cliff load orders lost substantial coal/iron resources");
        check(totalGray==0,"Load order leaves exposed gray rock: "+totalGray);
        Backcountry.LOGGER.info("RED CLIFF LOAD ORDER: retained coal/iron blocks={}/{} no exposed gray host rock",ores.getFirst().size(),ores.getLast().size());helper.succeed();
    }
}
