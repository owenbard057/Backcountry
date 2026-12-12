package com.owenbard.backcountry_wilds.province.builtin;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.*;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.surface.*;
import com.owenbard.backcountry_wilds.terrain.*;
import com.owenbard.backcountry_wilds.terrain.landforms.AppalachianHighlandsLandform;
import com.owenbard.backcountry_wilds.vegetation.*;
import java.util.List;

public final class AppalachianHighlandsProvince {
    private AppalachianHighlandsProvince() {}

    public static ProvinceDefinition create() {
        var tuning=ProvinceTuning.load("appalachian_highlands");
        return new ProvinceDefinition(Backcountry.id("appalachian_highlands"),"Appalachian Highlands",
            new ProvinceIdentity("Rounded hardwood ridges separated by green stream coves.",List.of("Great Smoky Mountains"),
                List.of("Layered ridgelines","Forested gaps","Cove meadows"),List.of("Long wooded slopes")),
            new TerrainProfile(tuning.elevations(),tuning.roughness(),tuning.valleyScale(),"Rounded successive ridges and smooth hollows.",
                TerrainStyle.APPALACHIAN_HIGHLANDS,tuning.detailProfile(),(seed,provinces)->new AppalachianHighlandsLandform(seed),tuning.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,tuning.temperature(),tuning.moisture(),"Humid temperate uplands."),
            new HydrologyProfile("Rocky headwater streams enter broader wooded coves.","Riparian cove floors.",true),
            new VegetationProfile("Oak and birch with moist cove understory.",List.of("oak","birch"),List.of("ferns","wildflowers"),
                TreeSpecies.OAK,TreeSpecies.BIRCH,tuning.canopy()),
            new SurfacePalette("Wooded slopes with shale-gray streambeds.",List.of(new BlockPaletteEntry("minecraft:tuff","Weathered stream rock"),
                new BlockPaletteEntry("minecraft:grass_block","Cove soil")),"Deep wooded soil and leaf litter."),
            new FeatureGenerationPlan(List.of("forested ridge gap"),List.of("hardwood slopes","cove clearings")),ProvincePlacement.BROAD);
    }
}
