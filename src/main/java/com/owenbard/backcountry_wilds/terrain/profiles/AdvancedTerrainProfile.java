package com.owenbard.backcountry_wilds.terrain.profiles;

import com.google.gson.*;
import com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType;
import java.util.*;

/** Static pre-terrain recipe controls. Distances/amplitudes are blocks; suitability controls are units. */
public record AdvancedTerrainProfile(boolean enabled,double regionalElevation,double macroScale,
    double mountainMassStrength,double mountainMassScale,double ridgeStrength,double ridgeSharpness,double ridgeScale,
    double secondaryRidgeStrength,double secondaryRidgeScale,double valleyStrength,double valleyWidth,double valleyDepth,
    double basinStrength,double cliffStrength,double cliffThreshold,double domainWarpScale,double domainWarpStrength,
    double drainageDensity,double drainageIncision,double erosionStrength,double geologicalResistance,
    double glacialInfluence,double fluvialInfluence,double mesoRoughness,double microRoughness,Map<LandformType,Double> weights) {
    public AdvancedTerrainProfile {
        bounded(regionalElevation,8,500,"regional_elevation");
        for(double scale:new double[]{macroScale,mountainMassScale,ridgeScale,secondaryRidgeScale,domainWarpScale})bounded(scale,8,100_000,"field scale");
        bounded(mountainMassStrength,0,512,"mountain_mass_strength");bounded(ridgeStrength,0,512,"ridge_strength");bounded(secondaryRidgeStrength,0,512,"secondary_ridge_strength");
        bounded(ridgeSharpness,.25,12,"ridge_sharpness");bounded(valleyWidth,1,10_000,"valley_width");bounded(valleyDepth,0,512,"valley_depth");
        for(double value:new double[]{valleyStrength,basinStrength,cliffStrength,cliffThreshold,drainageDensity,erosionStrength,geologicalResistance,glacialInfluence,fluvialInfluence})bounded(value,0,1,"unit control");
        bounded(domainWarpStrength,0,4096,"domain_warp_strength");if(domainWarpStrength>domainWarpScale)throw new IllegalArgumentException("Domain warp exceeds its wavelength");
        bounded(drainageIncision,0,256,"drainage_incision");bounded(mesoRoughness,0,128,"meso_roughness");bounded(microRoughness,0,32,"micro_roughness");
        if(microRoughness>mesoRoughness)throw new IllegalArgumentException("Micro roughness exceeds meso relief");
        var copy=new EnumMap<LandformType,Double>(LandformType.class);Objects.requireNonNull(weights,"weights");
        for(var entry:weights.entrySet()){Objects.requireNonNull(entry.getKey());bounded(entry.getValue(),0,1,"landform weight");copy.put(entry.getKey(),entry.getValue());}
        if(enabled&&copy.values().stream().noneMatch(v->v>0))throw new IllegalArgumentException("Enabled advanced recipe has no landforms");
        weights=Collections.unmodifiableMap(copy);
    }
    public double weight(LandformType type){return weights.getOrDefault(type,0.0);}
    public static AdvancedTerrainProfile disabled(){return new AdvancedTerrainProfile(false,64,1600,0,1600,0,1,1000,0,320,0,180,0,0,0,.5,500,0,0,0,0,.5,0,0,0,0,Map.of());}
    private static Map<LandformType,Double> weights(Object... pairs){var result=new EnumMap<LandformType,Double>(LandformType.class);for(int i=0;i<pairs.length;i+=2)result.put((LandformType)pairs[i],((Number)pairs[i+1]).doubleValue());return result;}
    public static AdvancedTerrainProfile divide(){return new AdvancedTerrainProfile(true,105,2200,270,1900,150,3.6,1150,65,240,.9,210,150,.7,.9,.58,680,110,.65,45,.65,.82,.9,.45,32,3.5,weights(LandformType.MOUNTAIN_MASS,1,LandformType.PRIMARY_RIDGE,.9,LandformType.SECONDARY_RIDGE,.8,LandformType.HORN,.65,LandformType.GLACIAL_VALLEY,.85,LandformType.CIRQUE,.7,LandformType.BASIN,.55,LandformType.RAVINE,.3,LandformType.CLIFF_BAND,.65));}
    public static AdvancedTerrainProfile red(){return new AdvancedTerrainProfile(true,92,1900,180,1550,42,2.8,1100,15,280,.9,145,165,.25,.8,.48,620,90,.72,60,.78,.58,0,.95,18,1.7,weights(LandformType.PLATEAU,1,LandformType.ESCARPMENT,.8,LandformType.CANYON,1,LandformType.TRIBUTARY_CANYON,.7,LandformType.MESA,.7,LandformType.BUTTE,.45,LandformType.RAVINE,.6,LandformType.TERRACE,.4));}
    public static AdvancedTerrainProfile granite(){return new AdvancedTerrainProfile(true,105,2300,270,1950,65,2.1,1200,22,370,.85,250,130,.7,.85,.58,740,110,.62,42,.58,.92,.85,.5,12,2,weights(LandformType.MOUNTAIN_MASS,1,LandformType.DOME,.75,LandformType.PEAK,.45,LandformType.PRIMARY_RIDGE,.6,LandformType.GLACIAL_VALLEY,.75,LandformType.BASIN,.6,LandformType.CLIFF_BAND,.7));}
    public static AdvancedTerrainProfile northern(){return new AdvancedTerrainProfile(true,73,1900,72,1650,15,1.5,1200,6,400,.6,280,32,.85,.2,.78,700,85,.72,15,.5,.65,.3,.85,5,.8,weights(LandformType.MOUNTAIN_MASS,.8,LandformType.DOME,.25,LandformType.VALLEY,.7,LandformType.BASIN,.9,LandformType.FLOODPLAIN,.85,LandformType.TERRACE,.2));}
    public static AdvancedTerrainProfile tropical(){return new AdvancedTerrainProfile(true,25,2400,225,1600,68,2.8,900,20,260,.75,170,85,.25,.7,.58,510,75,.8,36,.75,.7,0,.95,10,1.5,weights(LandformType.MOUNTAIN_MASS,.65,LandformType.PRIMARY_RIDGE,.65,LandformType.PEAK,.45,LandformType.VOLCANIC_MASS,.65,LandformType.VALLEY,.65,LandformType.GULLY,.55,LandformType.CLIFF_BAND,.35));}
    /** Shared recipe defaults; registration and native landforms belong to each province. */
    public static AdvancedTerrainProfile cascade(){return new AdvancedTerrainProfile(true,94,2100,310,1750,102,3.1,1050,32,320,.9,215,145,.65,.82,.58,600,125,.82,52,.75,.76,.85,.8,16,2.4,weights(LandformType.MOUNTAIN_MASS,1,LandformType.PRIMARY_RIDGE,.9,LandformType.PEAK,.7,LandformType.VOLCANIC_MASS,.5,LandformType.GLACIAL_VALLEY,.8,LandformType.CIRQUE,.6,LandformType.GULLY,.65,LandformType.CLIFF_BAND,.65,LandformType.BASIN,.6));}
    public static AdvancedTerrainProfile meadow(){return new AdvancedTerrainProfile(true,76,2100,32,1700,8,1.2,1450,3,450,.55,380,20,.55,.10,.8,850,65,.6,10,.35,.45,0,.9,3,.5,weights(LandformType.MOUNTAIN_MASS,.45,LandformType.VALLEY,.55,LandformType.BASIN,.5,LandformType.FLOODPLAIN,1,LandformType.TERRACE,.15));}
    public static AdvancedTerrainProfile fromJson(JsonObject json){return fromJson(json,disabled());}
    public static AdvancedTerrainProfile fromJson(JsonObject j,AdvancedTerrainProfile d) {
        if(j==null)return d;
        if(j.has("recipe"))d=switch(j.get("recipe").getAsString().toLowerCase(Locale.ROOT)){case "divide"->divide();case "red"->red();case "granite"->granite();case "northern"->northern();case "tropical"->tropical();case "cascade"->cascade();case "meadow"->meadow();default->throw new IllegalArgumentException("Unknown advanced recipe: "+j.get("recipe"));};
        var weights=d.weights;
        if(j.has("landform_weights")){var parsed=new EnumMap<LandformType,Double>(LandformType.class);for(var entry:j.getAsJsonObject("landform_weights").entrySet())parsed.put(LandformType.valueOf(entry.getKey().toUpperCase(Locale.ROOT)),entry.getValue().getAsDouble());weights=parsed;}
        return new AdvancedTerrainProfile(j.has("enabled")?j.get("enabled").getAsBoolean():d.enabled,n(j,"regional_elevation",d.regionalElevation),n(j,"macro_scale",d.macroScale),n(j,"mountain_mass_strength",d.mountainMassStrength),n(j,"mountain_mass_scale",d.mountainMassScale),n(j,"ridge_strength",d.ridgeStrength),n(j,"ridge_sharpness",d.ridgeSharpness),n(j,"ridge_scale",d.ridgeScale),n(j,"secondary_ridge_strength",d.secondaryRidgeStrength),n(j,"secondary_ridge_scale",d.secondaryRidgeScale),n(j,"valley_strength",d.valleyStrength),n(j,"valley_width",d.valleyWidth),n(j,"valley_depth",d.valleyDepth),n(j,"basin_strength",d.basinStrength),n(j,"cliff_strength",d.cliffStrength),n(j,"cliff_threshold",d.cliffThreshold),n(j,"domain_warp_scale",d.domainWarpScale),n(j,"domain_warp_strength",d.domainWarpStrength),n(j,"drainage_density",d.drainageDensity),n(j,"drainage_incision",d.drainageIncision),n(j,"erosion_strength",d.erosionStrength),n(j,"geological_resistance",d.geologicalResistance),n(j,"glacial_influence",d.glacialInfluence),n(j,"fluvial_influence",d.fluvialInfluence),n(j,"meso_roughness",d.mesoRoughness),n(j,"micro_roughness",d.microRoughness),weights);
    }
    private static double n(JsonObject j,String key,double d){return j.has(key)?j.get(key).getAsDouble():d;}
    private static void bounded(double v,double min,double max,String name){if(!Double.isFinite(v)||v<min||v>max)throw new IllegalArgumentException("Invalid "+name+": "+v);}
}
