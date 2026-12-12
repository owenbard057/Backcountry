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

public final class AncientRainforestProvince {
    private AncientRainforestProvince() {}
    public static ProvinceDefinition create() {
        var t=ProvinceTuning.load("ancient_rainforest");
        return new ProvinceDefinition(Backcountry.id("ancient_rainforest"),"Ancient Rainforest",
            new ProvinceIdentity("Primeval temperate rainforest, wet ravines and a fractured dark Pacific coast.",
                List.of("Olympic Peninsula","Pacific Northwest wild coast"),
                List.of("Dark coastal headlands","Sea stack fields","Wooded river valleys","Driftwood coves","Ancient conifer stands"),
                List.of("Scale before spectacle","Coherent ridges and valleys","Wild survival wilderness")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),"Low forest uplands behind dark cliffs, coves and rooted offshore stacks.",TerrainStyle.ANCIENT_RAINFOREST,t.detailProfile(),(seed,provinces)->new com.owenbard.backcountry_wilds.terrain.landforms.AncientRainforestLandform(seed,provinces),t.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,t.temperature(),t.moisture(),"Cool, deeply green, moss-rich coastal rainforest."),
            new HydrologyProfile("Rain-fed creeks and mountain rivers descend through wooded ravines to the sea.","Localized wet basins and forest ponds.",true),
            new VegetationProfile("Huge ancient conifers, younger cohorts, fern hollows and exposed coastal trees.",List.of("spruce","scattered birch"),
                List.of("dense ferns","moss","sheltered shrubs"),TreeSpecies.SPRUCE,TreeSpecies.BIRCH,t.canopy()),
            new SurfacePalette("Coherent dark coastal geology with damp moss-covered ledges.",
                List.of(new BlockPaletteEntry("minecraft:deepslate","dark mountain host rock"),new BlockPaletteEntry("minecraft:andesite","weathered faces"),
                    new BlockPaletteEntry("minecraft:tuff","weathered darker gray subregions"),new BlockPaletteEntry("minecraft:cobbled_deepslate","broken wet fractures"),
                    new BlockPaletteEntry("minecraft:mossy_cobblestone","small damp lower-rock sections"),
                    new BlockPaletteEntry("minecraft:gravel","scree and talus")),"Geological structure before decorative color."),
            new FeatureGenerationPlan(List.of("wild coastal cliff","sea stack field","forested headland","wooded river valley"),
                List.of("nurse logs","fern hollows","fallen giants","mossy bedrock","driftwood coves")));
    }
}
