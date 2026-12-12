package com.owenbard.backcountry_wilds.terrain.landforms;
import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.*;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
/** Broad irregular massif patches with branching glacial valleys, distinct from Divide's linear range. */
public final class CascadeLandform implements HierarchicalLandform {
    private record Column(Sample sample,Shape shape) {}
    private record Massif(double cx,double cz,double cosine,double sine,double rx,double rz,double strength,boolean dominant) {}
    private final long seed; private final AdvancedTerrainProfile p;
    private final boolean roundJoins;
    private final boolean broadFlanks;
    private final GradientNoise warp,low,branch,joints;
    private final SurfaceField mass,primary,secondary,peaks,valleys,sideValleys,cirques;
    private final SurfaceField broadPrimary,broadValleys,broadSideValleys;
    private final BoundedCache<Column> columns=new BoundedCache<>(16384);
    private final RegionalCache<Massif> massifs=new RegionalCache<>(256);
    public CascadeLandform(long seed,AdvancedTerrainProfile p){
        this(seed,p,false);
    }
    public CascadeLandform(long seed,AdvancedTerrainProfile p,boolean roundJoins){
        this(seed,p,roundJoins,false);
    }
    public CascadeLandform(long seed,AdvancedTerrainProfile p,boolean roundJoins,boolean broadFlanks){
        this.seed=seed;this.p=p;this.roundJoins=roundJoins;this.broadFlanks=broadFlanks;
        warp=new GradientNoise(seed^0x43415357415250L);low=new GradientNoise(seed^0x4341534c4f574cL);
        branch=new GradientNoise(seed^0x4341534252414eL);joints=new GradientNoise(seed^0x4341534a4f494eL);
        mass=LandformFields.mountainMass(seed,p.mountainMassScale());
        primary=LandformFields.primaryRidge(seed^0x434153505249L,p.ridgeScale(),p.ridgeSharpness());
        secondary=LandformFields.secondaryRidge(seed^0x43415353505552L,p.secondaryRidgeScale(),1.8);
        peaks=LandformFields.peak(seed^0x4341535045414bL,p.ridgeScale()*.65,3.6);
        valleys=LandformFields.glacialValley(seed^0x43415356414cL,p.macroScale()*.78,p.valleyWidth());
        sideValleys=LandformFields.glacialValley(seed^0x43415353494445L,p.macroScale()*.48,p.valleyWidth()*.70);
        cirques=LandformFields.cirque(seed^0x434153434952L,p.valleyWidth()*3.4);
        broadPrimary=LandformFields.primaryRidge(seed^0x434153505249L,p.ridgeScale(),p.ridgeSharpness()*.61);
        broadValleys=LandformFields.glacialValley(seed^0x43415356414cL,p.macroScale()*.78,p.valleyWidth()*1.46);
        broadSideValleys=LandformFields.glacialValley(seed^0x43415353494445L,p.macroScale()*.48,p.valleyWidth()*.96);
    }
    private static double u(long h){return(h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public Sample sampleAt(int x,int z){return column(x,z).sample;}
    public Shape shapeAt(int x,int z){return column(x,z).shape;}
    private Column column(int x,int z){return columns.get(x,z,k->compute(x,z));}
    private Massif massifAt(int gx,int gz){return massifs.get(gx,gz,k->{
        double cell=p.mountainMassScale();long h=Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL^0x4341534d415353L);
        double cx=(gx+.22+u(Hash64.mix(h+1))*.56)*cell,cz=(gz+.22+u(Hash64.mix(h+2))*.56)*cell;
        double angle=u(Hash64.mix(h+3))*Math.PI;boolean dominant=u(h)<.16;
        return new Massif(cx,cz,Math.cos(angle),Math.sin(angle),cell*(dominant?.80:.66),cell*(.50+u(Hash64.mix(h+4))*.18),dominant?1.10:.90+u(Hash64.mix(h+5))*.13,dominant);
    });}
    private Column compute(int x,int z){
        double wx=x+warp.sample(x/p.domainWarpScale(),z/p.domainWarpScale())*p.domainWarpStrength();
        double wz=z+warp.sample(x/p.domainWarpScale()+17,z/p.domainWarpScale()-11)*p.domainWarpStrength();
        double cell=p.mountainMassScale();int gx=(int)Math.floor(wx/cell),gz=(int)Math.floor(wz/cell);
        double footprint=0,dominance=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            var m=massifAt(gx+dx,gz+dz);
            double ax=(wx-m.cx)*m.cosine+(wz-m.cz)*m.sine,az=-(wx-m.cx)*m.sine+(wz-m.cz)*m.cosine;
            double radius=ax*ax/(m.rx*m.rx)+az*az/(m.rz*m.rz);
            double f=Math.exp(-radius*.88)*m.strength;
            footprint=roundJoins?smoothMax(footprint,f,.14):Math.max(footprint,f);
            if(m.dominant)dominance=Math.max(dominance,smooth((f-.45)/.55));
        }
        var neutral=new FieldContext(seed,p.regionalElevation(),1,1,0,0,1,0,0,0,0,0,1,0,0,p.geologicalResistance(),.5,.95,.55);
        double envelope=Math.clamp(footprint*(.78+.22*mass.sample(wx,wz,neutral)),0,1);
        double mainValley=valleys.sample(wx,wz,neutral);
        double sideValley=sideValleys.sample(wx,wz,neutral);
        double sideStrength=.45+.55*smooth((branch.sample(wx/850,wz/850)+.2)/.5);
        double ridgeSignal=primary.sample(wx,wz,neutral);
        if(broadFlanks) {
            double flare=.35+.35*smooth((joints.sample(wx/324+8,wz/324-3)+.32)/.64);
            double nativeFloor=smoothMax(mainValley,sideValley*sideStrength,.13);
            double shoulder=flare*.85*(1-smooth((nativeFloor-.76)/.24));
            mainValley+=flare*(broadValleys.sample(wx,wz,neutral)-mainValley);
            sideValley+=flare*.85*(broadSideValleys.sample(wx,wz,neutral)-sideValley);
            ridgeSignal+=shoulder*(broadPrimary.sample(wx,wz,neutral)-ridgeSignal);
        }
        sideValley*=sideStrength;
        double valley=roundJoins?smoothMax(mainValley,sideValley,.13):Math.max(mainValley,sideValley);
        double ridge=ridgeSignal*(1-valley*.90);
        var context=new FieldContext(seed,p.regionalElevation(),envelope,ridge,0,valley,1,0,0,0,0,0,1,0,0,p.geologicalResistance(),envelope*(1-valley),.95,.55);
        double spur=secondary.sample(wx,wz,context);
        double cirque=cirques.sample(wx,wz,context)*smooth((envelope-.52)/.30)*(1-valley*.5);
        double regional=p.regionalElevation()+15+low.fbm(x/850.0,z/850.0,2,2,.35)*17;
        double body=p.mountainMassStrength()*envelope;
        double cut=body*valley*Math.clamp(p.valleyStrength()*.93,0,.88);
        double crown=p.ridgeStrength()*ridge*Math.pow(envelope,1.65);
        double peak=peaks.sample(wx,wz,context)*Math.pow(envelope,2.2)*(90+dominance*35)*(1-valley);
        double meso=p.secondaryRidgeStrength()*spur*.65-p.valleyDepth()*cirque*.23;
        double micro=joints.sample((wx+regional*.3)/52,(wz-regional*.2)/52)*p.microRoughness()*envelope*(1-valley);
        double height=regional+body-cut+crown+peak+meso+micro;
        // Soft ceiling retains rounded/pointed crowns rather than clipping a horizontal summit.
        if(height>480)height=480+15*(1-Math.exp(-(height-480)/15));
        return new Column(new Sample(height,.65,envelope,valley,meso+micro),new Shape(regional,envelope,ridge,spur,valley,cirque,meso,micro));
    }
    private static double smoothMax(double a,double b,double width) {
        double overlap=Math.max(0,Math.min(Math.min(a,b),width-Math.abs(a-b)));
        return Math.min(1,Math.max(a,b)+overlap*overlap/(4*width));
    }
}
