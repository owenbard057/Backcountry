package com.owenbard.backcountry_wilds.terrain.detail;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import java.util.function.BiFunction;
import java.util.List;

/** Bounded H0 -> H1 geological shaping, with named diagnostics and no hydrology dependency. */
public final class TerrainDetailEngine {
    public enum Layers { FULL, BASE, RIDGES, EROSION, DETAIL }
    public record Sample(double baseHeight,double finalHeight,double slope,double curvature,double ridgeMask,double valleyMask,
        double flowX,double flowZ,double accumulation,double erosion,double deposition,double ridge,double weathering,double ledges,
        double warpX,double warpZ,TerrainDetailProfile profile,double dissection) {}
    private final RegionalTopography topography;
    private final GradientNoise warp,ribs,weather;
    private final FractureField fractures;
    private final BiFunction<Integer,Integer,List<TerrainDetailProfile.Weighted>> profiles;
    private final double orientation;
    private final Layers layers;
    private final BoundedCache<Sample> samples=new BoundedCache<>(8192);
    public TerrainDetailEngine(long seed,RegionalTopography topography,BiFunction<Integer,Integer,List<TerrainDetailProfile.Weighted>> profiles,Layers layers) {
        this.topography=topography;this.profiles=profiles;this.layers=layers;
        warp=new GradientNoise(seed^0x574152505445L);ribs=new GradientNoise(seed^0x524942534445L);weather=new GradientNoise(seed^0x574541544845L);
        fractures=new FractureField(seed^0x4652414354555245L);
        orientation=((com.owenbard.backcountry_wilds.core.noise.Hash64.mix(seed)>>>11)*0x1.0p-53)*Math.PI;
    }
    public Sample sampleAt(int x,int z,TerrainSample base,double waterProtection) {
        return samples.get(x,z,k->shape(x,z,base,waterProtection));
    }
    private Sample shape(int x,int z,TerrainSample base,double waterProtection) {
        var influences=profiles.apply(x,z);var p=TerrainDetailProfile.blend(influences);double h=base.preciseElevation();var m=topography.metricsAt(x,z);var d=topography.sampleAt(x,z);
        double wx=warp.sample(x/1100.0+7.3,z/1100.0-11.4)*p.warpStrength(),wz=warp.sample(x/1100.0-9.7,z/1100.0+4.1)*p.warpStrength();
        double steep=smooth((m.slope()-.05)/.4),face=steep*p.ruggedness();
        double valley=d.valley(),ridgeMask=(1-valley)*(.35+.65*m.ridge());
        // Broad glacial floors and measured water envelopes keep their existing geometry.
        double protection=1-Math.clamp(waterProtection,0,1);
        double glacialFloor=1-p.glacialInfluence()*smooth((base.valleyFactor()-.72)/.23)*(1-steep);
        double wetness=d.receivingFlow();
        double incision=(p.erosionDepth()*d.erosionPotential()+p.gullyDepth()*d.gullyPotential())
            *(.05+.95*steep)*glacialFloor*(1-p.rockResistance()*.3)*protection;
        // Incision narrows near ridges. Channels descend along the graph rather than noise contours.
        // H1's weighted range is applied by TerrainEngine; no dominant-family sea-level switch.
        incision=Math.min(incision,Math.max(0,h-2));
        double along=(x+wx)*Math.cos(orientation)+(z+wz)*Math.sin(orientation),across=-(x+wx)*Math.sin(orientation)+(z+wz)*Math.cos(orientation);
        double ridge=0,weathering=0,ledge=0;
        // Sample each fixed spectrum before blending. Blending wavelengths before sampling would
        // create arbitrarily rapid phase changes at province borders far from the world origin.
        for(var influence:influences) {
            var local=influence.profile();double weight=influence.weight();
            var rb=local.band(DetailBand.Purpose.RIDGE);var wb=local.band(DetailBand.Purpose.WEATHERING);var lb=local.band(DetailBand.Purpose.LEDGE);
            double u=along/rb.wavelength(),v=across/(rb.wavelength()*.65);
            // Short, intersecting spurs interrupt long zero-contour loops. Warp at two scales
            // bends their segments slightly without rounding every geological junction.
            double fu=u+.13*weather.fbm(u*2.1+8.7,v*2.1-3.2,2,2,.4);
            double fv=v+.13*weather.fbm(u*2.1-5.1,v*2.1+9.4,2,2,.4);
            double angular=Math.pow(fractures.sample(fu,fv),local.ridgeSharpness());
            double rib=.55*angular+.30*Math.pow(1-Math.abs(ribs.sample(u,v)),local.ridgeSharpness())
                +.15*Math.pow(1-Math.abs(ribs.sample(u*2.37+7.2,v*2.37-4.1)),local.ridgeSharpness());
            ridge+=(rib-.45)*rb.amplitude()*local.ridgeStrength()*weight;
            weathering+=weather.fbm((x+wx)/wb.wavelength()+13.1,(z+wz)/wb.wavelength()-6.9,2,2,.38)*wb.amplitude()*weight;
            double interrupted=weather.fbm((x+wx)/(wb.wavelength()*2.7)+3.4,(z+wz)/(wb.wavelength()*2.7)-17.2,3,2,.42);
            double phase=(topography.regionalHeightAt(x,z)+warp.sample(x/900.0+4.3,z/900.0-8.7)*32+interrupted*lb.wavelength()*.8)/lb.wavelength();
            ledge+=Math.tanh(Math.sin(phase*Math.PI*2)*1.6)*lb.amplitude()*local.cliffStrength()*weight;
        }
        ridge*=face*ridgeMask*protection;weathering*=face*(1-d.channel())*protection;ledge*=face*(1-d.channel())*protection;
        // Break smooth inherited outlines by locally shifting their rock faces. Derivatives
        // keep this aligned with the parent landform; bounded shifts cannot relocate a range.
        double lateralX=weather.fbm((x+wx)/190.0+21.3,(z+wz)/190.0-7.6,3,2.13,.48)*p.warpStrength()*.65;
        double lateralZ=weather.fbm((x+wx)/190.0-14.8,(z+wz)/190.0+16.2,3,2.13,.48)*p.warpStrength()*.65;
        double dissection=-Math.clamp(m.gradientX()*lateralX+m.gradientZ()*lateralZ,-p.gullyDepth()*.45,p.gullyDepth()*.45)
            *face*(1-valley*.8)*glacialFloor*protection;
        double deposit=p.deposition()*p.talusStrength()*Math.min(3,m.valley()*8)*valley*(1-steep)*wetness*protection;
        if(layers==Layers.BASE){incision=deposit=ridge=weathering=ledge=dissection=0;}
        if(layers==Layers.RIDGES){incision=deposit=weathering=ledge=dissection=0;}
        if(layers==Layers.EROSION){ridge=weathering=ledge=dissection=0;}
        if(layers==Layers.DETAIL){incision=deposit=0;}
        // TerrainEngine applies the exact blended elevation bounds; do not impose dominant-province caps here.
        double finalHeight=h-incision+deposit+ridge+weathering+ledge+dissection;
        return new Sample(h,finalHeight,m.slope(),m.curvature(),ridgeMask,valley,d.flowX(),d.flowZ(),d.accumulation(),
            incision,deposit,ridge,weathering,ledge,wx,wz,p,dissection);
    }
    public RegionalTopography topography(){return topography;}
    public Layers layers(){return layers;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
