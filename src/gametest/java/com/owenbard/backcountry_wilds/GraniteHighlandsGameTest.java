package com.owenbard.backcountry_wilds;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

public class GraniteHighlandsGameTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    @GameTest
    public void generatesRealChunks(GameTestHelper helper) {
        var key = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("backcountry_wilds_test", "highlands"));
        var level = helper.getLevel().getServer().getLevel(key);
        check(level != null, "Granite Highlands dimension was not loaded");
        var generator = (BackcountryChunkGenerator)level.getChunkSource().getGenerator();
        check(level.getMinY() == -64 && level.getMaxY() == 575, "Extended height was not applied");
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        JsonElement encoded = ChunkGenerator.CODEC.encodeStart(ops, generator).getOrThrow();
        var decoded = (BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops, encoded).getOrThrow();
        decoded.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET), level.getChunkSource().randomState(), level.getSeed());
        check(decoded.context().terrain.elevationAt(-16, 255) == generator.context().terrain.elevationAt(-16, 255), "Save/reload changed world seed");
        int water = 0, wood = 0, ore = 0, caveAir = 0, checked = 0, tallGrass = 0, largeFerns = 0, coal=0,iron=0,diamond=0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int cx = -2; cx <= 2; cx++) for(int cz = -2; cz <= 2; cz++) {
            var chunk = level.getChunk(cx, cz);
            for(int dx = 0; dx < 16; dx++) for(int dz = 0; dz < 16; dz++) {
                int x=cx*16+dx,z=cz*16+dz;
                var column=generator.context().hydrology.columnAt(x,z);
                check(chunk.getBlockState(p.set(x,-64,z)).is(Blocks.BEDROCK), "Missing bedrock");
                check(!chunk.getBlockState(p.set(x,column.bedY(),z)).isAir(), "Missing terrain surface");
                if(column.wet()) { check(!chunk.getBlockState(p.set(x,column.waterY(),z)).getFluidState().isEmpty(), "Missing generated water"); water++; }
                for(int y=-59;y<=Math.min(column.bedY()+45,575);y++) {
                    var block=chunk.getBlockState(p.set(x,y,z));
                    if(block.is(net.minecraft.tags.BlockTags.LOGS)) wood++;
                    if(block.is(Blocks.TALL_GRASS))tallGrass++;
                    if(block.is(Blocks.LARGE_FERN))largeFerns++;
                    if(block.is(Blocks.TALL_GRASS)||block.is(Blocks.LARGE_FERN)) {
                        boolean lower=block.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF)
                            ==net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
                        var partner=chunk.getBlockState(new BlockPos(x,y+(lower?1:-1),z));
                        check(partner.is(block.getBlock())&&partner.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF)
                            !=block.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF),"Stranded tall plant at "+x+","+y+","+z);
                    }
                    if(y>column.bedY()&&!column.wet()&&(block.is(Blocks.STONE)||block.is(Blocks.ANDESITE)||block.is(Blocks.TUFF)))
                        check(!chunk.getBlockState(new BlockPos(x,y-1,z)).isAir(),"Floating boulder edge at "+x+","+y+","+z);
                    if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE)||block.is(net.minecraft.tags.BlockTags.IRON_ORES)||block.is(Blocks.DIAMOND_ORE)||block.is(Blocks.DEEPSLATE_DIAMOND_ORE))ore++;
                    if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(block.is(net.minecraft.tags.BlockTags.IRON_ORES))iron++;
                    if(block.is(Blocks.DIAMOND_ORE)||block.is(Blocks.DEEPSLATE_DIAMOND_ORE))diamond++;
                    if(y<24&&block.isAir())caveAir++;
                }
                int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,dx,dz);
                check(top>=column.bedY(), "Stale heightmap"); checked++;
            }
        }
        check(ore>0, "Vanilla ores missing");
        check(coal>0&&iron>0&&diamond>0, "Survival resources missing: coal="+coal+", iron="+iron+", diamond="+diamond);
        check(caveAir>0, "Underground caves missing");
        check(wood>0, "Vegetation was not placed");
        check(tallGrass>0 && largeFerns>0, "Forest lacks varied-height understory: tallGrass="+tallGrass+", largeFerns="+largeFerns);
        // Inspect an actual remote summit, rather than inferring block placement from density.
        int peakX=0,peakZ=0;boolean foundPeak=false;
        summitSearch:for(int x=-8192;x<=8192;x+=128)for(int z=-8192;z<=8192;z+=128)
            if(generator.context().terrain.elevationAt(x,z)>=430){peakX=x;peakZ=z;foundPeak=true;break summitSearch;}
        check(foundPeak,"Seed lacks a dominant high summit");
        var peakChunk=level.getChunk(Math.floorDiv(peakX,16),Math.floorDiv(peakZ,16));int summitColumns=0;
        for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
            int x=peakChunk.getPos().getMinBlockX()+dx,z=peakChunk.getPos().getMinBlockZ()+dz;
            var column=generator.context().hydrology.columnAt(x,z);
            if(generator.context().terrain.elevationAt(x,z)<430||column.wet())continue;
            summitColumns++;
            var top=peakChunk.getBlockState(new BlockPos(x,column.bedY(),z));
            check(!top.is(Blocks.GRASS_BLOCK)&&!top.is(Blocks.PODZOL)&&!top.is(Blocks.MOSS_BLOCK),"Summit soil survived surface placement");
            for(int y=column.bedY()+1;y<=Math.min(575,column.bedY()+40);y++)
                check(!peakChunk.getBlockState(new BlockPos(x,y,z)).is(net.minecraft.tags.BlockTags.LOGS),"Tree grew on a barren summit");
        }
        check(summitColumns>0,"No actual summit columns inspected");
        Backcountry.LOGGER.info("SUMMIT TEST: {} barren columns at {},{}",summitColumns,peakX,peakZ);
        Backcountry.LOGGER.info("WORLDGEN TEST: {} columns; water={}, logs={}, ore={}, caveAir={}; codec round trip passed",checked,water,wood,ore,caveAir);
        Backcountry.LOGGER.info("RESOURCE/ECOLOGY TEST: coal={}, iron={}, diamond={}, tallGrass={}, largeFerns={}",coal,iron,diamond,tallGrass,largeFerns);
        shortPineHasCrown(level,generator);
        highCountryGrowthIsPlaced(level,generator);
        helper.succeed();
    }
    private static void highCountryGrowthIsPlaced(net.minecraft.server.level.ServerLevel level,BackcountryChunkGenerator generator) {
        try {
            var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(generator.context());
            var accepted=decorator.getClass().getDeclaredMethod("acceptedHighPlant",int.class,int.class);accepted.setAccessible(true);
            int pines=0,shrubs=0;
            search:for(int gx=-43;gx<=43;gx++)for(int gz=-43;gz<=43;gz++) {
                var optional=(java.util.Optional<?>)accepted.invoke(decorator,gx,gz);if(optional.isEmpty())continue;
                Object plant=optional.get();Class<?> type=plant.getClass();
                var xMethod=type.getDeclaredMethod("x");xMethod.setAccessible(true);
                var zMethod=type.getDeclaredMethod("z");zMethod.setAccessible(true);
                var pineMethod=type.getDeclaredMethod("pine");pineMethod.setAccessible(true);
                int x=(int)xMethod.invoke(plant),z=(int)zMethod.invoke(plant);boolean pine=(boolean)pineMethod.invoke(plant);
                if((pine&&pines>=3)||(!pine&&shrubs>=3))continue;
                level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                int y=generator.context().hydrology.columnAt(x,z).bedY()+1;
                check(level.getBlockState(new BlockPos(x,y,z)).is(Blocks.SPRUCE_LOG),"High-country plant root was not placed at "+x+","+z);
                int foliage=0;
                for(int dy=1;dy<=6;dy++)if(level.getBlockState(new BlockPos(x,y+dy,z)).is(Blocks.SPRUCE_LEAVES))foliage++;
                check(foliage>0,"High-country woody plant has no foliage");
                if(pine)pines++;else shrubs++;
                if(pines>=3&&shrubs>=3)break search;
            }
            check(pines>=3&&shrubs>=3,"Sparse high-country pine/shrub placement missing");
            Backcountry.LOGGER.info("HIGH COUNTRY BLOCK TEST: pines={}, shrubs={}",pines,shrubs);
        } catch(ReflectiveOperationException e){throw new AssertionError("Cannot inspect high-country placement",e);}
    }
    private static void shortPineHasCrown(net.minecraft.server.level.ServerLevel level,BackcountryChunkGenerator generator) {
        // A real block-placement fixture: a three-block treeline tree with hash selecting
        // the longest crown-start offset must still have living foliage.
        var world=generator.context();
        for(int x=1000;x<1512;x+=16)for(int z=1000;z<1512;z+=16) {
            var surface=world.surface.sampleAt(x,z);
            if(surface.water().wet()||surface.soilDepth()==0||surface.talus()||surface.slope()>.3)continue;
            boolean roots=true;
            for(int dx=0;dx<=1;dx++)for(int dz=0;dz<=1;dz++) {
                var root=world.surface.sampleAt(x+dx,z+dz);
                if(root.water().wet()||root.soilDepth()==0||root.talus()||Math.abs(root.water().bedY()-surface.water().bedY())>1)roots=false;
            }
            if(!roots)continue;
            var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
            int y=surface.water().bedY()+1;
            java.util.List<String> failures=new java.util.ArrayList<>();
            int[] heights={3,12,32};
            long[] hashes={3L<<40,(3L<<40)|(1L<<42)|(2L<<46),0L};
            for(int variant=0;variant<heights.length;variant++) {
            int height=heights[variant];boolean giant=variant==2;
            for(int dx=-7;dx<=7;dx++)for(int dz=-7;dz<=7;dz++)for(int dy=0;dy<height+4;dy++)
                level.setBlock(new BlockPos(x+dx,y+dy,z+dz),Blocks.AIR.defaultBlockState(),2);
            for(int dx=0;dx<=1;dx++)for(int dz=0;dz<=1;dz++)
                level.setBlock(new BlockPos(x+dx,y-1,z+dz),world.surface.sampleAt(x+dx,z+dz).top(),2);
            try {
                var method=com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator.class.getDeclaredMethod("tree",
                    net.minecraft.world.level.WorldGenLevel.class,net.minecraft.world.level.chunk.ChunkAccess.class,
                    int.class,int.class,int.class,int.class,com.owenbard.backcountry_wilds.vegetation.TreeSpecies.class,boolean.class,long.class);
                method.setAccessible(true);
                method.invoke(new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(world),level,chunk,x,y,z,height,
                    com.owenbard.backcountry_wilds.vegetation.TreeSpecies.SPRUCE,giant,hashes[variant]);
            } catch(ReflectiveOperationException e){throw new AssertionError("Cannot place short-pine fixture",e);}
            int leaves=0;
            for(int dx=-7;dx<=7;dx++)for(int dz=-7;dz<=7;dz++)for(int dy=0;dy<height+3;dy++)
                if(level.getBlockState(new BlockPos(x+dx,y+dy,z+dz)).is(Blocks.SPRUCE_LEAVES))leaves++;
            if(leaves==0)failures.add("Stunted spruce is a bare pole: crown starts above its shortened trunk");
            if(height==3&&!level.getBlockState(new BlockPos(x+1,y+1,z)).is(Blocks.SPRUCE_LEAVES))
                failures.add("Tiny pine has adult crown proportions: low compact boughs missing");
            if(!level.getBlockState(new BlockPos(x,y+height,z)).is(Blocks.SPRUCE_LEAVES))failures.add("Pine trunk pokes through its tip: height="+height);
            if(giant)for(int dy=height-2;dy<height;dy++)for(int dx=0;dx<2;dx++)for(int dz=0;dz<2;dz++)
                for(var direction:new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST}) {
                    BlockPos stem=new BlockPos(x+dx,y+dy,z+dz);
                    if(!level.getBlockState(stem).is(Blocks.SPRUCE_LOG))continue;
                    BlockPos adjacent=stem.relative(direction);
                    if(level.getBlockState(adjacent).is(Blocks.SPRUCE_LOG))continue;
                    if(!level.getBlockState(adjacent).is(Blocks.SPRUCE_LEAVES))
                        failures.add("Wide giant trunk exposed beside narrow tip at "+adjacent);
                }
            if(giant)for(int dy=height/2;dy<height;dy++)for(int d=-6;d<=6;d++) {
                if(Math.abs(d)<=1)continue;
                for(int[] offset:new int[][]{{d,0},{0,d}}) {
                    BlockPos branch=new BlockPos(x+offset[0],y+dy,z+offset[1]);
                    if(level.getBlockState(branch).is(Blocks.SPRUCE_LOG))
                        if(!level.getBlockState(branch.above()).is(Blocks.SPRUCE_LEAVES)&&!level.getBlockState(branch.below()).is(Blocks.SPRUCE_LEAVES))
                            failures.add("Giant pine branch protrudes beyond foliage at "+branch);
                }
            }
            Backcountry.LOGGER.info("PINE MODEL TEST: height={}, giant={}, leaves={}",height,giant,leaves);
            }
            check(failures.isEmpty(),String.join("; ",failures));return;
        }
        throw new AssertionError("No suitable root for short-pine fixture");
    }
}
