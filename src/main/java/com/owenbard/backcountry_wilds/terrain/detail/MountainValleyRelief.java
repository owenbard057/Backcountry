package com.owenbard.backcountry_wilds.terrain.detail;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
/** Valley-margin spurs and interrupted rock joints; broad floors and reservoirs stay quiet. */
public final class MountainValleyRelief {
    private final GradientNoise ribs,joints,warp;
    public MountainValleyRelief(long seed){ribs=new GradientNoise(seed^0x56414c524942L);joints=new GradientNoise(seed^0x56414c4a4f49L);warp=new GradientNoise(seed^0x56414c574152L);}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public double sampleAt(int x,int z,double height,double slope,double mountain,double valley,double protection,TerrainStyle style){return sampleAt(x,z,height,slope,mountain,valley,protection,style,1);}
    /** crackScale below 1 quiets the thin joint traces (terrain 6 relies on slope-aligned gullies). */
    public double sampleAt(int x,int z,double height,double slope,double mountain,double valley,double protection,TerrainStyle style,double crackScale){
        double budget=switch(style){case CASCADE_MOUNTAINS->11;case NORTHERN_DIVIDE->14;case GRANITE_MOUNTAINS->9;case TROPICAL_ARCHIPELAGO->6;default->0;};
        double mask=smooth((slope-.16)/.4)*smooth((mountain-.12)/.35)*smooth((valley-.12)/.26)*(1-smooth((valley-.82)/.16))*(1-Math.clamp(protection,0,1));
        if(budget*mask==0)return 0;
        double wx=x+warp.sample(x/220.0,z/220.0)*34,wz=z+warp.sample(x/220.0+13,z/220.0-7)*34;
        double spur=ribs.fbm(wx/116,wz/116,2,2,.35);
        double crack=1-smooth(Math.abs(joints.sample((wx+height*.28)/37,(wz-height*.21)/37))/.09);
        double breaks=smooth((warp.sample(x/83.0+9,z/83.0-4)+.25)/.48);
        return budget*mask*(spur-.52*crackScale*crack*breaks);
    }
}
