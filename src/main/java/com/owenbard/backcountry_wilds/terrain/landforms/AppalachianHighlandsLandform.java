package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;

/** Folded, rounded ridgelines with forested gaps and broader stream coves. */
public final class AppalachianHighlandsLandform implements TerrainLandform {
    private final GradientNoise folds, climateRelief, tributaries;
    private final boolean variedRidges;

    public AppalachianHighlandsLandform(long seed) {
        this(seed,false);
    }

    public AppalachianHighlandsLandform(long seed,boolean variedRidges) {
        this.variedRidges=variedRidges;
        folds=new GradientNoise(seed ^ 0x415050464f4c4453L);
        climateRelief=new GradientNoise(seed ^ 0x4150504d41535353L);
        tributaries=new GradientNoise(seed ^ 0x415050434f564553L);
    }

    @Override public Sample sampleAt(int x,int z) {
        // Long axes run northeast to southwest, with broad bends and branching spurs.
        double east=x*.8+z*.6,along=x*.6-z*.8;
        double bend=folds.sample(east/1800.0+8,along/2600.0-4)*260;
        double across=east+bend+folds.sample(east/550.0,along/1400.0)*50;
        double envelope=Math.clamp(.62+climateRelief.sample(east/3300.0,along/4200.0)*.85,.18,1);
        double phase=across/570.0+folds.sample(east/1150.0-9,along/1450.0+3)*.48;
        if(variedRidges)phase+=folds.sample(east/1750.0+17,along/2240.0-8)*.78;
        double crest=.5+.5*Math.cos(phase*Math.PI*2);
        double rounded=Math.pow(crest,.85);
        double gap=1-smooth((Math.abs(tributaries.sample(east/980.0-15,along/650.0+7))-.02)/.16);
        double cove=gap*(1-rounded*.72);
        double spurs=folds.fbm(across/260.0+17,along/480.0-5,3,2,.43);
        double height=91+envelope*46+rounded*envelope*(142-gap*(variedRidges?45:26))+spurs*20-cove*18;
        if(variedRidges&&height>250)height=250+25*(1-Math.exp(-(height-250)/25));
        return new Sample(Math.clamp(height,73,275),.64,envelope*(.40+.44*rounded),Math.max(cove,(1-rounded)*.62),0);
    }

    private static double smooth(double value) {
        double t=Math.clamp(value,0,1);
        return t*t*(3-2*t);
    }
}
