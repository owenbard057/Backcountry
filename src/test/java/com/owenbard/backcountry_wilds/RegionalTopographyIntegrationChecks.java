package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

public final class RegionalTopographyIntegrationChecks {
    private RegionalTopographyIntegrationChecks() {}

    public static void main(String[] args) { run(); }

    public static void run() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ProvinceRegistry.bootstrap();
        com.owenbard.backcountry_wilds.terrain.landforms.RegionalTopoTemplateChecks.run();
        for (String province : List.of("meadow_plains", "great_northern_forest", "high_plateau",
                "appalachian_highlands", "ancient_rainforest", "tropical_archipelago")) checkProvince(province);
    }

    private static void checkProvince(String province) {
        var previous = new WorldgenContext(8675309, province, List.of(province), 9, 13, 20);
        var current = new WorldgenContext(8675309, province, List.of(province), 9, 13, 21);
        int different = 0, original = 0;
        int marine = 0;
        int importedSea = 0, importedLand = 0, loweredSeabed = 0;
        boolean waterChecked = false;
        boolean tropical = province.equals("tropical_archipelago");
        int radius = tropical ? 4800 : 2600;
        int step = tropical ? 80 : 100;
        for (int x = -radius; x <= radius; x += step) for (int z = -radius; z <= radius; z += step) {
            double oldHeight = previous.terrain.baseSampleAt(x,z).preciseElevation();
            double height = current.terrain.baseSampleAt(x,z).preciseElevation();
            if (height == oldHeight) original++;
            else different++;
            require(Double.isFinite(height), "DEM height must be finite at " + x + "," + z);
            require(previous.terrain.regionalDemAt(x,z).id().isEmpty(), "Terrain 20 loaded a new crop");
            if (current.terrain.regionalDemAt(x,z).marine()) {
                marine++;
                if(oldHeight>=64&&height<63.5)importedSea++;
                if(oldHeight<64&&height>=65)importedLand++;
                if(height<oldHeight-.25&&height<63.5)loweredSeabed++;
                if(!waterChecked&&tropical&&height<oldHeight-.25&&height<63.5&&current.terrain.elevationAt(x,z)<64) {
                    var water=current.hydrology.columnAt(x,z);
                    require(water.type()==WaterFeatureType.OCEAN&&water.waterY()==64, "Imported marine bed lost its sea plane");
                    waterChecked=true;
                }
            }
        }
        require(different >= 20, province + " must include real DEM relief");
        require(original >= 20, province + " must include untouched procedural countryside");
        System.out.printf("Regional DEM %s: %d blended, %d procedural, %d marine (%d new sea, %d new land, %d lowered seabed)%n",
            province,different,original,marine,importedSea,importedLand,loweredSeabed);
        if(tropical) {
            require(marine>0&&loweredSeabed>0&&importedLand>0, "Tropical crop did not add land and alter seabed relief");
            require(waterChecked, "Tropical fixture never checked a lowered seabed column");
        }
    }

    private static void require(boolean passes, String message) {
        if (!passes) throw new AssertionError(message);
    }
}
