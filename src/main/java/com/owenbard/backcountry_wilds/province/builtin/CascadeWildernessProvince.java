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

public final class CascadeWildernessProvince {
    private CascadeWildernessProvince() {}
    public static ProvinceDefinition create() {
        var t=ProvinceTuning.load("cascade_wilderness");
        return new ProvinceDefinition(Backcountry.id("cascade_wilderness"),"Cascade Wilderness",
            new ProvinceIdentity("Massive wet mountain clusters, branching glacial valleys and lush conifer wilderness.",
                List.of("North Cascades","Pacific Northwest mountain wilderness"),
                List.of("Broad asymmetric massifs","Glacial cirques","Contained alpine lakes","Mountain passes","Sheltered snowfields"),
                List.of("Scale before spectacle","Coherent ridges and valleys","Wild survival wilderness")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),"Broad mountain patches and sharp snowy crowns above branching forest valleys.",TerrainStyle.CASCADE_MOUNTAINS,t.detailProfile(),(seed,provinces)->new com.owenbard.backcountry_wilds.terrain.landforms.CascadeLandform(seed,t.advancedProfile()),t.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,t.temperature(),t.moisture(),"Rain-rich vibrant green valleys and cold sheltered high country."),
            new HydrologyProfile("Mountain headwaters descend through glacial valleys.","Contained cirque tarns and descending mountain lakes.",true),
            new VegetationProfile("Dense varied conifers climb wet valleys and thin through irregular subalpine meadows.",List.of("spruce","scattered birch"),
                List.of("low shrubs","alpine grass","small flowers"),TreeSpecies.SPRUCE,TreeSpecies.BIRCH,t.canopy()),
            new SurfacePalette("Rain-darkened deepslate massifs, darker gray faces and weathered joints.",
                List.of(new BlockPaletteEntry("minecraft:deepslate","dark mountain host rock"),new BlockPaletteEntry("minecraft:andesite","weathered faces"),
                    new BlockPaletteEntry("minecraft:tuff","weathered darker gray subregions"),new BlockPaletteEntry("minecraft:cobbled_deepslate","broken wet fractures"),
                    new BlockPaletteEntry("minecraft:mossy_cobblestone","small damp lower-rock sections"),
                    new BlockPaletteEntry("minecraft:gravel","scree and talus")),"Geological structure before decorative color."),
            new FeatureGenerationPlan(List.of("cirque basin","sharp mountain range","alpine lake chain","mountain pass"),
                List.of("rock ribs","talus aprons","snowfields","sparse alpine shrubs")));
    }
}
