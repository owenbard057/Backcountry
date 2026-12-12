package com.owenbard.backcountry_wilds.province.builtin;
import java.util.List;
import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.*;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.surface.*;
import com.owenbard.backcountry_wilds.terrain.*;
import com.owenbard.backcountry_wilds.vegetation.*;
public final class MeadowPlainsProvince {
    private MeadowPlainsProvince(){}
    public static ProvinceDefinition create(){
        var t=ProvinceTuning.load("meadow_plains");
        return new ProvinceDefinition(Backcountry.id("meadow_plains"),"Meadow & Plains",
            new ProvinceIdentity("Open rolling grasslands and broad river lowlands.",List.of("Prairie","Intermontane meadow"),List.of("Long sightlines","River plains","Scattered groves"),List.of("Open landscape, dense ground cover")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),"Low broad shoulders and shallow valleys.",TerrainStyle.MEADOW_PLAINS,t.detailProfile(),
                (seed,provinces)->new com.owenbard.backcountry_wilds.terrain.landforms.MeadowPlainsLandform(seed),t.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,t.temperature(),t.moisture(),"Moist meadows fading into dry grassland."),
            new HydrologyProfile("Shared downhill river and stream corridors.","Lowland river expansions.",true),
            new VegetationProfile("Sparse groves in dense grass.",List.of("oak","birch"),List.of("tall grass","wildflowers","shrubs"),TreeSpecies.OAK,TreeSpecies.BIRCH,t.canopy()),
            new SurfacePalette("Grassland soils and local river geology.",List.of(new BlockPaletteEntry("minecraft:grass_block","meadow"),new BlockPaletteEntry("minecraft:gravel","river deposits")),"Dense grass with coherent flowers and shrubs."),
            new FeatureGenerationPlan(List.of("broad river plain"),List.of("groves","shrub patches","wildflowers")),ProvincePlacement.BROAD);
    }
}
