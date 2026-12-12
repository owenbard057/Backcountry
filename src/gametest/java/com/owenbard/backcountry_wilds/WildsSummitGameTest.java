package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.command.ProvinceLocator;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.Heightmap;

public final class WildsSummitGameTest {
    @GameTest(maxTicks=4800)
    public void summitBlocks(GameTestHelper test) {
        var key=ResourceKey.create(Registries.DIMENSION,Identifier.fromNamespaceAndPath("backcountry_wilds_test","tall_range"));
        var level=test.getLevel().getServer().getLevel(key);
        if(level==null||level.getMaxY()!=1087)throw new AssertionError("Tall Wilds dimension failed to load");
        var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        var peak=ProvinceLocator.find(world,0,0,"northern_divide","mountains").orElseThrow();
        var chunk=level.getChunk(peak.x()>>4,peak.z()>>4);
        int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,peak.x()&15,peak.z()&15);
        if(top<775||top>1050||Math.abs(top-peak.y())>12)
            throw new AssertionError("Expected a playable tall summit. Locator " + peak + " chunk height=" + top);
        var deep=new BlockPos(peak.x(),top-44,peak.z());
        if(chunk.getBlockState(deep).isAir())throw new AssertionError("The high summit has lost its rock foundation");
        System.out.printf("WILDS ACTUAL BLOCKS x=%d z=%d topY=%d roof=%d%n",peak.x(),peak.z(),top,level.getMaxY());
        test.succeed();
    }
}
