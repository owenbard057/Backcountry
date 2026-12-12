package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;
import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;

/** Original range recipe. Only H0 fields are read here: reservoir routing may safely call it. */
public final class AdvancedDivideLandform implements TerrainLandform {
    public enum Stage { BASE, MACRO, PRIMARY, VALLEYS, SECONDARY, DRAINAGE, EROSION, MESO, MICRO, FINAL, FULL }
    public record Fields(double regionalElevation,double mountainEnvelope,double primaryRidge,
        double secondaryRidge,double valley,double cirque,double meso,double micro,double height) {}
    private final long seed;
    private final AdvancedTerrainProfile profile;
    private final Stage stage;
    private final boolean moderatedValleys;
    private final SurfaceField mass,primary,secondary,valleys,heads,warpX,warpZ,peaks,regional,micro,horns,basins;
    private final double cos,sin;
    private final FieldContext geometry;
    private final BoundedCache<Fields> columns=new BoundedCache<>(8192);
    public AdvancedDivideLandform(long seed,AdvancedTerrainProfile profile) {
        this(seed,profile,false);
    }
    public AdvancedDivideLandform(long seed,AdvancedTerrainProfile profile,boolean moderatedValleys) {
        this(seed,profile,Stage.valueOf(System.getProperty("backcountry_wilds.advancedLayers","FULL").toUpperCase(java.util.Locale.ROOT)),moderatedValleys);
    }
    public AdvancedDivideLandform(long seed,AdvancedTerrainProfile profile,Stage stage) {
        this(seed,profile,stage,false);
    }
    public AdvancedDivideLandform(long seed,AdvancedTerrainProfile profile,Stage stage,boolean moderatedValleys) {
        this.moderatedValleys=moderatedValleys;this.seed=seed;this.profile=profile;this.stage=stage;
        geometry=new FieldContext(seed,profile.regionalElevation(),1,1,1,0,0,0,0,0,0,0,1,0,0,profile.geologicalResistance(),0,.65,.62);
        double angle=((Hash64.mix(seed^0x414456444956414eL)>>>11)*0x1.0p-53)*Math.PI;
        cos=Math.cos(angle);sin=Math.sin(angle);
        mass=LandformFields.mountainMass(FieldOps.noise(seed,0x4144564d415353L,profile.mountainMassScale()));
        primary=LandformFields.primaryRidge(FieldOps.multiply(FieldOps.noise(seed,0x4144565249444745L,profile.ridgeScale()),FieldOps.constant(2.4)),profile.ridgeSharpness());
        secondary=LandformFields.secondaryRidge(FieldOps.multiply(FieldOps.noise(seed,0x41445653505552L,profile.secondaryRidgeScale()),FieldOps.constant(2.8)),2.5);
        valleys=LandformFields.glacialValley(FieldOps.noise(seed,0x41445656414c4cL,profile.macroScale()*.62),profile.valleyWidth()/profile.macroScale());
        heads=FieldOps.noise(seed,0x41445643495251L,profile.secondaryRidgeScale()*2.3);
        warpX=FieldOps.noise(seed,0x4144565741525058L,profile.domainWarpScale());
        warpZ=FieldOps.noise(seed,0x414456574152505aL,profile.domainWarpScale());
        peaks=LandformFields.peak(seed,profile.ridgeScale()*.18,Math.max(1.5,profile.ridgeSharpness()*.6));
        regional=FieldOps.noise(seed,0x414456454c4556L,profile.macroScale()*1.9);
        micro=FieldOps.noise(seed,0x4144564d494352L,27);
        horns=LandformFields.horn(seed,profile.ridgeScale()*.35,profile.ridgeSharpness()*1.15);
        basins=LandformFields.basin(seed,profile.macroScale()*.45);
    }
    public Fields fieldsAt(int x,int z){return columns.get(x,z,k->compose(x,z));}
    private Fields compose(int x,int z) {
        var c=geometry;
        double wx=x+warpX.sample(x,z,c)*profile.domainWarpStrength();
        double wz=z+warpZ.sample(x,z,c)*profile.domainWarpStrength();
        double along=wx*cos+wz*sin,across=-wx*sin+wz*cos;
        // Anisotropic mountain envelopes provide broad bases; the independent warped ridge
        // network supplies connected crowns and saddles inside those bases.
        double envelope=.22+.78*mass.sample(along*.6,across,c);
        double ridge=primary.sample(along*.55,across,c);
        double tooth=.28+.72*peaks.sample(along,across,c);
        double base=profile.regionalElevation()+22*regional.sample(wx,wz,c);
        double mountain=profile.mountainMassStrength()*profile.weight(LandformFields.LandformType.MOUNTAIN_MASS)*envelope*(.32+.68*Math.pow(ridge,.45));
        double crown=profile.ridgeStrength()*profile.weight(LandformFields.LandformType.PRIMARY_RIDGE)*envelope*ridge
            *(tooth+.22*profile.weight(LandformFields.LandformType.HORN)*horns.sample(along,across,c));
        double valley=valleys.sample(along*.6,across,c);
        // Wide U floors retain low-gradient bottom terrain, while their walls retain the
        // regional massif. Variable width follows an independent headwater field.
        double width=.7+.3*smooth(heads.sample(along,across,c)+.5);
        valley=Math.pow(valley,1/width);
        double cut=profile.valleyStrength()*profile.weight(LandformFields.LandformType.GLACIAL_VALLEY)*valley
            *profile.valleyDepth()/(profile.valleyDepth()+35);
        double h=base;
        if(stage.ordinal()>=Stage.MACRO.ordinal())h+=mountain;
        if(stage.ordinal()>=Stage.PRIMARY.ordinal())h+=crown;
        if(stage.ordinal()>=Stage.VALLEYS.ordinal())h=lerp(h,base+18*envelope,cut*(moderatedValleys?.84:1));
        double branch=secondary.sample(along*.75,across,c);
        double second=branch*envelope*(.3+.7*ridge)*(1-valley);
        double cirque=smooth((heads.sample(along,across,c)+.18)/.42)
            *smooth((ridge-.2)/.45)*smooth((valley-.15)/.55)*envelope;
        double meso=profile.secondaryRidgeStrength()*profile.weight(LandformFields.LandformType.SECONDARY_RIDGE)*(second-.2*envelope)*(1-valley)
            -profile.valleyDepth()*.22*profile.glacialInfluence()*profile.weight(LandformFields.LandformType.CIRQUE)*cirque*(.4+.6*profile.basinStrength());
        // Sheltered side hollows terminate above the main trough, leaving headwalls and
        // hanging shoulders rather than cutting every tributary to the major floor.
        double hanging=smooth((ridge-.14)/.35)*(1-smooth((ridge-.74)/.23))
            *smooth((valley-.1)/.5)*smooth((heads.sample(along*.8,across*1.3,c)+.05)/.36);
        meso-=profile.valleyDepth()*.1*profile.glacialInfluence()*profile.weight(LandformFields.LandformType.CIRQUE)*hanging;
        meso-=profile.valleyDepth()*.15*profile.basinStrength()*profile.weight(LandformFields.LandformType.BASIN)
            *basins.sample(along,across,c)*valley*envelope;
        meso*=Math.min(1,profile.mesoRoughness()/Math.max(1,profile.secondaryRidgeStrength()*.5));
        double tiny=micro.sample(wx,wz,c)*profile.microRoughness()*envelope*(1-valley)*ridge;
        if(stage.ordinal()>=Stage.SECONDARY.ordinal())h+=meso;
        if(stage.ordinal()>=Stage.MICRO.ordinal())h+=tiny;
        // A smooth upper envelope retains summit gradients instead of clipping high crowns
        // into horizontal plateaus. Its value and first derivative meet at 425.
        if(h>425) h=425+70*(-Math.expm1(-(h-425)/70));
        return new Fields(base,envelope,ridge,second,valley,cirque,meso,tiny,Math.max(70,h));
    }
    @Override public Sample sampleAt(int x,int z) {
        var f=fieldsAt(x,z);return new Sample(f.height(),.6,f.mountainEnvelope(),f.valley(),f.micro());
    }
    public AdvancedTerrainProfile profile(){return profile;}
    public Stage stage(){return stage;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
}
