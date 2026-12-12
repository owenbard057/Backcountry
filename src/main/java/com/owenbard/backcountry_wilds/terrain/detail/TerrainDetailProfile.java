package com.owenbard.backcountry_wilds.terrain.detail;

import com.google.gson.JsonObject;
import java.util.*;

/** Extensible geology/runoff response. The shared engine never switches on province identity. */
public record TerrainDetailProfile(double ruggedness,double erosionDepth,double gullyDepth,
    double ridgeStrength,double ridgeSharpness,double cliffStrength,double talusStrength,
    double warpStrength,double glacialInfluence,double rockResistance,double runoff,
    double channelThreshold,double deposition,List<DetailBand> bands) {
    public record Weighted(TerrainDetailProfile profile,double weight) {}
    public TerrainDetailProfile {
        unit(ruggedness,"ruggedness");range(erosionDepth,0,80,"erosionDepth");range(gullyDepth,0,40,"gullyDepth");
        unit(ridgeStrength,"ridgeStrength");range(ridgeSharpness,1,8,"ridgeSharpness");unit(cliffStrength,"cliffStrength");
        unit(talusStrength,"talusStrength");range(warpStrength,0,160,"warpStrength");unit(glacialInfluence,"glacialInfluence");
        unit(rockResistance,"rockResistance");unit(runoff,"runoff");range(channelThreshold,2,256,"channelThreshold");unit(deposition,"deposition");
        bands=List.copyOf(bands);var purposes=EnumSet.noneOf(DetailBand.Purpose.class);
        for(var band:bands)if(!purposes.add(band.purpose()))throw new IllegalArgumentException("Duplicate detail purpose: "+band.purpose());
        if(purposes.size()!=DetailBand.Purpose.values().length)throw new IllegalArgumentException("Every detail purpose needs one band (zero amplitude disables it)");
    }
    private static void unit(double v,String name){range(v,0,1,name);}
    private static void range(double v,double low,double high,String name) {
        if(!Double.isFinite(v)||v<low||v>high)throw new IllegalArgumentException("Invalid "+name+": "+v);
    }
    public DetailBand band(DetailBand.Purpose purpose){for(var band:bands)if(band.purpose()==purpose)return band;throw new java.util.NoSuchElementException();}
    public static TerrainDetailProfile quiet() {
        return new TerrainDetailProfile(0,0,0,0,2,0,0,0,0,.5,0,32,0,
            List.of(new DetailBand(DetailBand.Purpose.RIDGE,320,0),new DetailBand(DetailBand.Purpose.WEATHERING,96,0),new DetailBand(DetailBand.Purpose.LEDGE,24,0)));
    }
    public static TerrainDetailProfile fromJson(JsonObject json) {
        var bands=new ArrayList<DetailBand>();
        for(var element:json.getAsJsonArray("bands")) {
            var b=element.getAsJsonObject();bands.add(new DetailBand(DetailBand.Purpose.valueOf(b.get("purpose").getAsString().toUpperCase(Locale.ROOT)),
                b.get("wavelength").getAsDouble(),b.get("amplitude").getAsDouble()));
        }
        return new TerrainDetailProfile(value(json,"ruggedness"),value(json,"erosion_depth"),value(json,"gully_depth"),
            value(json,"ridge_strength"),value(json,"ridge_sharpness"),value(json,"cliff_strength"),value(json,"talus_strength"),
            value(json,"warp_strength"),value(json,"glacial_influence"),value(json,"rock_resistance"),value(json,"runoff"),
            value(json,"channel_threshold"),value(json,"deposition"),bands);
    }
    private static double value(JsonObject json,String key){return json.get(key).getAsDouble();}
    public static TerrainDetailProfile blend(List<Weighted> influences) {
        if(influences.size()==1){range(influences.getFirst().weight(),Double.MIN_VALUE,1,"weight");return influences.getFirst().profile();}
        double[] values=new double[13];double[][] spectral=new double[3][2];double sum=0;
        for(var weighted:influences) {
            range(weighted.weight(),0,1,"weight");double w=weighted.weight();sum+=w;var p=weighted.profile();
            double[] v={p.ruggedness,p.erosionDepth,p.gullyDepth,p.ridgeStrength,p.ridgeSharpness,p.cliffStrength,p.talusStrength,
                p.warpStrength,p.glacialInfluence,p.rockResistance,p.runoff,p.channelThreshold,p.deposition};
            for(int i=0;i<v.length;i++)values[i]+=v[i]*w;
            for(var purpose:DetailBand.Purpose.values()){var b=p.band(purpose);spectral[purpose.ordinal()][0]+=b.wavelength()*w;spectral[purpose.ordinal()][1]+=b.amplitude()*w;}
        }
        if(sum<=0)throw new IllegalArgumentException("No positive profile weights");
        for(int i=0;i<values.length;i++)values[i]/=sum;
        var result=new ArrayList<DetailBand>();for(var purpose:DetailBand.Purpose.values())result.add(new DetailBand(purpose,spectral[purpose.ordinal()][0]/sum,spectral[purpose.ordinal()][1]/sum));
        return new TerrainDetailProfile(values[0],values[1],values[2],values[3],values[4],values[5],values[6],values[7],values[8],values[9],values[10],values[11],values[12],result);
    }
}
