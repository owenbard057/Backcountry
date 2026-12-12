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

public final class NorthernDivideProvince {
    private NorthernDivideProvince() {}
    public static ProvinceDefinition create() {
        var t=ProvinceTuning.load("northern_divide");
        return new ProvinceDefinition(Backcountry.id("northern_divide"),"Northern Divide",
            new ProvinceIdentity("Cold connected mountain chains, glacial valleys and secluded alpine basins.",
                List.of("Wind River Range","Glacier National Park","Northern Rocky Mountains"),
                List.of("Serrated ridges","Glacial cirques","Alpine lake chains","Mountain passes","Sheltered snowfields"),
                List.of("Scale before spectacle","Coherent ridges and valleys","Wild survival wilderness")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),"Huge connected sharp ranges with low valleys and accessible passes.",TerrainStyle.NORTHERN_DIVIDE,t.detailProfile(),null,t.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,t.temperature(),t.moisture(),"Cold exposed high country and sheltered forest valleys."),
            new HydrologyProfile("Mountain headwaters descend through glacial valleys.","Contained cirque tarns and descending mountain lakes.",true),
            new VegetationProfile("Conifer valleys fade through sparse treeline into alpine pockets.",List.of("spruce","scattered birch and oak"),
                List.of("low shrubs","alpine grass","small flowers"),TreeSpecies.SPRUCE,TreeSpecies.OAK,t.canopy()),
            new SurfacePalette("Regionally varied gray rock, restrained pale faces and darker fractures.",
                List.of(new BlockPaletteEntry("minecraft:stone","mountain host rock"),new BlockPaletteEntry("minecraft:andesite","weathered faces"),
                    new BlockPaletteEntry("minecraft:diorite","restrained pale subregions"),new BlockPaletteEntry("minecraft:deepslate","dark fractures"),
                    new BlockPaletteEntry("minecraft:gravel","scree and talus")),"Geological structure before decorative color."),
            new FeatureGenerationPlan(List.of("cirque basin","sharp mountain range","alpine lake chain","mountain pass"),
                List.of("rock ribs","talus aprons","snowfields","sparse alpine shrubs")));
    }
}
