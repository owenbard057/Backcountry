package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform.*;
import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;

/** Compact volcanic ridges and low coastal platforms, composed over existing island geography. */
public final class AdvancedTropicalLandform {
    private final GradientNoise shape,fractures;
    private final SurfaceField summitJoints;
    private final AdvancedTerrainProfile profile;
    public AdvancedTropicalLandform(long seed,AdvancedTerrainProfile profile){
        this.profile=profile;shape=new GradientNoise(seed^0x54524f5053484150L);fractures=new GradientNoise(seed^0x54524f504a4f494eL);
        summitJoints=FieldOps.power(FieldOps.ridge(FieldOps.noise(seed,0x54524f505249424cL,95)),profile.ridgeSharpness());
    }
    private static double unit(long h){return(h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public static boolean rocky(Cay cay){return cay.peak()>90;}
    public double cayRadius(Cay cay,int x,int z){
        double a=unit(Hash64.mix(cay.salt()+41))*Math.PI,cos=Math.cos(a),sin=Math.sin(a);
        double rx=x-cay.x(),rz=z-cay.z(),aspect=.65+unit(Hash64.mix(cay.salt()+42))*.28;
        double u=(rx*cos+rz*sin)/cay.radius(),v=(-rx*sin+rz*cos)/(cay.radius()*aspect);
        // Rotated, unequal lobes with world-space coastal notches; no radial cone footprint.
        double theta=Math.atan2(v,u),edge=1+.18*Math.sin(theta*3+unit(cay.salt())*6.28)+.11*Math.sin(theta*5+a);
        return Math.hypot(u,v)/edge+shape.sample(x/34.0+11.7,z/34.0-6.2)*.15;
    }
    public double cayHeight(Cay cay,double r,int x,int z){
        if(rocky(cay)){
            double crown=1-smooth((r-.23)/.20),shoulder=1-smooth((r-.30)/.48),apron=1-smooth((r-.55)/.55);
            double broken=fractures.sample(x/19.0+3.4,z/19.0-8.1);
            return 53+(cay.peak()-53)*(.72*crown+.20*shoulder+.08*apron)+broken*3*shoulder*(1-crown);
        }
        double platform=1-smooth((r-.55)/.28),shelf=1-smooth((r-.75)/.25);
        return 53+11*shelf+(cay.peak()-64)*platform+shape.sample(x/23.0-4.3,z/23.0+7.1)*.6*platform;
    }
    public boolean cayGrass(Cay cay,int x,int z){
        double r=cayRadius(cay,x,z);return r<.34+shape.sample(x/31.0-2.4,z/31.0+8.7)*.20;
    }
    public double beachLimit(int x,int z){return Math.clamp(74+shape.sample(x/185.0+4.3,z/185.0-9.7)*23+fractures.sample(x/49.0-3.1,z/49.0+7.4)*8,66,88);}
    private volatile boolean natural;
    /** Terrain 24 volcano shape; see {@link #naturalVolcano}. */
    public void natural(boolean on){natural=on;}
    /**
     * Terrain 24: a stratovolcano as it stands in nature. The flank is concave (steep near the
     * crater, easing into a long apron), and erosion only removes rock: narrow barrancos that
     * wander a little, deepen down the cone and die out on the apron. The older shape added
     * raised radial ribs and summit joints, which read as ridges and spikes.
     */
    private double naturalVolcano(Island island,double r,double u,double v,int x,int z){
        double phase=unit(island.salt())*6.28;
        double mass=.82*Math.pow(Math.max(0,1-r),1.65)+.18*Math.pow(Math.max(0,1-r),.9);
        double theta=Math.atan2(v,u)+shape.sample(x/210.0+5.1,z/210.0-2.7)*.42+fractures.sample(x/60.0,z/60.0)*.07;
        double gully=Math.pow(Math.max(0,Math.cos(theta*15+phase)),10)+.6*Math.pow(Math.max(0,Math.cos(theta*23-phase*1.7)),14);
        double down=smooth((r-.16)/.22)*(1-smooth((r-.80)/.18));
        double strength=.35+.65*smooth((fractures.sample(Math.cos(theta)*3.1+7.3,Math.sin(theta)*3.1-2.2)+.25)/.6);
        double cut=gully*(3+7*smooth((r-.2)/.35))*down*strength;
        double uneven=shape.fbm(x/90.0-3.3,z/90.0+8.8,2,2,.45)*3*smooth((r-.1)/.2);
        return 53+(island.peak()-53)*mass-cut+uneven;
    }
    public double volcanoHeight(Island island,double r,double u,double v,int x,int z){
        if(natural)return naturalVolcano(island,r,u,v,x,z);
        double theta=Math.atan2(v,u),phase=unit(island.salt())*6.28;
        double radial=theta+shape.sample(x/160.0,z/160.0)*.30;
        double ribs=Math.pow(Math.max(0,Math.cos(radial*7+phase)),3);
        double gullies=Math.pow(Math.max(0,Math.cos(radial*11-phase)),8);
        double upper=smooth((.78-r)/.45),foot=smooth((1-r)/.25);
        double mass=Math.pow(Math.max(0,1-r),1.02);
        // Radial ridges converge on a compact asymmetric summit, not an even circular cone.
        double ridge=(ribs*.70-gullies*.65)*profile.secondaryRidgeStrength()*upper*foot;
        double joints=(summitJoints.sample(x,z,FieldContext.BASE)-.5)*profile.mesoRoughness()*upper;
        return 53+(island.peak()-53)*mass+ridge+joints;
    }
    public double craterDistance(Island island,int x,int z){
        double dx=x-island.x(),dz=z-island.z(),theta=Math.atan2(dz,dx);
        double edge=1+.07*Math.sin(theta*3+unit(island.salt())*6.28);
        return Math.hypot(dx,dz)/edge;
    }
    public double crater(Island island,int x,int z){return 1-smooth((craterDistance(island,x,z)-15)/17);}
    public double summitRim(Island island,int x,int z){
        double d=craterDistance(island,x,z),theta=Math.atan2(z-island.z(),x-island.x());
        double ring=smooth((d-19)/9)*(1-smooth((d-48)/24));
        if(natural)return ring*(island.peak()-21+Math.cos(theta-unit(island.salt())*6.28)*5+shape.sample(x/45.0+1.9,z/45.0-7.4)*2.5);
        double horns=Math.pow(Math.max(0,Math.cos(theta*5+unit(island.salt())*6.28+shape.sample(x/80.0,z/80.0))),4);
        return ring*(island.peak()-20+horns*24+Math.abs(fractures.sample(x/25.0,z/25.0))*9);
    }
    public double rimWeight(Island island,int x,int z){double d=craterDistance(island,x,z);return smooth((d-19)/9)*(1-smooth((d-48)/24));}
}
