package com.owenbard.backcountry_wilds;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
/** One bounded selection for final retained-terrain, new ecology and new layout validation. */
public final class ReleaseFinalGameTest {
    @GameTest(maxTicks=6000) public void retainedCascade(GameTestHelper helper){new CascadeGameTest().forestLakeAndSummit(helper);}
    @GameTest(maxTicks=6000) public void lushCascade(GameTestHelper helper){new CascadeLushGameTest().lushUpperForestAndWater(helper);}
    @GameTest(maxTicks=6000) public void transitions(GameTestHelper helper){new ProvinceAdjacencyGameTest().openClimateBuffers(helper);}
    @GameTest public void uplandBiomeTags(GameTestHelper helper) {
        var registry=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        for(String id:List.of("high_plateau_woods","high_plateau_meadow","appalachian_forest","appalachian_cove")) {
            var biome=registry.getOrThrow(ResourceKey.create(Registries.BIOME,Backcountry.id(id)));
            if(!biome.is(BiomeTags.IS_OVERWORLD))throw new AssertionError("Missing Overworld tag for "+id);
            if((id.equals("high_plateau_woods")||id.equals("appalachian_forest"))&&!biome.is(BiomeTags.STRONGHOLD_BIASED_TO))
                throw new AssertionError("Missing stronghold biome preference for "+id);
        }
        helper.succeed();
    }
}

