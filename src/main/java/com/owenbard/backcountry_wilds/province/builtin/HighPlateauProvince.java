package com.owenbard.backcountry_wilds.province.builtin;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.*;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.surface.*;
import com.owenbard.backcountry_wilds.terrain.*;
import com.owenbard.backcountry_wilds.terrain.landforms.HighPlateauLandform;
import com.owenbard.backcountry_wilds.vegetation.*;
import java.util.List;

public final class HighPlateauProvince {
    private HighPlateauProvince() {}

    public static ProvinceDefinition create() {
        var tuning=ProvinceTuning.load("high_plateau");
        return new ProvinceDefinition(Backcountry.id("high_plateau"),"High Plateau",
            new ProvinceIdentity("Open limestone uplands above cool, wooded canyon basins.",List.of("Bighorn Mountains"),
                List.of("High meadows","Pale canyon benches","Sheltered conifer groves"),List.of("Broad rolling uplands")),
            new TerrainProfile(tuning.elevations(),tuning.roughness(),tuning.valleyScale(),"Gorges below broad shelves.",
                TerrainStyle.HIGH_PLATEAU,tuning.detailProfile(),(seed,provinces)->new HighPlateauLandform(seed),tuning.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,tuning.temperature(),tuning.moisture(),"Cool exposed uplands and sheltered draws."),
            new HydrologyProfile("Headwater creeks follow the shared catchments into the canyon floors.","Sheltered stream valleys.",true),
            new VegetationProfile("Conifer groves open into upland meadows.",List.of("spruce","birch"),List.of("grass","wildflowers"),
                TreeSpecies.BIRCH,TreeSpecies.SPRUCE,tuning.canopy()),
            new SurfacePalette("Pale stone bedding and soil-capped shelves.",List.of(new BlockPaletteEntry("minecraft:diorite","Pale layers"),
                new BlockPaletteEntry("minecraft:grass_block","Upland meadow")),"Grass and thin rocky soils."),
            new FeatureGenerationPlan(List.of("canyon benches"),List.of("meadow openings","conifer groves")),ProvincePlacement.BROAD);
    }
}
