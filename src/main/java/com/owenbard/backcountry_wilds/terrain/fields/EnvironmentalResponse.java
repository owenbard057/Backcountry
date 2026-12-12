package com.owenbard.backcountry_wilds.terrain.fields;

import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;

/** Cheap ecological consumers of cached terrain; no geographic searches or mutable randomness. */
public final class EnvironmentalResponse {
    private EnvironmentalResponse() {}
    public static double canopyFactor(FieldContext c,AdvancedTerrainProfile p,double moisture,double bank) {
        if(!p.enabled())return 1;
        double dry=Math.clamp(1-moisture,0,1),exposed=c.exposure()*(1-c.valley());
        double erosion=Math.clamp(c.erosion()/30,0,1)*Math.clamp(c.slope(),0,1);
        double shelter=c.valley()*(1-Math.clamp(c.slope(),0,1));
        return Math.clamp(1-exposed*dry*(.14+.16*p.glacialInfluence())-erosion*.16
            +shelter*moisture*bank*.09*p.fluvialInfluence(),.55,1.08);
    }
    public static double understoryAddition(FieldContext c,AdvancedTerrainProfile p,double moisture,double bank) {
        if(!p.enabled())return 0;
        double sheltered=Math.clamp(c.curvature()*25,0,1)*c.valley();
        return (.06*bank+.05*sheltered+.012*c.deposition())*moisture*p.fluvialInfluence()
            *(1-Math.clamp(c.slope(),0,1))-Math.clamp(c.erosion()/45,0,1)*.06;
    }
    public static int soilDepthAddition(FieldContext c,AdvancedTerrainProfile p,double slope) {
        return p.enabled()&&slope<.35&&c.deposition()>.22?1:0;
    }
    public static double rockClusterBias(FieldContext c,AdvancedTerrainProfile p) {
        if(!p.enabled())return 0;
        return Math.clamp(c.erosion()/45,0,1)*p.geologicalResistance()*.11
            +Math.clamp(c.deposition()/4,0,1)*p.fluvialInfluence()*.06;
    }
}
