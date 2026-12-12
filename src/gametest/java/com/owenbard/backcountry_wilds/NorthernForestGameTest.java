package com.owenbard.backcountry_wilds;
import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.structure.StructureSuitability;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import java.util.*;

public final class NorthernForestGameTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    @GameTest public void northernResourcesAndSavedProvinceSet(GameTestHelper helper) {
        var server=helper.getLevel().getServer();
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_northern")));
        var all=server.getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_three")));
        check(level!=null&&all!=null,"Northern/three-province test dimensions missing");
        var generator=(BackcountryChunkGenerator)all.getChunkSource().getGenerator();
        check(generator.context().provinces.registeredProvinces().size()==3,"Normal new world lacks three provinces");
        var ops=RegistryOps.create(JsonOps.INSTANCE,all.registryAccess());
        var json=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        check(json.getAsJsonObject().getAsJsonArray("province_set").size()==3,"Province set not saved");
        var reloaded=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        reloaded.createState(all.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),all.getChunkSource().randomState(),all.getSeed());
        check(reloaded.context().provinces.registeredProvinces().size()==3,"Province set lost on reload");
        var old=json.deepCopy().getAsJsonObject();old.remove("province_set");
        var legacy=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,old).getOrThrow();
        legacy.createState(all.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),all.getChunkSource().randomState(),all.getSeed());
        check(legacy.context().provinces.registeredProvinces().size()==2,"Alpha.4 world acquired new map on reload");
        var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        int wood=0,coal=0,iron=0,diamond=0,caves=0,water=0,entrances=0,solidSurfaces=0;
        for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++) {
            var chunk=level.getChunk(cx,cz);
            for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++) {
                int x=cx*16+dx,z=cz*16+dz;var w=world.hydrology.columnAt(x,z);
                check(chunk.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK),"Northern bedrock absent");
                if(chunk.getBlockState(new BlockPos(x,w.bedY(),z)).isAir()) {
                    // Vanilla carvers run after our SURFACE stage and legitimately open caves.
                    entrances++;
                    int floor=w.bedY()-1;
                    while(floor>48&&chunk.getBlockState(new BlockPos(x,floor,z)).isAir())floor--;
                    check(floor>48,"Northern surface column lost through entire upper terrain");
                } else solidSurfaces++;
                for(int y=-59;y<=w.bedY()+22;y++) {
                    var block=chunk.getBlockState(new BlockPos(x,y,z));
                    if(block.is(net.minecraft.tags.BlockTags.LOGS))wood++;
                    if(block.is(Blocks.COAL_ORE)||block.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(block.is(net.minecraft.tags.BlockTags.IRON_ORES))iron++;
                    if(block.is(Blocks.DIAMOND_ORE)||block.is(Blocks.DEEPSLATE_DIAMOND_ORE))diamond++;
                    if(y<24&&block.isAir())caves++;
                }
            }
        }
        check(entrances>0&&solidSurfaces>2000,"Northern surface integrity or retained cave entrances failed: "+solidSurfaces+"/"+entrances);
        Backcountry.LOGGER.info("NORTHERN SURFACE TEST solid={} carved entrances={}",solidSurfaces,entrances);
        boolean lake=false;
        search:for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
            var region=world.provinces.geography().regionAt(cx,cz);if(!region.majorWater())continue;
            for(int dx=-800;dx<=800;dx+=80)for(int dz=-800;dz<=800;dz+=80) {
                int x=(int)region.x()+dx,z=(int)region.z()+dz;var w=world.hydrology.columnAt(x,z);if(!w.wet())continue;
                var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                for(int i=0;i<16;i++)for(int j=0;j<16;j++) {
                    int bx=chunk.getPos().getMinBlockX()+i,bz=chunk.getPos().getMinBlockZ()+j;var col=world.hydrology.columnAt(bx,bz);
                    if(col.wet()){check(chunk.getBlockState(new BlockPos(bx,col.waterY(),bz)).is(Blocks.WATER),"Lake plane not actually filled");water++;}
                }
                lake=true;break search;
            }
        }
        check(lake&&water>0&&wood>0&&coal>0&&iron>0&&diamond>0&&caves>0,"Northern survival resource/lake failure");
        Backcountry.LOGGER.info("NORTHERN RESOURCE TEST wood={} coal={} iron={} diamond={} caveAir={} lakeColumns={}",wood,coal,iron,diamond,caves,water);
        int cliffX=0,cliffZ=0;boolean cliffFound=false;
        search:for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
            var region=world.provinces.geography().regionAt(cx,cz);if(!region.majorWater()||!region.paleCoast())continue;
            for(int dx=-4200;dx<=4200;dx+=32)for(int dz=-4200;dz<=4200;dz+=32) {
                int x=(int)region.x()+dx,z=(int)region.z()+dz;
                var land=world.terrain.northern().sampleAt(x,z);
                if(!land.paleCoast()||land.lakeLevel()<0||world.terrain.slopeAt(x,z)<4||world.hydrology.columnAt(x,z).wet())continue;
                cliffX=x;cliffZ=z;cliffFound=true;break search;
            }
        }
        check(cliffFound,"Actual Northern pale cliff fixture missing");
        int recessed=0,painted=0;
        for(int x=cliffX-12;x<=cliffX+12;x++)for(int z=cliffZ-12;z<=cliffZ+12;z++) {
            var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));var surface=world.surface.sampleAt(x,z);
            if(!world.surface.paleNorthernAt(x,z)||surface.water().wet())continue;
            for(int y=Math.max(65,world.surface.cliffBottomY(x,z));y<surface.water().bedY()-8;y++) {
                var block=chunk.getBlockState(new BlockPos(x,y,z));
                if(world.surface.cliffRecessAt(x,y,z)) {
                    check(block.isAir(),"Northern cliff recess refilled at "+x+","+y+","+z+" with "+block);recessed++;
                } else if(block.equals(world.surface.rockAt(x,y,z)))painted++;
            }
        }
        check(recessed>50&&painted>50,"Actual Northern cliff lacks recessed gray stone layers "+recessed+"/"+painted);
        Backcountry.LOGGER.info("NORTHERN CLIFF TEST recessed={} grayStone={}",recessed,painted);
        helper.succeed();
    }
    private static StructureStart raw(ServerLevel level,Holder<Structure> holder,ChunkPos pos) {
        var generator=level.getChunkSource().getGenerator();
        var context=new Structure.GenerationContext(level.registryAccess(),generator,generator.getBiomeSource(),level.getChunkSource().randomState(),
            level.getServer().getStructureManager(),level.getSeed(),pos,level,b->true);
        return holder.value().findValidGenerationPoint(context).map(stub->new StructureStart(holder.value(),pos,0,stub.getPiecesBuilder().build())).orElse(StructureStart.INVALID_START);
    }
    private static StructureStart generated(ServerLevel level,Holder<Structure> holder,ChunkPos pos) {
        var generator=level.getChunkSource().getGenerator();
        return holder.value().generate(holder,level.dimension(),level.registryAccess(),generator,generator.getBiomeSource(),level.getChunkSource().randomState(),
            level.getServer().getStructureManager(),level.getSeed(),pos,0,level,b->true);
    }
    @GameTest public void actualStructureSuitabilityAllProvinces(GameTestHelper helper) {
        var server=helper.getLevel().getServer();
        for(var key:List.of(ResourceKey.create(Registries.DIMENSION,Identifier.fromNamespaceAndPath("backcountry_wilds_test","highlands")),
            ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_red")),ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_northern")),ResourceKey.create(Registries.DIMENSION,Backcountry.id("test_divide")))) {
            var level=server.getLevel(key);var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
            var registry=level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            var village=registry.getOrThrow(ResourceKey.create(Registries.STRUCTURE,Identifier.fromNamespaceAndPath("minecraft",key.identifier().getPath().equals("test_red")?"village_desert":"village_plains")));
            int accepted=0,rejected=0,attempts=0;Set<String> reasons=new HashSet<>();
            // Survey the whole region before selecting actual starts: a first x-strip
            // disproportionately samples one mountain range and cannot prove acceptance.
            record Candidate(int x,int z,double roughness) {}
            List<Candidate> candidates=new ArrayList<>();
            for(int x=-24000;x<=24000;x+=384)for(int z=-24000;z<=24000;z+=384) {
                double min=999,max=-999,slope=0;
                for(int dx=-192;dx<=192;dx+=96)for(int dz=-192;dz<=192;dz+=96) {
                    int h=world.terrain.elevationAt(x+dx,z+dz);min=Math.min(min,h);max=Math.max(max,h);
                    slope=Math.max(slope,world.terrain.slopeAt(x+dx,z+dz));
                }
                candidates.add(new Candidate(x,z,max-min+slope*20));
            }
            candidates.sort(Comparator.comparingDouble(Candidate::roughness));
            // Include three rough examples first, then search naturally gentle terrain.
            Collections.rotate(candidates,3);
            search:for(var candidate:candidates) {
                if(accepted>0&&rejected>=3)break search;
                int x=candidate.x(),z=candidate.z();
                var pos=new ChunkPos(Math.floorDiv(x,16),Math.floorDiv(z,16));
                var start=raw(level,village,pos);if(!start.isValid())continue;attempts++;
                var result=StructureSuitability.validate(village,start,world);reasons.add(result.reason());
                if(attempts<16)Backcountry.LOGGER.info("VILLAGE FOOTPRINT {} {} rough={} box={} result={}",key.identifier(),pos,candidate.roughness(),start.getBoundingBox(),result);
                var actual=generated(level,village,pos);
                check(actual.isValid()==result.accepted(),"Shared mixin did not apply to real village "+key+" "+pos);
                if(result.accepted())accepted++;else rejected++;
                check(result.samples()<=StructureSuitability.TOTAL_SAMPLE_LIMIT,"Structure exceeded bounded sampling");
                check(generated(level,village,pos).isValid()==actual.isValid(),"Structure validation nondeterministic");
                if(attempts>=256)break search;
            }
            check(accepted>0&&rejected>0,"No actual accepted/rejected village starts in "+key+": "+accepted+"/"+rejected+" reasons="+reasons);
            var pyramid=registry.getOrThrow(ResourceKey.create(Registries.STRUCTURE,Identifier.fromNamespaceAndPath("minecraft","desert_pyramid")));
            var provisional=raw(level,pyramid,new ChunkPos(0,0));
            check(provisional.isValid(),"Scattered feature fixture missing");
            var projected=StructureSuitability.validate(pyramid,provisional,world);
            check(!projected.reason().equals("buried structure")&&projected.samples()>0,"Provisional Y64 surface feature bypassed validation");
            var customPyramid=registry.getOrThrow(ResourceKey.create(Registries.STRUCTURE,Identifier.fromNamespaceAndPath("backcountry_wilds_test","projected_pyramid")));
            var customStart=raw(level,customPyramid,new ChunkPos(0,0));
            var customResult=StructureSuitability.validate(customPyramid,customStart,world);
            check(customStart.isValid()&&customResult.samples()>0&&!customResult.reason().equals("buried structure"),"Custom registered scattered feature bypassed validation");
            for(String exempt:List.of("mineshaft","shipwreck","trail_ruins","stronghold")) {
                var holder=registry.getOrThrow(ResourceKey.create(Registries.STRUCTURE,Identifier.fromNamespaceAndPath("minecraft",exempt)));
                check(StructureSuitability.exempt(holder),"Underground/aquatic/integrated structure not exempt: "+exempt);
                var pos=new ChunkPos(0,0);var before=raw(level,holder,pos);var after=generated(level,holder,pos);
                check(before.isValid()==after.isValid(),"Exempt real start canceled "+exempt);
            }
            Backcountry.LOGGER.info("STRUCTURE TEST {} accepted={} rejected={} attempts={} reasons={}",key.identifier(),accepted,rejected,attempts,reasons);
        }
        helper.succeed();
    }
}
