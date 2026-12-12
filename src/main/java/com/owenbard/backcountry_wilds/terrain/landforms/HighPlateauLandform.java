package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;

/** Raised rolling grasslands and wooded basins, cut by pale bedrock gorges. */
public final class HighPlateauLandform implements TerrainLandform {
    private final GradientNoise shelf, drainage, relief;

    public HighPlateauLandform(long seed) {
        shelf=new GradientNoise(seed ^ 0x484947485348454cL);
        drainage=new GradientNoise(seed ^ 0x4849474844524149L);
        relief=new GradientNoise(seed ^ 0x48494748524f4c4cL);
    }

    @Override public Sample sampleAt(int x,int z) {
        double wx=x+drainage.sample(x/1650.0+7,z/1650.0-5)*180;
        double wz=z+drainage.sample(x/1650.0-3,z/1650.0+9)*180;
        double uplift=smooth((shelf.fbm(wx/2400.0,wz/2400.0,2,2,.4)+.4)/.8);
        double plateau=163+uplift*85+relief.fbm(wx/480.0,wz/610.0,3,2,.4)*29;
        double trunk=Math.abs(drainage.fbm(wx/1500.0+12,wz/1750.0-8,2,2,.35));
        double forks=Math.abs(drainage.sample(wx/750.0-7,wz/960.0+15));
        double shoulder=1-smooth((trunk-.044)/.107);
        double innerCut=1-smooth((trunk-.024)/.065);
        double canyon=shoulder*.29+innerCut*.71;
        // Tributaries peter out away from the broader canyon belt.
        double tributary=(1-smooth((forks-.015)/.10))*(1-smooth((trunk-.11)/.34))*.47;
        double basin=1-smooth((trunk-.06)/.29);
        double cut=1-(1-canyon)*(1-tributary);
        double height=plateau-basin*11-cut*(56+uplift*45);
        return new Sample(Math.clamp(height,72,287),.62,.28+uplift*.29,Math.max(basin*.55,cut),0);
    }

    private static double smooth(double value) {
        double t=Math.clamp(value,0,1);
        return t*t*(3-2*t);
    }
}
