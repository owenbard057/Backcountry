package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.PalmGeometry;
import com.owenbard.backcountry_wilds.worldgen.TreeGeometry;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;

/** Same camera and specimens rendered in Minecraft for both tree recipes. */
final class TreeAuditVisualTest {
    private record Specimen(int offset,int height,String family,Block log,Block leaves,long seed) {}
    private static final Specimen[] TREES={
        new Specimen(-26,17,"SPRUCE",Blocks.SPRUCE_LOG,Blocks.SPRUCE_LEAVES,42),
        new Specimen(-9,35,"ANCIENT",Blocks.SPRUCE_LOG,Blocks.SPRUCE_LEAVES,789),
        new Specimen(11,15,"OAK",Blocks.OAK_LOG,Blocks.OAK_LEAVES,17),
        new Specimen(26,15,"BIRCH",Blocks.BIRCH_LOG,Blocks.BIRCH_LEAVES,3)
    };
    private static final Specimen[] JUNGLE={
        new Specimen(-24,8,"JUNGLE",Blocks.JUNGLE_LOG,Blocks.JUNGLE_LEAVES,42),
        new Specimen(-10,14,"JUNGLE",Blocks.JUNGLE_LOG,Blocks.JUNGLE_LEAVES,17),
        new Specimen(13,28,"JUNGLE",Blocks.JUNGLE_LOG,Blocks.JUNGLE_LEAVES,789)
    };

    static void run(ClientGameTestContext context) {
        boolean jungle=System.getProperty("backcountry_wilds.visualSites","").equals("jungle");
        var specimens=jungle?JUNGLE:TREES;
        try(var game=context.worldBuilder().adjustSettings(settings->{
            settings.setName("Backcountry tree model comparison");
            settings.setAllowCommands(true);
            settings.setWorldType(settings.getNormalPresetList().stream()
                .filter(entry->entry.preset().unwrapKey().orElseThrow().identifier().equals(Identifier.withDefaultNamespace("flat")))
                .findFirst().orElseThrow());
        }).create()) {
            context.runOnClient(client->{if(!client.gui.hud.isHidden())client.gui.hud.toggle();});
            game.getServer().runCommand("gamemode spectator @a");
            game.getServer().runCommand("time set noon");
            game.getServer().runCommand("weather clear");
            game.getServer().runCommand("gamerule advance_time false");
            game.getServer().runCommand("gamerule advance_weather false");
            for(boolean lighter:new boolean[]{false,true}) {
                String revision=lighter?"after":"before";
                int center=lighter?160:0;
                game.getServer().computeOnServer(server->{
                    var level=server.overworld();
                    for(var specimen:specimens) {
                        boolean large=specimen.family.equals("ANCIENT")||jungle&&specimen.height>=18;
                        var tree=jungle&&lighter
                            ? TreeGeometry.jungle(center+specimen.offset,-60,0,specimen.height,large,specimen.seed)
                            : TreeGeometry.tree(center+specimen.offset,-60,0,specimen.height,specimen.family,
                                large,specimen.seed,jungle||lighter);
                        int wood=0;
                        for(var voxel:tree.voxels()) {
                            var state=specimen.leaves.defaultBlockState();
                            if(voxel.kind()==PalmGeometry.Kind.LOG) {
                                wood++;
                                state=specimen.log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                                    Direction.Axis.valueOf(voxel.axis().name()));
                            } else state=state.setValue(LeavesBlock.DISTANCE,voxel.distance());
                            level.setBlock(new BlockPos(voxel.x(),voxel.y(),voxel.z()),state,Block.UPDATE_CLIENTS);
                        }
                        System.out.printf("TREE GALLERY %s %s logs=%d leaves=%d%n",revision,specimen.family,wood,tree.voxels().size()-wood);
                    }
                    return true;
                });
                game.getServer().runCommand("tp @a "+(center+.5)+" -43 45 180 0");
                context.waitTicks(80);
                context.waitFor(client->client.level!=null
                    &&client.level.hasChunk(Math.floorDiv(center-26,16),0)
                    &&client.level.hasChunk(Math.floorDiv(center+26,16),0)
                    &&client.levelRenderer.hasRenderedAllSections(),1200);
                var screenshot=context.takeScreenshot((jungle?"jungle-models-":"tree-models-")+revision);
                System.out.println("TREE CAPTURE "+revision+" "+screenshot.toAbsolutePath());
            }
        }
    }
}
