package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import java.util.Objects;

/** Independent, bounded additive detail over the caller's native geographic surface. */
public final class AdvancedGeologicalRecipe {
    /** Named diagnostic parts are already included in meso; total is the actual H1 addition. */
    public record Contributions(double meso,double micro,double secondaryRidge,double cirque,double canyon) {
        public double total(){return meso+micro;}
    }
    private static final Contributions ZERO=new Contributions(0,0,0,0,0);
    private final AdvancedTerrainProfile profile;
    private final SurfaceField mass,dome,volcanic,plateau,escarpment,terrace,mesa,butte,secondary,cirque,canyon,tributary,ravine,gully,valley,basin,floodplain,fracture,micro,warpX,warpZ;
    private final double microAmplitude;

    private final double wormScale;
    public AdvancedGeologicalRecipe(long seed,AdvancedTerrainProfile profile){this(seed,profile,false);}
    /** naturalRelief (terrain 6): isotropic abs(noise) ravines/gullies draw smooth worm lines; slope-aligned
     * GullyErosion replaces most of them. Canyons, tributaries and valleys keep their role. */
    public AdvancedGeologicalRecipe(long seed,AdvancedTerrainProfile profile,boolean naturalRelief) {
        wormScale=naturalRelief?.2:1;
        this.profile=Objects.requireNonNull(profile,"profile");
        // Each graph keeps its own declared wavelength. No phase interpolation between profiles.
        mass=LandformFields.mountainMass(seed,profile.mountainMassScale());
        dome=LandformFields.dome(seed,profile.mountainMassScale()*.55);
        volcanic=LandformFields.volcanicMass(seed,profile.mountainMassScale()*.65);
        plateau=LandformFields.plateau(seed,profile.mountainMassScale()*.65);
        escarpment=LandformFields.escarpment(seed,profile.ridgeScale()*.75);
        terrace=LandformFields.terrace(seed,profile.secondaryRidgeScale()*1.6);
        mesa=LandformFields.mesa(seed,profile.secondaryRidgeScale()*2);
        butte=LandformFields.butte(seed,profile.secondaryRidgeScale());
        secondary=LandformFields.secondaryRidge(seed,profile.secondaryRidgeScale(),Math.max(1,profile.ridgeSharpness()*.7));
        cirque=LandformFields.cirque(seed,profile.valleyWidth()*2.4);
        canyon=LandformFields.canyon(seed,profile.secondaryRidgeScale()*2,profile.valleyWidth()*.35);
        tributary=LandformFields.tributaryCanyon(seed,profile.secondaryRidgeScale(),profile.valleyWidth()*.18);
        ravine=LandformFields.ravine(seed,profile.secondaryRidgeScale()*.7,profile.valleyWidth()*.12);
        gully=LandformFields.gully(seed,profile.secondaryRidgeScale()*.4,profile.valleyWidth()*.06);
        valley=LandformFields.valley(seed,profile.ridgeScale(),profile.valleyWidth());
        basin=LandformFields.basin(seed,profile.ridgeScale());
        floodplain=LandformFields.floodplain(seed,profile.ridgeScale(),profile.valleyWidth()*1.2);
        fracture=FieldOps.noise(seed,0x47454f46524143L,Math.max(24,profile.secondaryRidgeScale()*.35));
        micro=FieldOps.noise(seed,0x47454f4d494352L,Math.max(8,profile.secondaryRidgeScale()*.12));
        warpX=FieldOps.noise(seed,0x47454f57415258L,profile.domainWarpScale());
        warpZ=FieldOps.noise(seed,0x47454f5741525aL,profile.domainWarpScale());
        microAmplitude=Math.min(profile.microRoughness(),profile.mesoRoughness()*.25);
    }
    private static double unit(double value){return Math.clamp(value,0,1);}
    private static double smooth(double value){value=unit(value);return value*value*(3-2*value);}
    private double weight(LandformType type){return profile.weight(type);}

