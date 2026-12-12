package com.owenbard.backcountry_wilds.environment.detail;

import java.util.Map;

/** Candidate-scale downstream terrain view; no feedback into geography or drainage. */
public record DetailPlacementContext(int x, int y, int z, Map<String, Double> provinceWeights,
    double slope, double curvature, double erosion, double deposition, double exposure,
    double moisture, double forest, double drainage, double bank, double flowX, double flowZ,
    boolean wet, boolean actualWaterNearby, boolean vegetationAllowed, double cliffUpslope) {
    public DetailPlacementContext(int x,int y,int z,Map<String,Double> provinceWeights,double slope,double curvature,double erosion,
        double deposition,double exposure,double moisture,double forest,double drainage,double bank,double flowX,double flowZ,
        boolean wet,boolean actualWaterNearby,boolean vegetationAllowed) {
        this(x,y,z,provinceWeights,slope,curvature,erosion,deposition,exposure,moisture,forest,drainage,bank,flowX,flowZ,wet,actualWaterNearby,vegetationAllowed,0);
    }
    public DetailPlacementContext {
        // Fix accumulation order once per candidate, including across JVMs.
        // Map.copyOf does not promise an iteration order for blended weights.
        provinceWeights = java.util.Collections.unmodifiableSortedMap(new java.util.TreeMap<>(provinceWeights));
    }
    public String rejection(DetailPiece piece) {
        var r = piece.rules();
        if (wet) return "fluid column";
        if (r.requiresVegetation() && !vegetationAllowed) return "above vegetation limit";
        if (r.requiresWater() && !actualWaterNearby) return "no actual water nearby";
        if (r.requiresCliffUpslope() && cliffUpslope < .15) return "no measured cliff upslope";
        if (!r.elevation().contains(y)) return "elevation";
        if (!r.slope().contains(slope)) return "slope";
        if (!r.curvature().contains(curvature)) return "curvature";
        if (!r.moisture().contains(moisture)) return "moisture";
        if (!r.erosion().contains(erosion)) return "erosion";
        if (!r.exposure().contains(exposure)) return "exposure";
        if (!r.forest().contains(forest)) return "forest";
        if (drainage < r.minimumDrainage()) return "drainage";
        if (bank < r.minimumBank()) return "bank moisture";
        return "";
    }
    public double affinity(DetailPiece piece) {
        return switch (piece.category()) {
            case BOULDER, OUTCROP -> .5 + exposure * .6 + Math.min(erosion / 35,.7);
            case TALUS -> .35 + Math.min(erosion / 20,1) + slope * .35 + deposition * .1 + cliffUpslope;
            case ALPINE -> .5 + exposure;
            case DEADWOOD, FOREST_FLOOR -> .4 + forest + Math.max(0,curvature) * 2 + Math.min(deposition,.4);
            case UNDERSTORY -> .25 + moisture + forest * .5 + Math.max(0,curvature) * 3;
            case RIPARIAN -> .3 + bank + Math.min(drainage / 40,.5);
        };
    }
}
