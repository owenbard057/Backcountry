package com.owenbard.backcountry_wilds.terrain.detail;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

/** Connected geographic bedrock shoulders, distinct from decorative loose stones. */
public final class BedrockLandforms {
    public record Sample(double relief,double rock){}
    private static final Sample ZERO=new Sample(0,0);
    private final long seed;private final GradientNoise warp,corridors;
    public BedrockLandforms(long seed){this.seed=seed;warp=new GradientNoise(seed^0x534c414257415250L);corridors=new GradientNoise(seed^0x534c4142434f5252L);}
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
    private static double smooth(double v){v=Math.clamp(v,0,1);return v*v*(3-2*v);}
    public Sample sampleAt(int x,int z,double height,double slope,double envelope,double protection,TerrainStyle style){
        if(style==TerrainStyle.MEADOW_PLAINS||style==TerrainStyle.NORTHERN_FOREST||protection>=1)return ZERO;
        double upper=smooth((height-(style==TerrainStyle.TROPICAL_ARCHIPELAGO?100:140))/(style==TerrainStyle.TROPICAL_ARCHIPELAGO?130:155));
        double habitat=smooth((height-105)/50)*smooth((envelope-.04)/.35)*(1-smooth((slope-1.1)/1.0))*(1-protection);
        if(habitat<=0)return ZERO;
        double wx=x+warp.sample(x/510.0+7,z/510.0-11)*35,wz=z+warp.sample(x/510.0-9,z/510.0+13)*35;
        int gx=(int)Math.floor(wx/128),gz=(int)Math.floor(wz/128);double rock=0,relief=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            long h=Hash64.mix(seed^(gx+dx)*0x9e3779b97f4a7c15L^(gz+dz)*0xc2b2ae3d27d4eb4fL^0x534c41424d415353L);
            double frequency=smooth((.25+upper*.62-unit(h))/.15);if(frequency==0)continue;
            double cx=(gx+dx+.2+unit(Hash64.mix(h+1))*.6)*128,cz=(gz+dz+.2+unit(Hash64.mix(h+2))*.6)*128;
            double angle=unit(Hash64.mix(h+3))*Math.PI,c=Math.cos(angle),s=Math.sin(angle);
            double ax=(wx-cx)*c+(wz-cz)*s,az=-(wx-cx)*s+(wz-cz)*c;
            double radius=24+upper*42+unit(Hash64.mix(h+4))*9;
            double nx=ax/(radius*(1.1+unit(Hash64.mix(h+5))*.7)),nz=az/(radius*.7);
            double r=style==TerrainStyle.NORTHERN_DIVIDE||style==TerrainStyle.SANDSTONE_PLATEAUS?
                Math.pow(Math.abs(nx),1.45)+Math.pow(Math.abs(nz),1.65):nx*nx+nz*nz;
            double shape=1-smooth((r-.12)/.88);
            double corridor=smooth((Math.abs(corridors.sample((wx+height*.08)/92,(wz-height*.06)/92))-.045)/.12);
            double shoulder=shape*frequency*corridor*habitat;
            double budget=style==TerrainStyle.GRANITE_MOUNTAINS?10+upper*24:style==TerrainStyle.NORTHERN_DIVIDE?8+upper*22:style==TerrainStyle.SANDSTONE_PLATEAUS?7+upper*15:7+upper*17;
            relief=Math.max(relief,shoulder*budget);rock=Math.max(rock,shoulder);
        }
        return new Sample(relief,rock);
    }
}