    /** Column-level evaluation: caller supplies cached upstream context and geographic protection masks. */
    public Contributions sampleAt(double x,double z,FieldContext context) {
        Objects.requireNonNull(context,"context");
        if(!profile.enabled()||profile.mesoRoughness()==0)return ZERO;
        double warp=profile.domainWarpStrength()*.35;
        double sx=x+warpX.sample(x,z,context)*warp,sz=z+warpZ.sample(x,z,context)*warp;
        // All fixed graphs are sampled before combining values. No per-block graph/context construction.
        double massValue=mass.sample(sx,sz,context),domeValue=dome.sample(sx,sz,context);
        double volcanicValue=volcanic.sample(sx,sz,context),floodplainValue=floodplain.sample(sx,sz,context);
        double plateauValue=plateau.sample(sx,sz,context),escarpmentValue=escarpment.sample(sx,sz,context);
        double terraceValue=terrace.sample(sx,sz,context),mesaValue=mesa.sample(sx,sz,context),butteValue=butte.sample(sx,sz,context);
        double ridgeValue=secondary.sample(sx,sz,context),cirqueValue=cirque.sample(sx,sz,context);
        double canyonValue=canyon.sample(sx,sz,context),tributaryValue=tributary.sample(sx,sz,context);
        double ravineValue=ravine.sample(sx,sz,context),gullyValue=gully.sample(sx,sz,context);
        double valleyValue=valley.sample(sx,sz,context),basinValue=basin.sample(sx,sz,context);
        double fractureValue=fracture.sample(sx,sz,context),microValue=micro.sample(sx,sz,context);
        double envelope=unit(context.mountainEnvelope()),resistance=unit(context.resistance())*(.35+.65*profile.geologicalResistance());
        double floor=1-.85*unit(context.valley())*unit(context.deposition());
        double face=smooth((context.slope()-profile.cliffThreshold()*.35)/.8)*unit(context.exposure());
        double flow=smooth(Math.log1p(Math.max(0,context.accumulation()))/Math.log(97));
        double shoulders=(.45*weight(LandformType.DOME)*(domeValue-.45)+.20*weight(LandformType.MOUNTAIN_MASS)*(massValue-.5)*envelope
            +.15*weight(LandformType.VOLCANIC_MASS)*(volcanicValue-.45)*envelope)*floor;
        double shelves=(.35*weight(LandformType.PLATEAU)*(plateauValue-.5)
            +.45*weight(LandformType.ESCARPMENT)*(escarpmentValue-.1)*profile.cliffStrength()
            +.25*weight(LandformType.TERRACE)*(terraceValue-.5)
            +.22*weight(LandformType.MESA)*(mesaValue-.3)+.18*weight(LandformType.BUTTE)*(butteValue-.2))*(.3+.7*resistance)*floor;
        double fractures=fractureValue*face*resistance*profile.cliffStrength()*.42
            *(weight(LandformType.CLIFF_BAND)+.35*weight(LandformType.DOME)+.2*weight(LandformType.MOUNTAIN_MASS)+.35*weight(LandformType.ESCARPMENT));
        double ridge=ridgeValue*.55*(weight(LandformType.SECONDARY_RIDGE)+.30*weight(LandformType.PRIMARY_RIDGE)+.15*weight(LandformType.PEAK))
            *unit(profile.secondaryRidgeStrength()/26)*floor;
        double cirqueCut=-cirqueValue*.55*weight(LandformType.CIRQUE)*profile.glacialInfluence()*floor;
        double drainageCut=-((.8*canyonValue*weight(LandformType.CANYON)+.75*tributaryValue*weight(LandformType.TRIBUTARY_CANYON))*profile.valleyStrength()
            +.65*wormScale*ravineValue*weight(LandformType.RAVINE)+.65*wormScale*gullyValue*weight(LandformType.GULLY)+.22*valleyValue*weight(LandformType.VALLEY))
            *flow*profile.drainageDensity()*profile.fluvialInfluence()*(.35+.65*profile.erosionStrength());
        double lowland=.12*(basinValue-.4)*weight(LandformType.BASIN)*profile.basinStrength()*(1-.7*face);
        lowland+=.20*floodplainValue*weight(LandformType.FLOODPLAIN)*profile.fluvialInfluence()*(.25+.75*unit(context.deposition()));
        double roughness=profile.mesoRoughness();
        double meso=(shoulders+shelves+fractures+ridge+cirqueCut+drainageCut+lowland)*roughness;
        double limit=2*roughness-microAmplitude;
        double scale=Math.abs(meso)>limit?limit/Math.abs(meso):1;
        meso*=scale;
        double microDetail=Math.clamp(microValue,-1,1)*microAmplitude*(.15+.85*face)*floor;
        return new Contributions(meso,microDetail,ridge*roughness*scale,cirqueCut*roughness*scale,drainageCut*roughness*scale);
    }
}
