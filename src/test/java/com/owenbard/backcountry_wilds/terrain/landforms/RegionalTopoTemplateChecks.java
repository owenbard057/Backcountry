package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.util.Map;

public final class RegionalTopoTemplateChecks {
    private RegionalTopoTemplateChecks() {}

    public static void run() {
        int total = 0;
        for (var entry : Map.of(TerrainStyle.ANCIENT_RAINFOREST, 11, TerrainStyle.TROPICAL_ARCHIPELAGO, 11,
                TerrainStyle.NORTHERN_FOREST, 10, TerrainStyle.MEADOW_PLAINS, 10,
                TerrainStyle.HIGH_PLATEAU, 10, TerrainStyle.APPALACHIAN_HIGHLANDS, 10).entrySet()) {
            var templates = RegionalTopoTemplates.forStyle(entry.getKey());
            if (templates.size() != entry.getValue()) throw new AssertionError("Wrong count for " + entry.getKey());
            for (var template : templates) {
                var grid = template.grid();
                double sample = grid.sample((grid.width()-1)*.75, (grid.height()-1)*.75);
                if (!Double.isFinite(sample) || sample < 0 || sample > 1) throw new AssertionError(template.id);
                if (template.id.equals("hundred_islands") && (template.reliefMeters > 80 || template.baseMeters >= 0)) {
                    throw new AssertionError("Hundred Islands lost the shallow-water source crop");
                }
                total++;
            }
        }
        System.out.println("Decoded " + total + " bundled regional elevation grids");
    }
}
