package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import java.util.*;

/** Original normalized geography operations. Nodes/noise are allocated once, never while sampling. */
public final class LandformFields {
    public enum LandformType {MOUNTAIN_MASS,PRIMARY_RIDGE,SECONDARY_RIDGE,PEAK,HORN,DOME,VALLEY,GLACIAL_VALLEY,CIRQUE,BASIN,PLATEAU,ESCARPMENT,CANYON,TRIBUTARY_CANYON,MESA,BUTTE,RAVINE,GULLY,CLIFF_BAND,TERRACE,FLOODPLAIN,VOLCANIC_MASS}
    private LandformFields(){}
    private static double unit(double v){return Math.clamp(v,0,1);}
    private static double smooth(double v){v=unit(v);return v*v*(3-2*v);}
    private static double ridge(double v,double sharpness){return Math.pow(unit(1-Math.abs(v)),sharpness);}
    private static double envelope(FieldContext c){return unit(c.mountainEnvelope());}
    private static double flow(FieldContext c){return smooth(Math.log1p(Math.max(0,c.accumulation()))/Math.log(65));}
    private static void positive(double v,String name){if(!Double.isFinite(v)||v<=0)throw new IllegalArgumentException("Invalid "+name+": "+v);}
    private static SurfaceField source(long seed,long salt,double scale){positive(scale,"wavelength");return FieldOps.noise(seed,salt,scale);}
    private static SurfaceField source(SurfaceField field){return Objects.requireNonNull(field,"source field");}
    private static double width(double width,double scale){positive(width,"width");positive(scale,"wavelength");return Math.clamp(width/scale,.005,.95);}
    public static SurfaceField mountainMass(SurfaceField broad){source(broad);return(x,z,c)->smooth((broad.sample(x,z,c)+.38)/.95);}
    public static SurfaceField mountainMass(long seed,double scale){return mountainMass(source(seed,0x4d415353L,scale));}
    public static SurfaceField primaryRidge(SurfaceField line,double sharpness){source(line);positive(sharpness,"sharpness");return(x,z,c)->ridge(line.sample(x,z,c),sharpness)*envelope(c);}
    public static SurfaceField primaryRidge(SurfaceField line){return primaryRidge(line,3);}
    public static SurfaceField primaryRidge(long seed,double scale,double sharpness){return primaryRidge(source(seed,0x5052494dL,scale),sharpness);}
    public static SurfaceField primaryRidge(long seed,double scale){return primaryRidge(seed,scale,3);}
    public static SurfaceField secondaryRidge(SurfaceField line,double sharpness){source(line);positive(sharpness,"sharpness");return(x,z,c)->ridge(line.sample(x,z,c),sharpness)*envelope(c)*(.25+.75*unit(c.primaryRidge()))*(1-unit(c.valley())*.75);}
    public static SurfaceField secondaryRidge(SurfaceField line){return secondaryRidge(line,2);}
    public static SurfaceField secondaryRidge(long seed,double scale,double sharpness){return secondaryRidge(source(seed,0x5345434fL,scale),sharpness);}
    public static SurfaceField secondaryRidge(long seed,double scale){return secondaryRidge(seed,scale,2);}
    public static SurfaceField peak(SurfaceField a,SurfaceField b,double sharpness){source(a);source(b);positive(sharpness,"sharpness");return(x,z,c)->Math.min(ridge(a.sample(x,z,c),sharpness),ridge(b.sample(x,z,c),sharpness))*envelope(c);}
    public static SurfaceField peak(long seed,double scale,double sharpness){return peak(source(seed,0x5045414bL,scale),source(seed,0x5045414cL,scale*.73),sharpness);}
    public static SurfaceField peak(long seed,double scale){return peak(seed,scale,3);}
    public static SurfaceField horn(SurfaceField a,SurfaceField b,SurfaceField d,double sharpness){source(a);source(b);source(d);positive(sharpness,"sharpness");return(x,z,c)->Math.min(Math.min(ridge(a.sample(x,z,c),sharpness),ridge(b.sample(x,z,c),sharpness)),ridge(d.sample(x,z,c),sharpness))*envelope(c)*(.25+.75*unit(c.resistance()))*(.30+.70*unit(Math.max(c.primaryRidge(),c.cirque())));}
    public static SurfaceField horn(long seed,double scale,double sharpness){return horn(source(seed,0x484f524eL,scale),source(seed,0x484f524fL,scale*.83),source(seed,0x484f5250L,scale*.61),sharpness);}
    public static SurfaceField horn(long seed,double scale){return horn(seed,scale,4);}
    public static SurfaceField dome(SurfaceField a,SurfaceField b){source(a);source(b);return(x,z,c)->{double u=a.sample(x,z,c),v=b.sample(x,z,c);return Math.exp(-3.8*(u*u+v*v))*(.25+.75*envelope(c));};}
    public static SurfaceField dome(long seed,double scale){return dome(source(seed,0x444f4d45L,scale),source(seed,0x444f4d46L,scale*.77));}
    /** Source overload widths are dimensionless signal half-widths; seeded overloads take blocks. */
    public static SurfaceField valley(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->Math.pow(unit(1-Math.abs(axis.sample(x,z,c))/width),1.45)*(.2+.8*Math.max(envelope(c),unit(c.valley())));}
    public static SurfaceField valley(long seed,double scale,double width){return valley(source(seed,0x56414c4cL,scale),width(width,scale));}
    public static SurfaceField valley(long seed,double scale){return valley(seed,scale,scale*.16);}
    public static SurfaceField glacialValley(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->{double d=Math.abs(axis.sample(x,z,c))/width;return(1-smooth((d-.34)/.66))*(.2+.8*Math.max(envelope(c),unit(c.valley())));};}
    public static SurfaceField glacialValley(long seed,double scale,double width){return glacialValley(source(seed,0x474c4143L,scale),width(width,scale));}
    public static SurfaceField glacialValley(long seed,double scale){return glacialValley(seed,scale,scale*.20);}
    public static SurfaceField cirque(SurfaceField a,SurfaceField b){source(a);source(b);return(x,z,c)->{double u=a.sample(x,z,c),v=b.sample(x,z,c);return Math.exp(-18*(u*u+v*v))*envelope(c)*(.25+.75*unit(c.cirque()));};}
    public static SurfaceField cirque(long seed,double scale){return cirque(source(seed,0x43495251L,scale),source(seed,0x43495252L,scale*.72));}
    public static SurfaceField basin(SurfaceField a,SurfaceField b){source(a);source(b);return(x,z,c)->{double u=a.sample(x,z,c),v=b.sample(x,z,c);return Math.exp(-8*(u*u+v*v))*(.25+.75*unit(c.valley()))*(1-unit(c.exposure())*.3);};}
    public static SurfaceField basin(long seed,double scale){return basin(source(seed,0x42415349L,scale),source(seed,0x4241534aL,scale*.87));}
    public static SurfaceField plateau(SurfaceField broad){source(broad);return(x,z,c)->smooth((.5+.5*broad.sample(x,z,c)-.28)/.32);}
    public static SurfaceField plateau(long seed,double scale){return plateau(source(seed,0x504c4154L,scale));}
    public static SurfaceField escarpment(SurfaceField broad){source(broad);return(x,z,c)->(1-smooth(Math.abs(.5+.5*broad.sample(x,z,c)-.48)/.13))*(.25+.75*unit(c.resistance()))*smooth(c.slope()/1.2);}
    public static SurfaceField escarpment(long seed,double scale){return escarpment(source(seed,0x45534341L,scale));}
    public static SurfaceField canyon(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->smooth(1-Math.abs(axis.sample(x,z,c))/width)*(.25+.75*Math.max(unit(c.canyon()),flow(c)));}
    public static SurfaceField canyon(long seed,double scale,double width){return canyon(source(seed,0x43414e59L,scale),width(width,scale));}
    public static SurfaceField canyon(long seed,double scale){return canyon(seed,scale,scale*.12);}
    public static SurfaceField tributaryCanyon(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->smooth(1-Math.abs(axis.sample(x,z,c))/width)*flow(c)*(.25+.75*Math.max(unit(c.canyon()),unit(c.valley())));}
    public static SurfaceField tributaryCanyon(long seed,double scale,double width){return tributaryCanyon(source(seed,0x54524942L,scale),width(width,scale));}
    public static SurfaceField tributaryCanyon(long seed,double scale){return tributaryCanyon(seed,scale,scale*.09);}
    public static SurfaceField mesa(SurfaceField a,SurfaceField b){source(a);source(b);return(x,z,c)->smooth((ridge(a.sample(x,z,c),2)*ridge(b.sample(x,z,c),2)-.32)/.24)*(.25+.75*unit(c.resistance()));}
    public static SurfaceField mesa(long seed,double scale){return mesa(source(seed,0x4d455341L,scale),source(seed,0x4d455342L,scale*.82));}
    public static SurfaceField butte(SurfaceField a,SurfaceField b){source(a);source(b);return(x,z,c)->ridge(a.sample(x,z,c),7)*ridge(b.sample(x,z,c),7)*(.25+.75*unit(c.resistance()));}
    public static SurfaceField butte(long seed,double scale){return butte(source(seed,0x42555454L,scale),source(seed,0x42555455L,scale*.74));}
    public static SurfaceField ravine(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->Math.pow(unit(1-Math.abs(axis.sample(x,z,c))/width),1.3)*flow(c)*(.25+.75*unit(c.erosion()));}
    public static SurfaceField ravine(long seed,double scale,double width){return ravine(source(seed,0x52415649L,scale),width(width,scale));}
    public static SurfaceField ravine(long seed,double scale){return ravine(seed,scale,scale*.10);}
    public static SurfaceField gully(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->Math.pow(unit(1-Math.abs(axis.sample(x,z,c))/width),1.8)*flow(c)*smooth(c.slope()/.8)*(1-unit(c.resistance())*.65);}
    public static SurfaceField gully(long seed,double scale,double width){return gully(source(seed,0x47554c4cL,scale),width(width,scale));}
    public static SurfaceField gully(long seed,double scale){return gully(seed,scale,scale*.08);}
    public static SurfaceField cliffBand(SurfaceField joints){source(joints);return(x,z,c)->(.5+.5*Math.sin(joints.sample(x,z,c)*Math.PI*4))*smooth((c.slope()-.2)/1.1)*unit(c.exposure())*(.25+.75*unit(c.resistance()));}
    public static SurfaceField cliffBand(long seed,double scale){return cliffBand(source(seed,0x434c4946L,scale));}
    public static SurfaceField terrace(SurfaceField broad){source(broad);return(x,z,c)->{double level=unit(.5+.5*broad.sample(x,z,c))*7,whole=Math.floor(level),fraction=level-whole;return(whole+smooth((fraction-.55)/.45))/7;};}
    public static SurfaceField terrace(long seed,double scale){return terrace(source(seed,0x54455252L,scale));}
    public static SurfaceField floodplain(SurfaceField axis,double width){source(axis);positive(width,"signal width");return(x,z,c)->(1-smooth(Math.abs(axis.sample(x,z,c))/width))*flow(c)*(1-smooth(c.slope()/.45))*(.3+.7*Math.max(unit(c.valley()),unit(c.deposition())));}
    public static SurfaceField floodplain(long seed,double scale,double width){return floodplain(source(seed,0x464c4f4fL,scale),width(width,scale));}
    public static SurfaceField floodplain(long seed,double scale){return floodplain(seed,scale,scale*.25);}
    public static SurfaceField volcanicMass(SurfaceField a,SurfaceField b){source(a);source(b);return(x,z,c)->{double u=a.sample(x,z,c),v=b.sample(x,z,c);return Math.exp(-5.5*(u*u+v*v))*(.25+.75*envelope(c));};}
    public static SurfaceField volcanicMass(long seed,double scale){return volcanicMass(source(seed,0x564f4c43L,scale),source(seed,0x564f4c44L,scale*.81));}
    public static SurfaceField field(LandformType type,long seed,AdvancedTerrainProfile p) {
        return switch(type){
            case MOUNTAIN_MASS->mountainMass(seed,p.mountainMassScale());case PRIMARY_RIDGE->primaryRidge(seed,p.ridgeScale(),p.ridgeSharpness());case SECONDARY_RIDGE->secondaryRidge(seed,p.secondaryRidgeScale(),Math.max(1,p.ridgeSharpness()*.65));
            case PEAK->peak(seed,p.ridgeScale()*.63,p.ridgeSharpness());case HORN->horn(seed,p.ridgeScale()*.63,p.ridgeSharpness()*1.15);case DOME->dome(seed,p.mountainMassScale()*.70);
            case VALLEY->valley(seed,p.macroScale(),p.valleyWidth());case GLACIAL_VALLEY->glacialValley(seed,p.macroScale(),p.valleyWidth());case CIRQUE->cirque(seed,p.valleyWidth()*4);case BASIN->basin(seed,p.macroScale()*.7);
            case PLATEAU->plateau(seed,p.mountainMassScale());case ESCARPMENT->escarpment(seed,p.ridgeScale());case CANYON->canyon(seed,p.macroScale(),p.valleyWidth());case TRIBUTARY_CANYON->tributaryCanyon(seed,p.secondaryRidgeScale()*2,p.valleyWidth()*.35);
            case MESA->mesa(seed,p.ridgeScale()*.65);case BUTTE->butte(seed,p.secondaryRidgeScale()*1.2);case RAVINE->ravine(seed,p.secondaryRidgeScale(),p.valleyWidth()*.15);case GULLY->gully(seed,p.secondaryRidgeScale()*.4,p.valleyWidth()*.06);
            case CLIFF_BAND->cliffBand(seed,p.secondaryRidgeScale());case TERRACE->terrace(seed,p.macroScale()*.35);case FLOODPLAIN->floodplain(seed,p.macroScale(),p.valleyWidth()*1.4);case VOLCANIC_MASS->volcanicMass(seed,p.mountainMassScale());
        };
    }
    /** Optional reference composition. Production providers can compose the same vocabulary differently. */
    public static SurfaceField recipe(long seed,AdvancedTerrainProfile p) {
        if(!p.enabled())return FieldOps.constant(p.regionalElevation());
        List<SurfaceField> fields=new ArrayList<>();List<Double> amplitudes=new ArrayList<>();
        for(var type:LandformType.values())if(p.weight(type)>0) {
            fields.add(field(type,seed,p));double amplitude=switch(type){
                case MOUNTAIN_MASS,PLATEAU,VOLCANIC_MASS->p.mountainMassStrength();case DOME->p.mountainMassStrength()*.55;case PRIMARY_RIDGE,PEAK,HORN->p.ridgeStrength();case SECONDARY_RIDGE,MESA,BUTTE->p.secondaryRidgeStrength();
                case VALLEY->-p.valleyDepth()*p.valleyStrength();case GLACIAL_VALLEY->-p.valleyDepth()*p.valleyStrength()*p.glacialInfluence();case CIRQUE->-p.valleyDepth()*p.glacialInfluence()*.55;case BASIN->-p.valleyDepth()*p.basinStrength()*.55;
                case CANYON,TRIBUTARY_CANYON->-p.valleyDepth()*p.valleyStrength()*p.fluvialInfluence();case RAVINE,GULLY->-p.drainageIncision()*p.drainageDensity()*p.erosionStrength();case ESCARPMENT->p.ridgeStrength()*p.cliffStrength()*.6;case CLIFF_BAND->p.secondaryRidgeStrength()*p.cliffStrength();case TERRACE->p.secondaryRidgeStrength()*.35;case FLOODPLAIN->p.drainageIncision()*.25;
            };amplitudes.add(amplitude*p.weight(type));
        }
        SurfaceField[] nodes=fields.toArray(SurfaceField[]::new);double[] gain=new double[amplitudes.size()];for(int i=0;i<gain.length;i++)gain[i]=amplitudes.get(i);
        SurfaceField recipe=(x,z,c)->{double height=p.regionalElevation();for(int i=0;i<nodes.length;i++)height+=nodes[i].sample(x,z,c)*gain[i];return height;};
        return FieldOps.domainWarp(recipe,source(seed,0x5741525058L,p.domainWarpScale()),source(seed,0x574152505aL,p.domainWarpScale()),p.domainWarpStrength());
    }
}
