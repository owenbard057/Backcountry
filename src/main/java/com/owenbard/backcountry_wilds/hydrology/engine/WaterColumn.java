package com.owenbard.backcountry_wilds.hydrology.engine;

/** Inclusive top solid block and top water block. Dry columns have waterY below bedY. */
public record WaterColumn(int bedY, int waterY, WaterFeatureType type, boolean waterfall, double flow, double bankMoisture) {
    public boolean wet() { return waterY > bedY; }
    public static WaterColumn dry(int y) { return new WaterColumn(y, y - 1, WaterFeatureType.NONE, false, 0, 0); }
}
