package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;

/** Rounded crown response over Granite's existing enormous massif and dome footprints. */
public final class AdvancedGraniteLandform {
    private AdvancedGraniteLandform(){}
    public static double shapeHeight(double nativeHeight,double dome,AdvancedTerrainProfile profile){
        double shoulder=profile.regionalElevation()+115;
        if(nativeHeight<=shoulder)return nativeHeight;
        double ceiling=profile.regionalElevation()+profile.mountainMassStrength();
        double span=Math.max(1,ceiling-shoulder);
        double t=Math.clamp((nativeHeight-shoulder)/100,0,1);
        double crown=12*profile.weight(LandformFields.LandformType.DOME)*dome*t*t*(3-2*t);
        // Feed the UNCLIPPED native height into a smooth shoulder/crown envelope. No horizontal
        // slab is introduced at the old Y500 cap; lowlands and geographic footprints stay intact.
        return shoulder+span*Math.tanh((nativeHeight+crown-shoulder)/span);
    }
}
