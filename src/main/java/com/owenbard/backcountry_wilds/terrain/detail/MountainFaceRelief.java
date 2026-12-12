package com.owenbard.backcountry_wilds.terrain.detail;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

/** Visible joint incision on the geographic surface, complementing the 3D rock skin.
 * Samples absolute coordinates and upstream height; no downstream callbacks or block work. */
public final class MountainFaceRelief {
    private final GradientNoise joints,cross,interruptions;
    public MountainFaceRelief(long seed) {
        joints=new GradientNoise(seed^0x56495349424c454aL);
        cross=new GradientNoise(seed^0x56495349424c4543L);
        interruptions=new GradientNoise(seed^0x56495349424c4549L);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public double sampleAt(int x,int z,double height,double slope,double envelope,double exposure,double protection,TerrainStyle style) {
        double face=smooth((slope-.38)/.42)*smooth((envelope-.14)/.32)*smooth((exposure-.12)/.4)*(1-Math.clamp(protection,0,1));
        if(face==0)return 0;
        double width,budget,crossShare;
        switch(style) {
            case GRANITE_MOUNTAINS -> {width=.085;budget=4;crossShare=.15;}
            case CASCADE_MOUNTAINS -> {width=.10;budget=6;crossShare=.25;}
            case NORTHERN_DIVIDE -> {width=.115;budget=9;crossShare=.40;}
            case SANDSTONE_PLATEAUS -> {width=.10;budget=5.5;crossShare=.30;}
            case TROPICAL_ARCHIPELAGO -> {width=.10;budget=4.5;crossShare=.25;}
            case MEADOW_PLAINS -> {return 0;}
            case ANCIENT_RAINFOREST -> {width=.095;budget=3.8;crossShare=.25;}
            case NORTHERN_FOREST -> {width=.075;budget=1.2;crossShare=.12;}
            case HIGH_PLATEAU -> {width=.09;budget=3.1;crossShare=.24;}
            case APPALACHIAN_HIGHLANDS -> {width=.07;budget=1.1;crossShare=.12;}
            default -> throw new IllegalStateException("Unknown face geology "+style);
        }
        // Oblique world-space joint planes: changing surface height bends their
        // traces down a wall, rather than changing phase with local flow vectors.
        double joint=1-smooth(Math.abs(joints.sample((x+height*.31)/42,(z-height*.23)/42))/width);
        double crossing=1-smooth(Math.abs(cross.sample((x-height*.17)/29+11,(z+height*.25)/29-8))/(width*.7));
        double intact=smooth((interruptions.sample(x/95.0,z/95.0)+.30)/.50);
        return -budget*face*Math.clamp((joint+crossing*crossShare)*intact,0,1);
    }

    public double weatheredFlankAt(int x,int z,double height,double slope,double envelope,double protection,TerrainStyle style) {
        double depth=switch(style) {
            case GRANITE_MOUNTAINS -> 9;
            case CASCADE_MOUNTAINS -> 13;
            default -> 0;
        };
        double face=smooth((slope-.36)/.48)*smooth((envelope-.48)/.30)*smooth((height-148)/80)*(1-protection);
        if(depth==0||face<=0)return 0;
        double offset=cross.sample(x/135.0+6,z/135.0-8)*17;
        double slot=1-smooth(Math.abs(joints.sample((x+offset+height*.28)/59.0,(z-offset-height*.32)/59.0))/.22);
        double connected=smooth((interruptions.sample(x/123.0-7,z/123.0+4)+.18)/.58);
        return -depth*face*slot*connected;
    }
}
