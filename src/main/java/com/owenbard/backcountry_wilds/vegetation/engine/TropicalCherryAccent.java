package com.owenbard.backcountry_wilds.vegetation.engine;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;

/** Upper forest accent, with an island-relative, spatially distorted suitable zone. */
public final class TropicalCherryAccent {
    private final GradientNoise groves;
    public TropicalCherryAccent(long seed){groves=new GradientNoise(seed^0x434845525259L);}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public double probabilityAt(int x,int z,double y,double peak,double volcanic,boolean smallCay,double slope,double moisture,double crater) {
        if(smallCay||crater>0||slope>.6||moisture<.45||peak<155)return 0;
        double region=groves.fbm(x/190.0+9,z/190.0-14,2,2,.45);
        double lower=Math.max(110,peak*.51)+region*22;
        double upper=volcanic>.3?Math.min(185,peak*.78):peak*.94;
        double altitude=smooth((y-lower)/22)*smooth((upper-y)/18);
        double cluster=smooth((region+.1)/.48);
        return altitude*(.025+.20*cluster)*smooth((.63-slope)/.28)*smooth((moisture-.42)/.18);
    }
}
