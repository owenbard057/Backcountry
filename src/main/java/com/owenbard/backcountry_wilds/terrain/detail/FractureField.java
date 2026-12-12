package com.owenbard.backcountry_wilds.terrain.detail;

import com.owenbard.backcountry_wilds.core.noise.Hash64;

/** Continuous intersecting rock spurs with angular junctions and irregular segment lengths. */
public final class FractureField {
    private final long seed;
    public FractureField(long seed){this.seed=seed;}

    /** Cellular distance gaps are continuous across cells, but retain distinct crest creases. */
    public double sample(double x,double z) {
        int cx=(int)Math.floor(x),cz=(int)Math.floor(z);
        double first=Double.MAX_VALUE,second=Double.MAX_VALUE;
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
            int gx=cx+dx,gz=cz+dz;
            long h=Hash64.mix(seed^Hash64.mix(((long)gx*0x9E3779B97F4A7C15L)^((long)gz*0xC2B2AE3D27D4EB4FL)));
            double px=gx+.08+.84*((h&0xffffffL)/(double)0x1000000);
            double pz=gz+.08+.84*(((h>>>24)&0xffffffL)/(double)0x1000000);
            double vx=x-px,vz=z-pz,distance=vx*vx+vz*vz;
            if(distance<first){second=first;first=distance;}else if(distance<second)second=distance;
        }
        return 1-Math.clamp((Math.sqrt(second)-Math.sqrt(first))*1.8,0,1);
    }
}
