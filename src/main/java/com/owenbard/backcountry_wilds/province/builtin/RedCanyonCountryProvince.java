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

public final class RedCanyonCountryProvince {
    private RedCanyonCountryProvince() {}
    public static ProvinceDefinition create() {
        var t=ProvinceTuning.load("red_canyon_country");
        return new ProvinceDefinition(Backcountry.id("red_canyon_country"),"Red Canyon Country",
            new ProvinceIdentity("Enormous layered sandstone plateaus, canyon systems and open Southwest wilderness.",
                List.of("Colorado Plateau","southern Utah","northern Arizona","Mojave"),
                List.of("Nested canyons","Mesa remnants","Hoodoo amphitheaters","Riparian woodland"),
                List.of("Scale before spectacle","Ordinary wilderness between landmarks","Vanilla blocks")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),
                "Lower regional floors with dramatic local sandstone relief.",TerrainStyle.SANDSTONE_PLATEAUS,t.detailProfile(),null,t.advancedProfile()),
            new ClimateProfile(ClimateBand.ARID,t.temperature(),t.moisture(),"Water and higher plateaus support protected woodland."),
            new HydrologyProfile("Dry washes gather into occasional reliable canyon rivers.","Sparse contained pools.",true),
            new VegetationProfile("Sparse desert scrub, greener river corridors and upland woodland.",List.of("oak","small spruce pines"),
                List.of("dry grass","dead bushes","scrub","rare cactus"),TreeSpecies.OAK,TreeSpecies.SPRUCE,t.canopy()),
            new SurfacePalette("Regional sandstone and terracotta strata.",List.of(
                new BlockPaletteEntry("minecraft:red_sandstone","red canyon formations"),
                new BlockPaletteEntry("minecraft:sandstone","cream strata"),
                new BlockPaletteEntry("minecraft:terracotta","broad eroded layers")),"Broad varied strata, not repeated colored stripes."),
            new FeatureGenerationPlan(List.of("major canyon","mesa rim","hoodoo amphitheater"),
                List.of("sandstone outcrops","dry washes","rock shelters","rare springs")));
    }
}
