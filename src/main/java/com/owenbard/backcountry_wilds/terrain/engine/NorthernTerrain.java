package com.owenbard.backcountry_wilds.terrain.engine;
import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.engine.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

/** Eroded shield uplands, coherent freshwater planes and irregular forested islands. */
public final class NorthernTerrain {
    public record Sample(double height,double relief,double valley,int lakeLevel,int shoreLevel,double shore,boolean paleCoast,boolean majorLake,double rockIsland) {}
    public record Lake(double x,double z,double rx,double rz,double angle,int level,boolean major,boolean pale) {}
    private final ProvinceEngine provinces;private final long seed;private final boolean rejuvenated;
    private final boolean fracturedIslets;
    private final GradientNoise regional,ridge,detail;
    private final BoundedCache<Sample> samples=new BoundedCache<>(8192);
    private final RegionalCache<Lake> lakes=new RegionalCache<>(1024);
    private final RegionalCache<Boolean> ownership=new RegionalCache<>(512);
    public NorthernTerrain(ProvinceEngine provinces) {this(provinces,false);}
    public NorthernTerrain(ProvinceEngine provinces,boolean rejuvenated) {this(provinces,rejuvenated,false);}
    public NorthernTerrain(ProvinceEngine provinces,boolean rejuvenated,boolean fracturedIslets) {
        this.rejuvenated=rejuvenated;
        this.fracturedIslets=fracturedIslets;
        this.provinces=provinces;seed=provinces.seed();regional=new GradientNoise(seed^0x4e4f5201);
        ridge=new GradientNoise(seed^0x4e4f5202);detail=new GradientNoise(seed^0x4e4f5203);
    }
    private double baseAt(int x,int z) {
        double wx=x+100*detail.sample(x/1800.0+2.7,z/1800.0-9.1),wz=z+100*regional.sample(x/1800.0-3.9,z/1800.0+12.3);
        double upland=smooth((regional.sample(wx/3200.0+8.7,wz/3200.0-13.2)+.30)/.72);
        double oldRidge=smooth((ridge.sample(wx/1050.0+17.1,wz/2700.0-6.3)+.15)/.60);
        double valley=1-smooth((Math.abs(regional.sample(wx/1850.0-12.7,wz/1850.0+9.3))-.04)/.18);
        double shield=rejuvenated?ridge.fbm(wx/470.0-8.1,wz/680.0+13.7,2,2,.38)*32
            +detail.sample(wx/210.0+9.3,wz/360.0-5.7)*14+oldRidge*upland*18:0;
        return shield+96+upland*45+oldRidge*55*(.45+.55*upland)-valley*22
            +detail.fbm(x/140.0+4.3,z/140.0-15.1,3,2,.4)*6;
    }
    private boolean owns(int x,int z) {
        return ownership.get(x,z,u->provinces.influenceAt(x,z,TerrainStyle.NORTHERN_FOREST)==1);
    }
    public Lake smallLake(int cx,int cz) {
        return lakes.get(cx,cz,u->{
            long h=Hash64.mix(seed^0x4e4c414b45L^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL);
            double x=(cx+.455+unit(h)*.09)*1800,z=(cz+.455+unit(Hash64.mix(h+1))*.09)*1800;
            double size=unit(Hash64.mix(h+2));
            // Even the warped, rotated shore envelope fits its cell. Size bias
            // includes woodland ponds as well as long forest lakes.
            double rx=35+Math.pow(size,1.7)*500,rz=25+Math.pow(size,1.4)*375;
            // Each envelope lies inside its grid cell, so distinct water planes never touch.
            int level=(int)Math.round(Math.max(79,baseAt((int)x,(int)z)-8));
            return new Lake(x,z,rx,rz,unit(Hash64.mix(h+3))*Math.PI*2,unit(Hash64.mix(h+4))<.68?level:-1,false,rejuvenated&&unit(Hash64.mix(h+5))<.35);
        });
    }
    private boolean irregularShores;
    /** Terrain 29: lake shores break into bays, peninsulas and narrows instead of a warped oval. */
    public NorthernTerrain irregularShores(boolean on){irregularShores=on;return this;}
    private double radius(Lake l,int x,int z) {
        if(irregularShores) {
            double scale=Math.min(l.rx(),l.rz());
            double wx=x+detail.fbm(x/(scale*.9)+8.1,z/(scale*.9)-5.3,2,2,.5)*scale*.34;
            double wz=z+ridge.fbm(x/(scale*.9)-6.7,z/(scale*.9)+11.1,2,2,.5)*scale*.34;
            double dx=wx-l.x(),dz=wz-l.z(),c=Math.cos(l.angle()),s=Math.sin(l.angle());
            double a=(dx*c+dz*s)/l.rx(),b=(-dx*s+dz*c)/l.rz();
            double small=l.major()?1:Math.clamp(scale/250,.35,1);
            return Math.hypot(a,b)+regional.sample(x/(l.major()?700:180.0)+19.7,z/(l.major()?700:180.0)-8.9)*.11
                +detail.fbm(x/(l.major()?240.0:70.0)-3.3,z/(l.major()?240.0:70.0)+6.1,2,2,.5)*.13*small
                +ridge.sample(x/(l.major()?85.0:30.0)+1.7,z/(l.major()?85.0:30.0)-4.9)*.05*small;
        }
        double wx=x+detail.sample(x/320.0+8.1,z/320.0-5.3)*l.rx()*.075;
        double wz=z+ridge.sample(x/320.0-6.7,z/320.0+11.1)*l.rz()*.075;
        double dx=wx-l.x(),dz=wz-l.z(),c=Math.cos(l.angle()),s=Math.sin(l.angle());
        double a=(dx*c+dz*s)/l.rx(),b=(-dx*s+dz*c)/l.rz();
        return Math.hypot(a,b)+regional.sample(x/(l.major()?700:180.0)+19.7,z/(l.major()?700:180.0)-8.9)*.095;
    }
    public Sample sampleAt(int x,int z){return samples.get(x,z,u->sample(x,z));}
    private Sample sample(int x,int z) {
        double base=baseAt(x,z),relief=smooth((base-110)/80),valley=1-smooth((base-85)/45);
        Lake lake=null;double r=100;
        var geography=provinces.geography();int cx=(int)Math.floor(x/geography.cellSize()),cz=(int)Math.floor(z/geography.cellSize());
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var region=geography.regionAt(cx+dx,cz+dz);
            if(!region.majorWater()||Math.abs(x-region.x())>5600||Math.abs(z-region.z())>5600||!owns((int)region.x(),(int)region.z()))continue;
            var candidate=new Lake(region.x(),region.z(),3350*region.radiusScale(),2350*region.radiusScale(),region.angle(),88+(int)(region.radiusScale()*7),true,region.paleCoast());
            double distance=radius(candidate,x,z);if(distance<r&&distance<1.32){r=distance;lake=candidate;}
        }
        if(lake==null) {
            var candidate=smallLake(Math.floorDiv(x,1800),Math.floorDiv(z,1800));
            if(candidate.level()>0&&Math.abs(x-candidate.x())<850&&Math.abs(z-candidate.z())<850&&owns((int)candidate.x(),(int)candidate.z())) {
                double distance=radius(candidate,x,z);
                // Require the complete shore envelope to be inside a Northern core.
                int reach=(int)(candidate.rx()*1.32+80);
                boolean separated=true;
                for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                    var region=geography.regionAt(cx+dx,cz+dz);
                    if(!region.majorWater()||!owns((int)region.x(),(int)region.z()))continue;
                    var sea=new Lake(region.x(),region.z(),3350*region.radiusScale(),2350*region.radiusScale(),region.angle(),94,true,region.paleCoast());
                    if(radius(sea,(int)candidate.x(),(int)candidate.z())<1.8)separated=false;
                }
                if(separated&&distance<1.32&&owns((int)candidate.x()+reach,(int)candidate.z())&&owns((int)candidate.x()-reach,(int)candidate.z())
                    &&owns((int)candidate.x(),(int)candidate.z()+reach)&&owns((int)candidate.x(),(int)candidate.z()-reach)) {lake=candidate;r=distance;}
            }
        }
        if(lake==null)return new Sample(Math.clamp(base,70,245),relief,valley,-1,-1,0,false,false,0);
        double depth=(lake.major()?27:8+lake.rx()/70)*(1-smooth((r-.18)/.82));
        double bowl=lake.level()+1-depth;
        // Long irregular bedrock ribs emerge as islands; shores never use independent ponds.
        double island=ridge.fbm(x/(lake.major()?480.0:150.0)+27.3,z/(lake.major()?280.0:120.0)-18.7,2,2,.4);
        bowl+=smooth((island-.16)/.19)*(lake.major()?44:19)*(1-smooth((r-.70)/.30));
        double t=smooth((r-1)/.32);
        double height=r<=1?bowl:lerp(lake.level()+1,base,t)
            +4*t*(1-t)*Math.max(0,lake.level()+8-base);
        // Fade headlands along the coast instead of switching their entire height
        // at a noise contour. The front meets the actual bowl shoreline, where
        // the bed first reaches its water plane, rather than leaving a wide apron.
        // Long tapering shoulders join ordinary shore terrain. Existing island
        // ridges suppress the cliff front so it does not cross dry peninsulas.
        double coast=lake.pale()?smooth((regional.sample(x/1600.0-4.1,z/1600.0+8.3)+.05)/.28)
            *(1-smooth((island-.10)/.12)):0;
        boolean pale=coast>.03;
        if(coast>0) {
            double wall=coast*smooth((r-.875)/.0015)*(1-smooth((r-1.14)/.18));
            height+=wall*(40+35*smooth((regional.sample(x/2100.0+7.1,z/2100.0-2.7)+.3)/.6));
            height+=wall*detail.fbm(x/90.0+2.9,z/90.0-13.2,2,2,.4)*4;
        }
        double shore=1-smooth(Math.abs(r-(1-.125*coast))/.28);
        double rockIsland=0;
        if(lake.major()&&r<.82) {
            int ix=Math.floorDiv(x,240),iz=Math.floorDiv(z,240);
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                long salt=Hash64.mix(seed^0x524f434b49534cL^(ix+dx)*0x9e3779b97f4a7c15L^(iz+dz)*0xc2b2ae3d27d4eb4fL);
                if(unit(salt)>.06)continue;
                double px=(ix+dx)*240+40+unit(Hash64.mix(salt+1))*160,pz=(iz+dz)*240+40+unit(Hash64.mix(salt+2))*160;
                double rx=26+unit(Hash64.mix(salt+3))*30,rz=24+unit(Hash64.mix(salt+4))*24;
                double u=(x-px)/rx,v=(z-pz)/rz;
                double radius=Math.hypot(u,v);
                double edge=detail.sample(x/27.0+13.1,z/27.0-19.2);
                if(fracturedIslets) {
                    if(Math.abs(u)>2||Math.abs(v)>2)continue;
                    double angle=unit(Hash64.mix(salt+6))*Math.PI;
                    double a=u*Math.cos(angle)+v*Math.sin(angle),b=v*Math.cos(angle)-u*Math.sin(angle);
                    radius=Math.hypot(a*.78,b*1.16);
                    edge=edge*1.6+detail.sample(x/12.0-5.1,z/12.0+8.7)*.42;
                } else if(Math.abs(x-px)>rx*1.3||Math.abs(z-pz)>rz*1.3)continue;
                double shape=1-smooth((radius+edge*.18-.28)/.72);
                // Blend the whole rooted island into the lake bed, including its
                // submerged apron. Both the footprint and outer-lake mask end at
                // zero, so neither can leave a clipped underwater pedestal.
                double strength=shape*(1-smooth((r-.72)/.10));
                double crest=lake.level()+8+unit(Hash64.mix(salt+5))*15;
                if(fracturedIslets)crest+=ridge.sample(x/43.0+9.3,z/43.0-8.4)*8+detail.sample(x/16.0,z/16.0)*3;
                double top=lerp(height,crest,strength);
                if(top>height){height=top;rockIsland=Math.max(rockIsland,strength);}
            }
        }
        return new Sample(Math.clamp(height,64,245),relief,valley,r<1?lake.level():-1,lake.level(),shore,pale,lake.major(),rockIsland);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
}
