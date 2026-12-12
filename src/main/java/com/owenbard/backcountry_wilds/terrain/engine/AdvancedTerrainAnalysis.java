package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.detail.*;
import com.owenbard.backcountry_wilds.terrain.erosion.AdvancedErosion;
import com.owenbard.backcountry_wilds.terrain.fields.FieldContext;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Stage;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedGeologicalRecipe;
import com.owenbard.backcountry_wilds.terrain.regional.RegionalTerrainCache;
import java.util.*;
import java.util.function.*;

/** Cached geographic analysis and profile-weighted H1 composition, with no downstream callback. */
public final class AdvancedTerrainAnalysis {
    private record Column(TerrainDetailEngine.Sample detail,FieldContext context,double cliffStrength,double bedrock) {}
    private final BedrockLandforms bedrock;
    private final boolean rockLandforms;
    private final long seed;
    private final ProvinceEngine provinces;
    private final RegionalTerrainCache regions;
    private final BiFunction<Integer,Integer,FieldContext> geography;
    private final Map<String,AdvancedGeologicalRecipe> recipes;
    private final Map<String,com.owenbard.backcountry_wilds.terrain.landforms.AdvancedCanyonWallLandform> canyonWalls;
    private final RedCanyonTerrain redCanyon;
    private final Set<String> mesoInBase;
    private final Stage stage;
    private final boolean restoreLowlands;
    private final LowlandRelief lowlands;
    private final MountainFaceRelief faceRelief;
    private final MountainValleyRelief valleyRelief;
    private final boolean brokenValleys;
    private final boolean naturalRelief;
    private final boolean weatheredMountainFaces;
    private final BoundedCache<Column> columns=new BoundedCache<>(8192);
    /** Terrain 18: share of the meso and micro rock relief kept. Full strength printed sharp blades and rough patches. */
    private double reliefScale=1;
    public AdvancedTerrainAnalysis calmRelief(double scale){reliefScale=scale;return this;}
    public AdvancedTerrainAnalysis(long seed,ProvinceEngine provinces,RegionalTerrainCache regions,
        BiFunction<Integer,Integer,FieldContext> geography,Set<String> mesoInBase,RedCanyonTerrain redCanyon,Set<String> customLandforms) {
        this(seed,provinces,regions,geography,mesoInBase,redCanyon,customLandforms,false,false);
    }
    public AdvancedTerrainAnalysis(long seed,ProvinceEngine provinces,RegionalTerrainCache regions,
        BiFunction<Integer,Integer,FieldContext> geography,Set<String> mesoInBase,RedCanyonTerrain redCanyon,Set<String> customLandforms,boolean restoreLowlands) {
        this(seed,provinces,regions,geography,mesoInBase,redCanyon,customLandforms,restoreLowlands,false);
    }
    public AdvancedTerrainAnalysis(long seed,ProvinceEngine provinces,RegionalTerrainCache regions,
        BiFunction<Integer,Integer,FieldContext> geography,Set<String> mesoInBase,RedCanyonTerrain redCanyon,Set<String> customLandforms,boolean restoreLowlands,boolean rockLandforms) {
        this(seed,provinces,regions,geography,mesoInBase,redCanyon,customLandforms,restoreLowlands,rockLandforms,false);
    }
    public AdvancedTerrainAnalysis(long seed,ProvinceEngine provinces,RegionalTerrainCache regions,
        BiFunction<Integer,Integer,FieldContext> geography,Set<String> mesoInBase,RedCanyonTerrain redCanyon,Set<String> customLandforms,boolean restoreLowlands,boolean rockLandforms,boolean brokenValleys) {
        this(seed,provinces,regions,geography,mesoInBase,redCanyon,customLandforms,restoreLowlands,rockLandforms,brokenValleys,false);
    }
    /** naturalRelief (terrain 6): slope-aligned gullies replace thin joint traces and tall stamped shoulders. */
    public AdvancedTerrainAnalysis(long seed,ProvinceEngine provinces,RegionalTerrainCache regions,
        BiFunction<Integer,Integer,FieldContext> geography,Set<String> mesoInBase,RedCanyonTerrain redCanyon,Set<String> customLandforms,boolean restoreLowlands,boolean rockLandforms,boolean brokenValleys,boolean naturalRelief) {
        this(seed,provinces,regions,geography,mesoInBase,redCanyon,customLandforms,restoreLowlands,rockLandforms,brokenValleys,naturalRelief,false);
    }
    public AdvancedTerrainAnalysis(long seed,ProvinceEngine provinces,RegionalTerrainCache regions,
        BiFunction<Integer,Integer,FieldContext> geography,Set<String> mesoInBase,RedCanyonTerrain redCanyon,Set<String> customLandforms,boolean restoreLowlands,boolean rockLandforms,boolean brokenValleys,boolean naturalRelief,boolean weatheredMountainFaces) {
        this.naturalRelief=naturalRelief;
        this.weatheredMountainFaces=weatheredMountainFaces;
        this.brokenValleys=brokenValleys;this.valleyRelief=new MountainValleyRelief(seed);
        this.rockLandforms=rockLandforms;this.bedrock=new BedrockLandforms(seed);
        this.restoreLowlands=restoreLowlands;this.lowlands=new LowlandRelief(seed);this.faceRelief=new MountainFaceRelief(seed);
        this.seed=seed;this.provinces=provinces;this.regions=regions;this.geography=geography;this.mesoInBase=Set.copyOf(mesoInBase);
        stage=Stage.valueOf(System.getProperty("backcountry_wilds.advancedLayers","FULL").toUpperCase(Locale.ROOT));
        var map=new HashMap<String,AdvancedGeologicalRecipe>();
        for(var p:provinces.registeredProvinces())if(p.terrain().advancedProfile().enabled())
            map.put(p.key(),new AdvancedGeologicalRecipe(seed,p.terrain().advancedProfile(),naturalRelief));
        recipes=Map.copyOf(map);
        this.redCanyon=redCanyon;var walls=new HashMap<String,com.owenbard.backcountry_wilds.terrain.landforms.AdvancedCanyonWallLandform>();
        for(var p:provinces.registeredProvinces())if(p.terrain().advancedProfile().enabled()
            &&p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS&&!customLandforms.contains(p.key()))
            walls.put(p.key(),new com.owenbard.backcountry_wilds.terrain.landforms.AdvancedCanyonWallLandform(seed,p.terrain().advancedProfile(),redCanyon));
        canyonWalls=Map.copyOf(walls);
    }
    public TerrainDetailEngine.Sample sampleAt(int x,int z,TerrainSample base,double protection,Supplier<TerrainDetailEngine.Sample> legacy) {
        return columns.get(x,z,k->analyze(x,z,base,protection,legacy)).detail();
    }
    /** Sample the column first; no extra analysis/context object is created for density blocks. */
    public FieldContext contextAt(int x,int z) {
        var column=columns.get(x,z,k->{throw new IllegalStateException("Column context queried before terrain sampling");});
        return column.context();
    }
    public RegionalTerrainCache regions(){return regions;}
    public double cliffStrengthAt(int x,int z) {
        return columns.get(x,z,k->{throw new IllegalStateException("Column queried before terrain sampling");}).cliffStrength();
    }
    public double bedrockExposureAt(int x,int z){return columns.get(x,z,k->{throw new IllegalStateException("Unsampled bedrock column");}).bedrock();}
    private Column analyze(int x,int z,TerrainSample base,double protection,Supplier<TerrainDetailEngine.Sample> legacy) {
        var raw=geography.apply(x,z);var influences=provinces.weightedInfluencesAt(x,z);
        var enabledSum=new com.owenbard.backcountry_wilds.core.StreamSum();
        for(var w:influences)if(w.province().terrain().advancedProfile().enabled())enabledSum.add(w.weight());
        double enabledWeight=enabledSum.sum();
        if(enabledWeight==0) {
            var old=legacy.get();
            var context=new FieldContext(seed,raw.regionalElevation(),raw.mountainEnvelope(),0,0,raw.valley(),0,0,
                old.slope(),old.curvature(),old.flowX(),old.flowZ(),old.accumulation(),old.erosion(),old.deposition(),
                raw.resistance(),raw.exposure(),raw.moisture(),raw.temperature(),old.ridge()+old.ledges(),old.weathering());
            return new Column(old,context,old.profile().cliffStrength(),0);
        }
        var r=regions.sampleAt(x,z);
        double active=0,incision=0,deposition=0,meso=0,micro=0,secondary=raw.secondaryRidge(),cirque=raw.cirque(),canyon=raw.canyon(),cliff=0;
        for(var w:influences) {
            var p=w.province().terrain().advancedProfile();
            if(!p.enabled()){cliff+=w.province().terrain().detailProfile().cliffStrength()*w.weight();continue;}
            active+=w.weight();
            cliff+=p.cliffStrength()*Math.max(p.weight(com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType.CLIFF_BAND),
                p.weight(com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType.ESCARPMENT))*w.weight();
            if(stage.ordinal()>=Stage.EROSION.ordinal()) {
                var erosion=AdvancedErosion.evaluate(base.preciseElevation(),r,p,raw.valley(),protection);
                incision+=erosion.incision()*w.weight();deposition+=erosion.deposition()*w.weight();
            }
            if(stage.ordinal()>=Stage.MESO.ordinal()&&!mesoInBase.contains(w.province().key())) {
                var geological=recipes.get(w.province().key()).sampleAt(x,z,
                    new FieldContext(seed,raw.regionalElevation(),raw.mountainEnvelope(),raw.primaryRidge(),raw.secondaryRidge(),
                        Math.max(raw.valley(),r.valley()),raw.cirque(),raw.canyon(),r.slope(),r.curvature(),r.flowX(),r.flowZ(),r.accumulation(),
                        r.erosionPotential(),r.depositionPotential(),p.geologicalResistance(),raw.exposure(),raw.moisture(),raw.temperature()));
                double wallRelief=0;var wallRecipe=canyonWalls.get(w.province().key());
                if(wallRecipe!=null){var wall=wallRecipe.sampleAt(x,z,redCanyon.sampleAt(x,z));wallRelief=wall.relief();
                    canyon=Math.max(canyon,Math.clamp(wall.incision()/Math.max(1,p.mesoRoughness()*2),0,1)*w.weight());}
                double budget=2*p.mesoRoughness()-Math.min(p.microRoughness(),p.mesoRoughness()*.25);
                meso+=Math.clamp(geological.meso()+wallRelief,-budget,budget)*w.weight()*(1-protection);
                if(stage.ordinal()>=Stage.MICRO.ordinal())micro+=geological.micro()*w.weight()*(1-protection);
                secondary=Math.max(secondary,Math.clamp(Math.abs(geological.secondaryRidge())/Math.max(1,p.mesoRoughness()),0,1)*w.weight());
                cirque=Math.max(cirque,Math.clamp(Math.abs(geological.cirque())/Math.max(1,p.mesoRoughness()),0,1)*w.weight());
                canyon=Math.max(canyon,Math.clamp(Math.abs(geological.canyon())/Math.max(1,p.mesoRoughness()),0,1)*w.weight());
            }
        }
        if(restoreLowlands&&stage.ordinal()>=Stage.MESO.ordinal()) {
            double mix=lowlands.mask(base.preciseElevation(),r.slope(),protection);
            if(mix>0) {
                var inherited=legacy.get();
                double desired=inherited.ridge()+inherited.ledges()+inherited.weathering()+inherited.dissection()
                    +lowlands.sampleAt(x,z,influences,r.accumulation(),r.valley());
                // Restore only the local spectrum; advanced drainage and macro fields stay authoritative.
                meso+=(desired-meso-micro)*mix*active;
            }
            // Visible shallow joints supplement the protected density shell.
            // They modify only suitable faces, after lowland relief is blended.
            for(var w:influences)if(w.province().terrain().advancedProfile().enabled()) {
                var style=w.province().terrain().style();
                meso+=(naturalRelief?.2:1)*w.weight()*faceRelief.sampleAt(x,z,base.preciseElevation(),r.slope(),raw.mountainEnvelope(),raw.exposure(),protection,style);
                if(weatheredMountainFaces)meso+=w.weight()*faceRelief.weatheredFlankAt(x,z,base.preciseElevation(),r.slope(),raw.mountainEnvelope(),protection,style);
            }
        }
        if(brokenValleys&&stage.ordinal()>=Stage.MESO.ordinal())for(var w:influences)
            meso+=w.weight()*valleyRelief.sampleAt(x,z,base.preciseElevation(),r.slope(),raw.mountainEnvelope(),raw.valley(),protection,w.province().terrain().style(),naturalRelief?.25:1);
        double rock=0;
        if(rockLandforms&&stage.ordinal()>=Stage.MESO.ordinal())for(var w:influences) {
            var f=bedrock.sampleAt(x,z,base.preciseElevation(),r.slope(),raw.mountainEnvelope(),protection,w.province().terrain().style());
            // Terrain 6 keeps the exposed rock but lowers the identical raised ellipses that read as stamps.
            meso+=f.relief()*w.weight()*(naturalRelief?.38:1);rock+=f.rock()*w.weight();
        }
        meso*=reliefScale;micro*=reliefScale;
        var weighted=new java.util.ArrayList<TerrainDetailProfile.Weighted>(influences.size());
        for(var w:influences)weighted.add(new TerrainDetailProfile.Weighted(w.province().terrain().detailProfile(),w.weight()));
        var profile=TerrainDetailProfile.blend(weighted);
        double legacyDelta=0,ridge=meso,weather=micro,ledges=0,dissection=0;
        double h=base.preciseElevation()-incision+deposition+meso+micro;
        if(active<.999999) {
            var old=legacy.get();double fallback=1-active;
            legacyDelta=(old.finalHeight()-old.baseHeight())*fallback;
            ridge+=old.ridge()*fallback;weather+=old.weathering()*fallback;ledges=old.ledges()*fallback;dissection=old.dissection()*fallback;
            incision+=old.erosion()*fallback;deposition+=old.deposition()*fallback;
        }
        h+=legacyDelta;
        var context=new FieldContext(seed,raw.regionalElevation(),raw.mountainEnvelope(),raw.primaryRidge(),secondary,
            Math.max(raw.valley(),r.valley()),cirque,canyon,r.slope(),r.curvature(),r.flowX(),r.flowZ(),r.accumulation(),
            incision,deposition,raw.resistance(),Math.clamp(raw.exposure()+r.ridge()*.25,0,1),raw.moisture(),raw.temperature(),
            raw.meso()+meso,raw.micro()+micro);
        var detail=new TerrainDetailEngine.Sample(base.preciseElevation(),h,r.slope(),r.curvature(),r.ridge(),r.valley(),
            r.flowX(),r.flowZ(),r.accumulation(),incision,deposition,ridge,weather,ledges,0,0,profile,dissection);
        return new Column(detail,context,cliff,rock);
    }
}
