package com.owenbard.backcountry_wilds.province.builtin;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.*;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.surface.*;
import com.owenbard.backcountry_wilds.terrain.*;
import com.owenbard.backcountry_wilds.vegetation.*;
import java.util.List;

public final class TropicalArchipelagoProvince {
    private TropicalArchipelagoProvince(){}
    public static ProvinceDefinition create() {
        var t=ProvinceTuning.load("tropical_archipelago");
        return new ProvinceDefinition(Backcountry.id("tropical_archipelago"),"Tropical Archipelago",
            new ProvinceIdentity("A remote tropical sea with reefs, lush mountain islands and occasional volcanoes.",
                List.of("Caribbean","Costa Rica","Great Barrier Reef"),List.of("Open ocean crossings","Reef shelves","Jungle islands","Volcanic crater"),List.of("Scale before spectacle","Ocean before land","Survival exploration")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),"Mountain islands rising from deep water.",TerrainStyle.TROPICAL_ARCHIPELAGO,t.detailProfile(),com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform::new,t.advancedProfile()),
            new ClimateProfile(ClimateBand.TROPICAL,t.temperature(),t.moisture(),"Warm wet jungle, sunny coasts."),
            new HydrologyProfile("Island headwaters reach the sea.","Deep crossings and irregular reef shelves.",true),
            new VegetationProfile("Dense layered jungle with curved coastal palms.",List.of("jungle trees","palms"),List.of("ferns","moss","azalea","localized bamboo"),TreeSpecies.JUNGLE,TreeSpecies.JUNGLE,t.canopy()),
            new SurfacePalette("Pale beaches, sandy shelves and restrained volcanic blackstone.",List.of(new BlockPaletteEntry("minecraft:sand","beaches and reefs"),new BlockPaletteEntry("minecraft:blackstone","volcanic summit"),new BlockPaletteEntry("minecraft:moss_block","humid jungle floor")),"Vanilla blocks, vivid tropical ecology."),
            new FeatureGenerationPlan(List.of("island chain","reef shelf","mountain island","volcano"),List.of("curved palm","dense jungle","coral patches")));
    }
}
