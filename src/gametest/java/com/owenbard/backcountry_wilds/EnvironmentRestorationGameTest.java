package com.owenbard.backcountry_wilds;

import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.environment.detail.DetailPiece;
import com.owenbard.backcountry_wilds.worldgen.*;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Real environment4/terrain3 chunks, separate from the preserved terrain2 fixtures. */
public final class EnvironmentRestorationGameTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static ServerLevel level(GameTestHelper helper,String fixture) {
        var result=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id(fixture)));
        check(result!=null,"Missing restoration fixture "+fixture);return result;
    }
    private static void codec(ServerLevel level,BackcountryChunkGenerator generator) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
        var encoded=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        var loaded=(BackcountryChunkGenerator)ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        loaded.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        check(loaded.context().environmentRevision==4&&loaded.context().terrainRevision==3,"Restoration revisions lost on saved generator reload");
        check(loaded.context().terrain.sampleAt(-193,257).equals(generator.context().terrain.sampleAt(-193,257)),"Reload changed restored terrain");
    }
    @GameTest(maxTicks=3600) public void actualForestDetailsAndMountainDensity(GameTestHelper helper) throws ReflectiveOperationException {
        long started=System.nanoTime();int litter=0,logs=0,plants=0,caps=0,voids=0;
        for(String fixture:List.of("restored_northern","restored_divide")) {
            var level=level(helper,fixture);var generator=(BackcountryChunkGenerator)level.getChunkSource().getGenerator();
            var world=generator.context();check(world.environmentRevision==4&&world.terrainRevision==3&&world.environmentalDetails!=null,"Wrong restoration engine");codec(level,generator);
            var candidates=new ArrayList<com.owenbard.backcountry_wilds.environment.detail.DetailCandidatePlanner.Candidate>();
            for(int gx=-2;gx<=2&&candidates.isEmpty();gx++)for(int gz=-2;gz<=2&&candidates.isEmpty();gz++) {
                candidates.addAll(world.environmentalDetails.candidates(gx*256,gz*256,gx*256+255,gz*256+255).stream()
                    .filter(c->c.piece().category()==DetailPiece.Category.FOREST_FLOOR&&c.context().forest()>.3).toList());
            }
            check(!candidates.isEmpty(),"No naturally accepted forest-floor fixture "+fixture);
            var site=candidates.getFirst();int sx=Math.floorDiv(site.x(),16)*16,sz=Math.floorDiv(site.z(),16)*16;
            // Complete the naturally selected piece's small footprint, preserving normal decoration.
            int radius=site.piece().reach();
            for(int cx=Math.floorDiv(site.x()-radius,16);cx<=Math.floorDiv(site.x()+radius,16);cx++)
                for(int cz=Math.floorDiv(site.z()-radius,16);cz<=Math.floorDiv(site.z()+radius,16);cz++) {
                    var chunk=level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,true);
                    var stamp=WorldgenVersionStamp.version(chunk);
                    check(stamp!=null&&stamp.environment()==4&&stamp.terrain()==3,"Generated restoration chunk lacks correct stamp");
                    for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++) {
                        int bed=world.hydrology.columnAt(x,z).bedY();
                        for(int y=bed;y<=bed+24;y++) {
                            var p=new BlockPos(x,y,z);var state=chunk.getBlockState(p);
                            if(state.is(Blocks.LEAF_LITTER)){litter++;check(state.canSurvive(level,p),"Unsupported native leaf litter");}
                            if(state.is(BlockTags.LOGS))logs++;
                            if(state.is(Blocks.FERN)||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS))plants++;
                        }
                    }
                }
            var ctor=Class.forName("com.owenbard.backcountry_wilds.worldgen.TerrainDensity").getDeclaredConstructor(WorldgenContext.class,boolean.class);
            ctor.setAccessible(true);var density=(DensityFunction)ctor.newInstance(world,false);
            for(int dx=0;dx<16;dx+=4)for(int dz=0;dz<16;dz+=4) {
                int x=sx+dx,z=sz+dz;var water=world.hydrology.columnAt(x,z);int top=water.bedY();
                var base=generator.getBaseColumn(x,z,level,level.getChunkSource().randomState());
                check(base.getBlock(top).isSolid()&&level.getBlockState(new BlockPos(x,top,z)).isSolid(),"Actual forest cap lost support");caps++;
                for(int y=top-24;y<=top-3;y++)if(world.surface.cliffRecessAt(x,y,z)) {
                    check(density.compute(new DensityFunction.SinglePointContext(x,y,z))<0&&base.getBlock(y).isAir(),"Restored density/base column disagree on rock recess");voids++;
                }
            }
        }
        // Exercise an actual naturally fractured sidewall separately from the
        // forest cap checks; a quiet forest legitimately has no modeled voids.
        var mountain=level(helper,"restored_divide");
        var generator=(BackcountryChunkGenerator)mountain.getChunkSource().getGenerator();var world=generator.context();
        check(world.seed==0,"Natural mountain fixture expects seed zero");
        var ctor=Class.forName("com.owenbard.backcountry_wilds.worldgen.TerrainDensity").getDeclaredConstructor(WorldgenContext.class,boolean.class);
        ctor.setAccessible(true);var density=(DensityFunction)ctor.newInstance(world,false);
        int actualVoids=0;
        for(int x=507;x<=523;x+=2)for(int z=-8;z<=8;z+=2) {
            int top=world.hydrology.columnAt(x,z).bedY();boolean loaded=false;
            for(int y=top-20;y<top;y++)if(world.surface.cliffRecessAt(x,y,z)) {
                if(!loaded){mountain.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));loaded=true;}
                var base=generator.getBaseColumn(x,z,mountain,mountain.getChunkSource().randomState());
                check(density.compute(new DensityFunction.SinglePointContext(x,y,z))<0&&base.getBlock(y).isAir()
                    &&mountain.getBlockState(new BlockPos(x,y,z)).isAir(),"Actual natural sidewall lost density contract");actualVoids++;
            }
        }
        check(actualVoids>0,"Natural mountain fixture did not exercise actual fractures");
        check(litter>0&&logs>0&&plants>0,"Actual restored forests lack litter/trees/understory: "+litter+"/"+logs+"/"+plants);
        System.out.println("RESTORED ACTUAL chunks: nativeLitter="+litter+" logBlocks="+logs+" plants="+plants+" caps="+caps+" forestVoids="+voids+" actualMountainVoids="+actualVoids+" elapsedMs="+(System.nanoTime()-started)/1_000_000);
        helper.succeed();
    }
}
