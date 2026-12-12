package com.owenbard.backcountry_wilds.province.builtin;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.*;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.surface.*;
import com.owenbard.backcountry_wilds.terrain.*;
import com.owenbard.backcountry_wilds.vegetation.*;

public final class GreatNorthernForestProvince {
    private GreatNorthernForestProvince() {}
    public static ProvinceDefinition create() {
        var t=ProvinceTuning.load("great_northern_forest");ProvincePlacement placement;
        try(var reader=new InputStreamReader(GreatNorthernForestProvince.class.getResourceAsStream("/data/backcountry_wilds/backcountry_wilds/provinces/great_northern_forest.json"),StandardCharsets.UTF_8)) {
            var p=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("placement");
            placement=new ProvincePlacement(p.get("core_radius").getAsDouble(),p.get("transition_width").getAsDouble(),p.get("major_water_chance").getAsDouble(),p.get("inland_chance").getAsDouble());
        }catch(Exception e){throw new IllegalStateException("Northern placement tuning",e);}
        return new ProvinceDefinition(Backcountry.id("great_northern_forest"),"Great Northern Forest",
            new ProvinceIdentity("Old wooded rock uplands and immense freshwater wilderness.",List.of("North Woods","Upper Great Lakes","Canadian Shield"),
                List.of("Lake country","Forested ancient ridges","Rocky inland seas","Rare pale cliff coasts"),List.of("Scale before spectacle","Ordinary wilderness","Vanilla survival")),
            new TerrainProfile(t.elevations(),t.roughness(),t.valleyScale(),"Rounded eroded wooded uplands.",TerrainStyle.NORTHERN_FOREST,t.detailProfile(),null,t.advancedProfile()),
            new ClimateProfile(ClimateBand.TEMPERATE_MONTANE,t.temperature(),t.moisture(),"Cool continental mixed forest."),
            new HydrologyProfile("Downhill rivers through lake country.","Many irregular lakes and occasional inland seas.",true),
            new VegetationProfile("Regional mixed hardwood, birch and conifer communities.",List.of("spruce","oak","birch"),List.of("grass","shrubs","moderate ferns"),TreeSpecies.SPRUCE,TreeSpecies.OAK,t.canopy()),
            new SurfacePalette("Ancient shield rock and occasional pale sandstone shores.",List.of(new BlockPaletteEntry("minecraft:stone","shield outcrops"),new BlockPaletteEntry("minecraft:andesite","old ridges"),new BlockPaletteEntry("minecraft:sandstone","rare coastal layers")),"Subtle forest floors and rocky shores."),
            new FeatureGenerationPlan(List.of("inland sea","forested escarpment","pale cliff coast"),List.of("rock shelves","islands","fallen logs","wetland shores")),placement);
    }
}
