package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.WorldgenRevisions;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.province.engine.ProvinceInfluence;
import com.owenbard.backcountry_wilds.terrain.ElevationRange;
import com.owenbard.backcountry_wilds.terrain.TerrainProfile;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.landforms.MajorRangeLandform;
import com.owenbard.backcountry_wilds.terrain.landforms.RegionalDemLandforms;
import com.owenbard.backcountry_wilds.terrain.landforms.SpringShelves;
import java.util.List;
import java.util.Objects;
import com.owenbard.backcountry_wilds.terrain.detail.*;
import java.util.Map;
import java.util.Optional;

/** Layered, world-seeded massifs, U-shaped valleys, irregular domes and glacial basins. */
public final class TerrainEngine {
    private static final double CONTINENTAL_GATE_LOW = 0.32, CONTINENTAL_GATE_HIGH = 0.68;
    private static final long PURPOSE_CONTINENTAL=101L, PURPOSE_RIDGE=102L, PURPOSE_VALLEY=103L, PURPOSE_DETAIL=104L;
	private final long seed;
	private final ProvinceEngine provinceEngine;
	private final TerrainEngineSettings settings;

	private final GradientNoise continentalNoise;
	private final GradientNoise ridgeNoise;
	private final GradientNoise valleyNoise;
	private final GradientNoise coastWarp;
	private final GradientNoise detailNoise;
    private final RedCanyonTerrain redCanyon;
    /** Terrain 29 temperate and cold seas (null before terrain 29 or layout 13). */
    private final TemperateSeas seas;
    private final com.owenbard.backcountry_wilds.core.BoundedCache<TemperateSeas.Sample> seaColumns=new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);
    public TemperateSeas.Sample seaAt(int x,int z){return seas==null?TemperateSeas.Sample.NONE:seaColumns.get(x,z,k->seas.at(x,z));}
    private TerrainSample withSea(int x,int z,TerrainSample s) {
        if(seas==null)return s;
        var sea=seaAt(x,z);if(!sea.present())return s;
        double h=seas.shape(x,z,sea,s.preciseElevation());
        if(h==s.preciseElevation())return s;
        return new TerrainSample((int)Math.round(h),s.continental(),s.mountainFactor(),s.valleyFactor(),s.detail(),s.primaryProvince(),s.secondaryProvince(),s.primaryInfluence(),h);
    }
    private final NorthernTerrain northern;
    private final DivideTerrain divide;
    private final int terrainRevision;
    private final com.owenbard.backcountry_wilds.terrain.landforms.AlpineBasins alpineBasins;
    private final com.owenbard.backcountry_wilds.core.BoundedCache<TerrainSample> alpineColumns=new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);
    private final Map<String,TerrainLandform> landforms;
    private final boolean nativeLandformsPresent;
    private final TropicalIslandLandform tropical;
    private final TerrainDetailEngine detailEngine;
    private final Map<String,com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform> advancedDivideProfiles;
    private final AdvancedTerrainAnalysis advancedAnalysis;
    private final DivideTerrain legacyDivideMacro;
    private final RegionalTopography advancedTopography;
    private final com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion gullies;
    private final SpringShelves springShelves;
    private final Optional<MajorRangeLandform> majorRanges;
    private final RegionalDemLandforms regionalDem;

	public TerrainEngine(long seed, ProvinceEngine provinceEngine, TerrainEngineSettings settings) {
        this(seed,provinceEngine,settings,0,Map.of());
    }
    public TerrainEngine(long seed,ProvinceEngine provinceEngine,TerrainEngineSettings settings,int terrainRevision,Map<String,TerrainLandform> landforms) {
        this(seed,provinceEngine,settings,terrainRevision,landforms,false);
    }
    public TerrainEngine(long seed,ProvinceEngine provinceEngine,TerrainEngineSettings settings,int terrainRevision,Map<String,TerrainLandform> landforms,boolean compactBasins) {
		this.seed = seed;
		this.provinceEngine = Objects.requireNonNull(provinceEngine, "provinceEngine");
		this.settings = Objects.requireNonNull(settings, "settings");
        if(terrainRevision<0||terrainRevision>WorldgenRevisions.TERRAIN)throw new IllegalArgumentException("Unsupported terrain revision");
        this.terrainRevision=terrainRevision;
        var boundLandforms=new java.util.HashMap<>(landforms);
        for(var province:provinceEngine.registeredProvinces()) {
            if(terrainRevision>=10&&province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE) {
                if(!boundLandforms.containsKey(province.key()))
                    boundLandforms.put(province.key(),terrainRevision>=15
                        ?new com.owenbard.backcountry_wilds.terrain.landforms.MajorRangeLandform(seed,provinceEngine,terrainRevision>=16,terrainRevision>=18,terrainRevision>=19).wide(terrainRevision>=20).rotation(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.TRUE_SCALE_PLACES).natural(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.NATURAL_RANGES).squaretop(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.ALPINE_COVER).abrupt(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.ABRUPT_RANGES)
                        :new com.owenbard.backcountry_wilds.terrain.landforms.SummitRangeLandform(seed,provinceEngine,
                        terrainRevision>=11,terrainRevision>=13,terrainRevision>=14));
                continue;
            }
            var factory=province.terrain().landformFactory();
            if(factory!=null&&!boundLandforms.containsKey(province.key())){
                var provider=factory.create(seed,provinceEngine);
                if(terrainRevision>=2&&province.terrain().advancedProfile().enabled()&&provider instanceof TropicalIslandLandform){
                    provider=new TropicalIslandLandform(seed,provinceEngine,province.terrain().advancedProfile(),terrainRevision>=6,terrainRevision>=10,terrainRevision>=11);
                    ((TropicalIslandLandform)provider).naturalVolcanoes(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.ALPINE_COVER);
                }
                if(terrainRevision>=6&&provider instanceof com.owenbard.backcountry_wilds.terrain.landforms.MeadowPlainsLandform)
                    provider=new com.owenbard.backcountry_wilds.terrain.landforms.MeadowPlainsLandform(seed,true).lakes(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.ALPINE_COVER,provinceEngine);
                if(terrainRevision>=7&&provider instanceof com.owenbard.backcountry_wilds.terrain.landforms.CascadeLandform)
                    provider=new com.owenbard.backcountry_wilds.terrain.landforms.CascadeLandform(seed,province.terrain().advancedProfile(),true,terrainRevision>=9);
                if(terrainRevision>=8&&provider instanceof com.owenbard.backcountry_wilds.terrain.landforms.AppalachianHighlandsLandform)
                    provider=new com.owenbard.backcountry_wilds.terrain.landforms.AppalachianHighlandsLandform(seed,true);
                boundLandforms.put(province.key(),provider);
            }
        }
        this.landforms=Map.copyOf(boundLandforms);
        majorRanges=this.landforms.values().stream().filter(MajorRangeLandform.class::isInstance)
            .map(MajorRangeLandform.class::cast).findFirst();
        nativeLandformsPresent=provinceEngine.registeredProvinces().stream().anyMatch(p->!this.landforms.containsKey(p.key()));
        tropical=boundLandforms.values().stream().filter(p->p instanceof TropicalIslandLandform).map(p->(TropicalIslandLandform)p).findFirst().orElse(null);

		this.continentalNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_CONTINENTAL));
		this.ridgeNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_RIDGE));
		this.valleyNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_VALLEY));
		this.coastWarp = new GradientNoise(Hash64.mix(seed ^ 0x434f41535457L));
		this.detailNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_DETAIL));
        this.redCanyon=terrainRevision>=17
            ?new RedCanyonTerrain(seed,(x,z)->provinceEngine.influenceAt(x,z,TerrainStyle.SANDSTONE_PLATEAUS),terrainRevision>=WorldgenRevisions.REGIONAL_TOPOGRAPHY)
            :new RedCanyonTerrain(seed);
        this.seas=terrainRevision>=WorldgenRevisions.LAKE_PLACES&&provinceEngine.layoutRevision()>=13?new TemperateSeas(seed,provinceEngine):null;
        this.redCanyon.calmCuts(terrainRevision>=19).quietSlots(terrainRevision>=WorldgenRevisions.ABRUPT_RANGES).rotatePlaces(terrainRevision>=WorldgenRevisions.TRUE_SCALE_PLACES).saltFlats(terrainRevision>=WorldgenRevisions.LAKE_PLACES);
        this.northern=new NorthernTerrain(provinceEngine,terrainRevision>=4,terrainRevision>=7).irregularShores(terrainRevision>=WorldgenRevisions.LAKE_PLACES);
        regionalDem=terrainRevision>=WorldgenRevisions.REGIONAL_TOPOGRAPHY
            ?new RegionalDemLandforms(seed,provinceEngine,this::sampleUncached,this::nativeDemProtection,landforms.keySet(),terrainRevision>=WorldgenRevisions.TRUE_SCALE_PLACES)
                .lakePlaces(terrainRevision>=WorldgenRevisions.LAKE_PLACES,(x,z)->nativeNorthernLakeLevelAt(x,z)>=0):null;
        var divideRecipes=new java.util.HashMap<String,com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform>();
        if(terrainRevision>=2)for(var p:provinceEngine.registeredProvinces())
            if(p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE
                &&p.terrain().advancedProfile().enabled()&&!this.landforms.containsKey(p.key()))
                divideRecipes.put(p.key(),new com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform(seed,p.terrain().advancedProfile(),terrainRevision>=5));
        advancedDivideProfiles=Map.copyOf(divideRecipes);
        legacyDivideMacro=divideRecipes.isEmpty()?null:new DivideTerrain(provinceEngine,compactBasins);
        this.divide=new DivideTerrain(provinceEngine,compactBasins,divideRecipes.isEmpty()?null:this::advancedDivideMacroAt);
        this.alpineBasins=terrainRevision>=5?new com.owenbard.backcountry_wilds.terrain.landforms.AlpineBasins(seed,provinceEngine,this::rawBaseSampleAt,(x,z)->nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)>=.999?Math.max(divide.sampleAt(x,z).lakeLevel(),divide.sampleAt(x,z).streamLevel()):-1):null;
        this.detailEngine=terrainRevision==0?null:new TerrainDetailEngine(seed,
            new RegionalTopography(seed,this::baseDrainageHeightAt),
            (x,z)->provinceEngine.weightedInfluencesAt(x,z).stream().map(p->new TerrainDetailProfile.Weighted(p.province().terrain().detailProfile(),p.weight())).toList(),
            TerrainDetailEngine.Layers.valueOf(System.getProperty("backcountry_wilds.terrainLayers","FULL").toUpperCase(java.util.Locale.ROOT)));
        gullies=terrainRevision>=6?new com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion(seed,terrainRevision>=19):null;
        advancedTopography=terrainRevision>=2&&provinceEngine.registeredProvinces().stream().anyMatch(p->p.terrain().advancedProfile().enabled())
            ?new RegionalTopography(seed,this::baseDrainageHeightAt,true):null;
        advancedAnalysis=terrainRevision>=2?new AdvancedTerrainAnalysis(seed,provinceEngine,
            new com.owenbard.backcountry_wilds.terrain.regional.RegionalTerrainCache(seed,advancedTopography==null?detailEngine.topography():advancedTopography),
            this::rawAdvancedContextAt,java.util.stream.Stream.concat(advancedDivideProfiles.keySet().stream(),this.landforms.entrySet().stream().filter(e->e.getValue() instanceof com.owenbard.backcountry_wilds.terrain.landforms.HierarchicalLandform).map(java.util.Map.Entry::getKey)).collect(java.util.stream.Collectors.toSet()),redCanyon,this.landforms.keySet(),terrainRevision>=3,terrainRevision>=4,terrainRevision>=5,terrainRevision>=6,terrainRevision>=9).calmRelief(terrainRevision>=18?.5:1):null;
        // Terrain 14 removes the spring ledges; saves made with 12 and 13 keep them.
        springShelves=terrainRevision>=12&&terrainRevision<14?new SpringShelves(seed,(x,z)->(int)Math.round(preGullyHeightAt(x,z)),
            this::rawBaseSampleAt,(x,z)->tropical!=null&&tropical.geographyAt(x,z).volcanic()>.08):null;
	}

	/**
	 * Convenience factory that shares its seed with an existing {@link ProvinceEngine}, so both
	 * engines agree on the same world.
	 */
	public static TerrainEngine fromProvinceEngine(ProvinceEngine provinceEngine) {
		return new TerrainEngine(provinceEngine.seed(), provinceEngine, TerrainEngineSettings.alphaDefaults());
	}

	public static TerrainEngine fromProvinceEngine(ProvinceEngine provinceEngine, TerrainEngineSettings settings) {
		return new TerrainEngine(provinceEngine.seed(), provinceEngine, settings);
	}

	public long seed() {
		return seed;
	}

	/** The province engine this terrain engine places its provinces with -- shared so downstream engines (Climate, Hydrology, Vegetation) can build on the exact same placement rather than constructing their own. */
	public ProvinceEngine provinceEngine() {
		return provinceEngine;
	}

	public TerrainEngineSettings settings() {
		return settings;
	}

	/** The terrain height at a world column. Shorthand for {@code sampleAt(x, z).elevation()}. */
	public int elevationAt(int blockX, int blockZ) {
		return heights.get(blockX, blockZ);
	}
    /**
     * Shared by every worker: lake floods and chunk workers read the same columns again and again.
     * 4096 tiles of 32x32 columns is at most 8 MB per world (16384 ran test JVMs with many worlds out of heap).
     */
    private final com.owenbard.backcountry_wilds.core.ColumnHeights heights=
        new com.owenbard.backcountry_wilds.core.ColumnHeights(4096,(x,z)->sampleAt(x,z).elevation());

    private final com.owenbard.backcountry_wilds.core.BoundedCache<TerrainSample> cache = new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);
    private final com.owenbard.backcountry_wilds.core.BoundedCache<TerrainSample> finalCache = new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);

    public TerrainSample sampleAt(int x, int z) {
        if(detailEngine==null)return baseSampleAt(x,z);
        return finalCache.get(x,z,k->finalSampleUncached(x,z));
    }
    private TerrainSample finalSampleUncached(int x,int z) {
        {
            var base=baseSampleAt(x,z);var fields=detailFieldsAt(x,z);double low=0,high=0;
            for(var p:provinceEngine.weightedInfluencesAt(x,z)) {
                var provider=this.landforms.get(p.province().key());
                int sea=p.province().terrain().elevationRange().seaLevel();
                low+=(provider==null?sea+2:provider.minimumHeight(sea))*p.weight();
                high+=ceilingOf(p.province())*p.weight();
            }
            if(seas!=null&&seaAt(x,z).present())low=Math.min(low,16);
            double h=Math.clamp(fields.finalHeight(),low,high);
            if(gullies!=null)h=Math.clamp(h+gullyOffsetAt(x,z),low,high);
            var shelf=springShelfAt(x,z);
            if(shelf.blend()>0)h=Math.clamp(h+(shelf.height()-h)*shelf.blend(),low,high);
            if(terrainRevision>=WorldgenRevisions.LAKE_PLACES) {
                // Terrain 29: a salt flat is dead level; detail and gullies stay off its crust.
                var salt=redCanyon.saltAt(x,z);
                if(salt.present())h+=(salt.height()-h)*salt.weight()*(1-salt.peak());
                // Range detail is added after the base sea shape, so the sea shapes the final height
                // again (lowering only): a range falls to the sea instead of standing in it as a wall.
                if(seas!=null){var sea=seaAt(x,z);if(sea.present())h=Math.max(low,Math.min(h,seas.shape(x,z,sea,h)));}
            }
            return new TerrainSample((int)Math.round(h),base.continental(),base.mountainFactor(),Math.max(base.valleyFactor(),fields.valleyMask()*.65),
                base.detail(),base.primaryProvince(),base.secondaryProvince(),base.primaryInfluence(),h);
        }
    }
    /** Terrain 15 lets Divide super peaks rise into the taller world; other provinces keep their tuning. */
    private double ceilingOf(com.owenbard.backcountry_wilds.province.ProvinceDefinition province) {
        if(terrainRevision>=15&&province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)return 1900;
        // Terrain 17 desert ranges (Spring Mountains, La Sal and others) rise above the old plateau ceiling.
        if(terrainRevision>=17&&province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS)
            return Math.max(640,province.terrain().elevationRange().absoluteTerrainMax());
        return province.terrain().elevationRange().absoluteTerrainMax();
    }
    /** Terrain 15 branching ranges, when this world has them. */
    public Optional<MajorRangeLandform> majorRanges() {
        return majorRanges;
    }
    public SpringShelves.Sample springShelfAt(int x,int z) {
        return springShelves==null?SpringShelves.Sample.NONE:springShelves.sampleAt(x,z);
    }
    // ---- Terrain 6: slope-aligned gullies ------------------------------------------------
    private final com.owenbard.backcountry_wilds.core.BoundedCache<double[]> preGully=new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);
    /** Final height before gullies, clamped exactly as sampleAt clamps it. */
    private double preGullyHeightAt(int x,int z){
        return preGully.get(x,z,k->{
            var fields=detailFieldsAt(x,z);double low=0,high=0;
            for(var p:provinceEngine.weightedInfluencesAt(x,z)) {
                var provider=this.landforms.get(p.province().key());
                int sea=p.province().terrain().elevationRange().seaLevel();
                low+=(provider==null?sea+2:provider.minimumHeight(sea))*p.weight();
                high+=ceilingOf(p.province())*p.weight();
            }
            if(seas!=null&&seaAt(x,z).present())low=Math.min(low,16);
            return new double[]{Math.clamp(fields.finalHeight(),low,high)};
        })[0];
    }
    private static final com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion.Result NO_GULLY=new com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion.Result(0,0);
    private final com.owenbard.backcountry_wilds.core.BoundedCache<com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion.Result> gullyResults=new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);
    private double gullyOffsetAt(int x,int z){return gullyAt(x,z).offset();}
    /** 0..1, how much a column lies on a gully floor; surfaces use it for scree chutes. Zero before terrain 6. */
    public double gullinessAt(int x,int z){return gullies==null?0:gullyAt(x,z).gullyness();}
    private com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion.Result gullyAt(int x,int z){return gullyResults.get(x,z,k->computeGully(x,z));}
    private com.owenbard.backcountry_wilds.terrain.erosion.GullyErosion.Result computeGully(int x,int z){
        double gx=(preGullyHeightAt(x+4,z)-preGullyHeightAt(x-4,z))/8,gz=(preGullyHeightAt(x,z+4)-preGullyHeightAt(x,z-4))/8;
        if(Math.hypot(gx,gz)<.035)return NO_GULLY;
        double depth=0;
        for(var p:provinceEngine.weightedInfluencesAt(x,z))depth+=p.province().terrain().detailProfile().gullyDepth()*p.weight();
        // Regional variation: some slopes are deeply dissected, others smoother.
        depth=Math.clamp(depth*.55+3,3,18)*(.85+.45*detailNoise.sample(x/1300.0-31.7,z/1300.0+12.9));
        // Lakes, sea floors, lava basins and stream beds keep their hydrology-owned shapes.
        double protection=waterProtectionAt(x,z);
        if(protection>=1)return NO_GULLY;
        return gullies.sample(x,z,gx,gz,depth*(1-protection));
    }
    private final com.owenbard.backcountry_wilds.core.BoundedCache<RegionalDemLandforms.Sample> demColumns
        = new com.owenbard.backcountry_wilds.core.BoundedCache<>(8192);

    public RegionalDemLandforms.Sample regionalDemAt(int x,int z) {
        if(regionalDem==null)return RegionalDemLandforms.Sample.NONE;
        return demColumns.get(x,z,k->regionalDem.sampleAt(x,z,sampleUncached(x,z).preciseElevation(),
            provinceEngine.weightedInfluencesAt(x,z)));
    }

    private TerrainSample withRegionalDem(int x,int z,TerrainSample original) {
        if(regionalDem==null)return original;
        var dem=demColumns.get(x,z,k->regionalDem.sampleAt(x,z,original.preciseElevation(),
            provinceEngine.weightedInfluencesAt(x,z)));
        if(dem==RegionalDemLandforms.Sample.NONE)return original;
        double height=original.preciseElevation()+dem.offset();
        return new TerrainSample((int)Math.round(height),original.continental(),original.mountainFactor(),
            Math.max(original.valleyFactor(),dem.valley()),original.detail(),original.primaryProvince(),
            original.secondaryProvince(),original.primaryInfluence(),height);
    }

    private double nativeDemProtection(TerrainStyle style,int x,int z) {
        return switch(style) {
            case NORTHERN_FOREST -> {
                var sample=northern.sampleAt(x,z);
                yield sample.lakeLevel()>=0?1:sample.shore();
            }
            case TROPICAL_ARCHIPELAGO -> {
                if(tropical==null)yield 1;
                var geography=tropical.geographyAt(x,z);
                yield geography.smallCay()?1:Math.max(geography.crater()>0.01?1:0,clamp01(geography.volcanic()*2));
            }
            case ANCIENT_RAINFOREST -> {
                var coast=rainforest().coastAt(x,z);
                yield Math.max(coast.stack(),Math.max(coast.tidePool(),coast.beach()));
            }
            default -> 0;
        };
    }

    private TerrainSample rawBaseSampleAt(int x,int z) {
        return cache.get(x,z,k->withSea(x,z,withApron(x,z,withRegionalDem(x,z,sampleUncached(x,z)))));
    }
    /**
     * Terrain 20: ground near a Divide range rises toward it across the province border, so the
     * range builds up out of foothills. Divide columns already carry the range's own pedestal;
     * low coasts and sea floors stay where they are.
     */
    private TerrainSample withApron(int x,int z,TerrainSample s) {
        if(terrainRevision<20)return s;
        var ranges=majorRanges();if(ranges.isEmpty())return s;
        double outside=1-provinceEngine.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE);
        if(outside<=0)return s;
        double h=s.preciseElevation();
        if(h<=66)return s;
        double apron=ranges.get().apronAt(x,z);if(apron<=0)return s;
        // Terrain 23 carries a range's full relief across the border, so it eases in over a wider
        // shore band: a range meeting the sea falls to it instead of standing on a cliff.
        double shore=terrainRevision>=WorldgenRevisions.NATURAL_RANGES?Math.clamp((h-66)/70,0,1):Math.clamp((h-66)/24,0,1);
        double lift=apron*outside*shore*(1-tropicalInfluenceAt(x,z));
        if(lift<=0)return s;
        h+=lift;
        return new TerrainSample((int)Math.round(h),s.continental(),s.mountainFactor(),s.valleyFactor(),s.detail(),s.primaryProvince(),s.secondaryProvince(),s.primaryInfluence(),h);
    }
    public TerrainSample baseSampleAt(int x,int z){
        if(alpineBasins==null)return rawBaseSampleAt(x,z);
        return alpineColumns.get(x,z,k->{var a=rawBaseSampleAt(x,z);var b=alpineBasins.sampleAt(x,z,a.preciseElevation());
            return new TerrainSample((int)Math.round(b.height()),a.continental(),a.mountainFactor(),Math.max(a.valleyFactor(),b.hollow()*.75),a.detail(),a.primaryProvince(),a.secondaryProvince(),a.primaryInfluence(),b.height());});
    }
    public com.owenbard.backcountry_wilds.terrain.landforms.AlpineBasins alpineBasins(){return alpineBasins;}
    public int alpineLakePlaneAt(int x,int z){return alpineBasins==null?-1:alpineBasins.sampleAt(x,z,rawBaseSampleAt(x,z).preciseElevation()).plane();}
    public int terrainRevision(){return terrainRevision;}
    public com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Fields advancedDivideFieldsAt(int x,int z) {
        if(advancedDivideProfiles.isEmpty())throw new IllegalStateException("No advanced Divide recipe in this world");
        double base=0,envelope=0,ridge=0,secondary=0,valley=0,cirque=0,meso=0,micro=0,height=0,sum=0;
        for(var w:provinceEngine.weightedInfluencesAt(x,z)) {
            if(w.province().terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE
                ||landforms.containsKey(w.province().key()))continue;
            var recipe=advancedDivideProfiles.get(w.province().key());
            if(recipe==null) {
                var old=legacyDivideMacro.macroSampleAt(x,z);double k=w.weight();sum+=k;
                base+=old.height()*k;envelope+=old.relief()*k;valley+=old.valley()*k;height+=old.height()*k;continue;
            }
            var f=recipe.fieldsAt(x,z);double k=w.weight();sum+=k;base+=f.regionalElevation()*k;envelope+=f.mountainEnvelope()*k;
            ridge+=f.primaryRidge()*k;secondary+=f.secondaryRidge()*k;valley+=f.valley()*k;cirque+=f.cirque()*k;
            meso+=f.meso()*k;micro+=f.micro()*k;height+=f.height()*k;
        }
        if(sum==0) {
            var old=legacyDivideMacro.macroSampleAt(x,z);
            return new com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Fields(old.height(),old.relief(),0,0,old.valley(),0,0,0,old.height());
        }
        return new com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Fields(base/sum,envelope/sum,ridge/sum,
            secondary/sum,valley/sum,cirque/sum,meso/sum,micro/sum,height/sum);
    }
    private TerrainLandform.Sample advancedDivideMacroAt(int x,int z) {
        var f=advancedDivideFieldsAt(x,z);return new TerrainLandform.Sample(f.height(),.6,f.mountainEnvelope(),f.valley(),f.micro());
    }
    public com.owenbard.backcountry_wilds.terrain.fields.FieldContext advancedContextAt(int x,int z) {
        if(advancedAnalysis==null)throw new IllegalStateException("Legacy terrain has no advanced column context");
        detailFieldsAt(x,z);return advancedAnalysis.contextAt(x,z);
    }
    public com.owenbard.backcountry_wilds.terrain.regional.RegionalTerrainCache.Stats regionalStats() {
        if(advancedAnalysis==null)throw new IllegalStateException("Legacy terrain has no regional pages");
        return advancedAnalysis.regions().stats();
    }
    public double bedrockExposureAt(int x,int z) {
        if(terrainRevision<4)return 0;detailFieldsAt(x,z);return advancedAnalysis.bedrockExposureAt(x,z);
    }
    public double advancedCliffStrengthAt(int x,int z) {
        if(advancedAnalysis==null)throw new IllegalStateException("Legacy terrain has no advanced cliff response");
        detailFieldsAt(x,z);return advancedAnalysis.cliffStrengthAt(x,z);
    }
    private com.owenbard.backcountry_wilds.terrain.fields.FieldContext rawAdvancedContextAt(int x,int z) {
        double elevation=0,envelope=0,ridge=0,secondary=0,valley=0,cirque=0,meso=0,micro=0,resistance=0,moisture=0,temperature=0;
        for(var w:provinceEngine.weightedInfluencesAt(x,z)) {
            double k=w.weight();var p=w.province();var recipe=advancedDivideProfiles.get(p.key());
            if(landforms.get(p.key()) instanceof com.owenbard.backcountry_wilds.terrain.landforms.HierarchicalLandform hierarchy){
                var f=hierarchy.shapeAt(x,z);elevation+=f.regional()*k;envelope+=f.mountain()*k;ridge+=f.primary()*k;secondary+=f.secondary()*k;valley+=f.valley()*k;cirque+=f.cirque()*k;meso+=f.meso()*k;micro+=f.micro()*k;
            }else if(recipe!=null) {
                var f=recipe.fieldsAt(x,z);elevation+=f.regionalElevation()*k;envelope+=f.mountainEnvelope()*k;ridge+=f.primaryRidge()*k;
                secondary+=f.secondaryRidge()*k;valley+=f.valley()*k;cirque+=f.cirque()*k;meso+=f.meso()*k;micro+=f.micro()*k;
            }else {
                // Each contributor supplies its own metadata. Reweighting the already
                // blended base sample would fold active neighbours into it twice.
                var nativeField=nativeContextSampleAt(x,z,p.terrain(),p.key());
                elevation+=nativeField.height()*k;envelope+=nativeField.relief()*k;valley+=nativeField.valley()*k;
            }
            resistance+=(p.terrain().advancedProfile().enabled()?p.terrain().advancedProfile().geologicalResistance():p.terrain().detailProfile().rockResistance())*k;
            moisture+=p.climate().moisture()*k;temperature+=p.climate().temperature()*k;
        }
        if(regionalDem!=null) {
            var dem=regionalDemAt(x,z);
            elevation+=dem.offset();
            valley=Math.max(valley,dem.valley());
        }
        return new com.owenbard.backcountry_wilds.terrain.fields.FieldContext(seed,elevation,envelope,ridge,secondary,valley,cirque,0,
            0,0,0,0,1,0,0,resistance,Math.clamp(envelope*(1-valley),0,1),moisture,temperature,meso,micro);
    }
    private TerrainLandform.Sample nativeContextSampleAt(int x,int z,TerrainProfile profile,String id) {
        var custom=landforms.get(id);if(custom!=null)return custom.sampleAt(x,z);
        if(profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE) {
            var d=(legacyDivideMacro==null?divide:legacyDivideMacro).macroSampleAt(x,z);
            return new TerrainLandform.Sample(d.height(),.6,d.relief(),d.valley(),0);
        }
        if(profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS) {
            var r=redCanyon.sampleAt(x,z);return new TerrainLandform.Sample(r.height(),r.continental(),r.relief(),r.valley(),r.detail());
        }
        if(profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST) {
            var n=northern.sampleAt(x,z);return new TerrainLandform.Sample(n.height(),.5,n.relief(),n.valley(),0);
        }
        // The original generic massif recipe, sampled without another province's weight.
        // This is context-only: the frozen legacy surface path keeps its exact arithmetic.
        double wx=x+180*valleyNoise.sample(x/2100.0+17.3,z/2100.0-6.7);
        double wz=z+180*detailNoise.sample(x/2100.0-9.1,z/2100.0+21.7);
        double continental=stretchContinentalGate(normalize01(continentalNoise.fbm(wx/settings.continentalWavelength()+19.37,wz/settings.continentalWavelength()-7.91,3,2,.5)));
        double ridge=ridgeNoise.fbm(wx/settings.ridgeWavelength()+31.2,wz/settings.ridgeWavelength()-11.4,2,2,.35);
        double mountain=clamp01(smoothstep(clamp01((ridge+.42)/.84))*smoothstep(clamp01(continental*1.65))*settings.mountainScale());
        double distance=Math.abs(valleyNoise.sample(wx/settings.valleyWavelength()+23.1,wz/settings.valleyWavelength()-13.7));
        double character=continentalNoise.sample(wx/2300.0-5.2,wz/2300.0+14.8);
        double width=.025+.13*smoothstep(clamp01((character+.1)/.55));
        double major=1-smoothstep(clamp01((distance-width)/(.09+width*.6)));
        double tributary=(1-smoothstep(clamp01((Math.abs(valleyNoise.sample(wx/710.0-17.8,wz/710.0+6.3))-.012)/.075)))*smoothstep(clamp01((mountain-.25)/.5))*.48;
        double shapedMajor=valleyFlank(profile,wx,wz,distance,width,major);
        double valley=Math.max(shapedMajor,tributary);
        double detail=detailNoise.fbm(x/settings.detailWavelength()+5.7,z/settings.detailWavelength()-8.3,4,2,.5);
        double ribs=ridgeNoise.fbm(wx/145.0-12.4,wz/145.0+3.7,3,2,.45),ledges=detailNoise.sample(x/24.0+7.1,z/24.0-19.6),dome=domeAt(x,z);
        var range=profile.elevationRange();double foothill=range.seaLevel()+settings.foothillOffset()*.55+continental*55;
        double peak=lerp(range.typicalMajorPeakMin(),range.exceptionalPeakMax()-12,continental);
        double massif=lerp(foothill,peak,Math.pow(mountain,1.45+character*.5));
        double floor=range.seaLevel()+9+continental*90+28*smoothstep(clamp01((character-.05)/.55))*continental;
        double height=lerp(massif,floor,clamp01(valley*(profile.valleyScale()+.22)*settings.valleyScale()*settings.maxValleyCarve()/70)*valleyCutScale(profile));
        height+=dome*(35+85*mountain)*(1-.85*valley)*clamp01((range.absoluteTerrainMax()-height)/130);
        height-=basinAt(x,z)*58*smoothstep(clamp01((height-200)/130));
        double relief=profile.roughness()*settings.roughnessScale();
        height+=relief*(ribs*31+detail*settings.maxDetailAmplitude()*4.2+ledges*8)*(1-.7*valley)*(1-.28*dome);
        double wall=smoothstep(clamp01((shapedMajor-.15)/.35))*(1-smoothstep(clamp01((shapedMajor-.965)/.03)))*smoothstep(clamp01((massif-floor-25)/100));
        if(wall>0)height+=wall*relief*(ribs*100+valleyNoise.fbm(wx/170.0+9.1,wz/170.0-15.6,3,2,.45)*86);
        height+=ridgeNoise.sample(wx/92.0+2.1,wz/92.0-8.6)*16*smoothstep(clamp01((character-.18)/.35))*smoothstep(clamp01((mountain-.6)/.3))*(1-valley);
        height=graniteCrownHeight(height,dome,profile);
        return new TerrainLandform.Sample(clamp(height,range.seaLevel()+2,range.absoluteTerrainMax()),continental,mountain,valley,detail);
    }
    private double valleyCutScale(TerrainProfile profile) {
        return terrainRevision>=5&&profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS?.86:1;
    }
    private double valleyFlank(TerrainProfile profile,double x,double z,double distance,double width,double original) {
        if(terrainRevision<9||profile.style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS
            ||distance<=width)return original;
        double edge=(distance-width)/(.09+width*.6);
        if(edge>=1.95)return 0;
        double weather=smoothstep(clamp01((detailNoise.sample(x/305.0+8.3,z/305.0-11.9)+.42)/.84));
        double lower=1-smoothstep(clamp01(edge/(1.17+weather*.24)));
        double shoulder=1-smoothstep(clamp01((edge-.47)/(1.08+weather*.36)));
        return lerp(lower,shoulder,.18+.22*weather);
    }
    private double graniteCrownHeight(double height,double dome,com.owenbard.backcountry_wilds.terrain.TerrainProfile profile){
        return terrainRevision>=2&&profile.advancedProfile().enabled()
            &&profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS
            ?com.owenbard.backcountry_wilds.terrain.landforms.AdvancedGraniteLandform.shapeHeight(height,dome,profile.advancedProfile()):height;
    }
    public RegionalTopography topography(){if(detailEngine==null)throw new IllegalStateException("Legacy terrain has no regional detail graph");return advancedTopography==null?detailEngine.topography():advancedTopography;}
    public TerrainDetailEngine.Sample detailFieldsAt(int x,int z) {
        if(detailEngine==null)throw new IllegalStateException("Legacy terrain has no detail fields");
        if(advancedAnalysis!=null)return advancedAnalysis.sampleAt(x,z,baseSampleAt(x,z),waterProtectionAt(x,z),
            ()->detailEngine.sampleAt(x,z,baseSampleAt(x,z),waterProtectionAt(x,z)));
        return detailEngine.sampleAt(x,z,baseSampleAt(x,z),waterProtectionAt(x,z));
    }
    public double waterProtectionAt(int x,int z) {
        double protection=0,north=nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST);
        if(seas!=null&&seaAt(x,z).present()) {
            double h=rawBaseSampleAt(x,z).preciseElevation();
            protection=1-smoothstep(clamp01((h-64)/14));
        }
        if(regionalDem!=null&&regionalDemAt(x,z).marine()) {
            double h=rawBaseSampleAt(x,z).preciseElevation();
            protection=1-smoothstep(clamp01((h-64)/14));
        }
        if(!landforms.isEmpty())for(var p:provinceEngine.weightedInfluencesAt(x,z)) {
            var provider=landforms.get(p.province().key());if(provider==null)continue;
            int plane=provider.waterPlaneAt(x,z);if(plane<0)continue;
            double h=provider.sampleAt(x,z).height();
            protection=Math.max(protection,p.weight()*(1-smoothstep(clamp01((h-plane)/35))));
        }
        double ocean=tropicalInfluenceAt(x,z);
        if(ocean>0) {
            var g=tropical.geographyAt(x,z);
            // Preserve the accepted lava basin and inner wall through the final
            // detail pass; fractional protection could open an unfilled dry shelf.
            protection=Math.max(protection,ocean*(g.crater()>.1?1:g.crater()));
            if(terrainRevision>=2&&g.smallCay())protection=Math.max(protection,ocean);
        }
        if(north>0){var n=northern.sampleAt(x,z);protection=Math.max(protection,north*Math.max(n.lakeLevel()>=0?1:0,n.shore()));}
        double divideWeight=nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE);
        if(divideWeight>0) {
            var d=divide.sampleAt(x,z);double t=Math.clamp(d.basin()/.2,0,1);
            protection=Math.max(protection,divideWeight*Math.max(t*t*(3-2*t),d.lakeLevel()>=0||d.streamLevel()>=0?1:0));
        }
        if(alpineBasins!=null)protection=Math.max(protection,alpineBasins.sampleAt(x,z,rawBaseSampleAt(x,z).preciseElevation()).protection());
        return protection;
    }
    private double baseDrainageHeightAt(int x,int z) {
        double h=baseSampleAt(x,z).preciseElevation();int plane=northernLakeLevelAt(x,z);
        plane=Math.max(plane,providerWaterPlaneAt(x,z,h));
        plane=Math.max(plane,alpineLakePlaneAt(x,z));
        if(nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)>=.999) {
            var d=divide.sampleAt(x,z);plane=Math.max(plane,Math.max(d.lakeLevel(),d.streamLevel()));
        }
        return plane<0?h:Math.max(h,plane+1);
    }

    private TerrainSample sampleUncached(int x, int z) {
        List<ProvinceInfluence> influences = provinceEngine.weightedInfluencesAt(x, z);
        if(influences.size()==1&&landforms.containsKey(influences.getFirst().province().key())) {
            var p=influences.getFirst().province();var s=landforms.get(p.key()).sampleAt(x,z);
            return new TerrainSample((int)Math.round(s.height()),s.continental(),s.relief(),s.valley(),s.detail(),p,p,1,s.height());
        }
        if(influences.size()==1&&influences.getFirst().province().terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE) {
            var d=divide.sampleAt(x,z);var p=influences.getFirst().province();
            return new TerrainSample((int)Math.round(d.height()),.6,d.relief(),d.valley(),0,p,p,1,d.height());
        }
        if(influences.size()==1&&influences.getFirst().province().terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS) {
            var red=redCanyon.sampleAt(x,z);var p=influences.getFirst().province();
            return new TerrainSample((int)Math.round(red.height()),red.continental(),red.relief(),red.valley(),red.detail(),p,p,1,red.height());
        }
        if(influences.size()==1&&influences.getFirst().province().terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST) {
            var n=northern.sampleAt(x,z);var p=influences.getFirst().province();
            return new TerrainSample((int)Math.round(n.height()),.5,n.relief(),n.valley(),0,p,p,1,n.height());
        }
        // Offset and domain-warp the fields: integer noise origins must not make every seed alike.
        double wx = x + 180 * valleyNoise.sample(x / 2100.0 + 17.3, z / 2100.0 - 6.7);
        double wz = z + 180 * detailNoise.sample(x / 2100.0 - 9.1, z / 2100.0 + 21.7);
        double continental = stretchContinentalGate(normalize01(continentalNoise.fbm(
            wx / settings.continentalWavelength() + 19.37, wz / settings.continentalWavelength() - 7.91, 3, 2, .5)));
        double ridge = ridgeNoise.fbm(wx / settings.ridgeWavelength() + 31.2, wz / settings.ridgeWavelength() - 11.4, 2, 2, .35);
        double mountain = smoothstep(clamp01((ridge + .42) / .84)) * smoothstep(clamp01(continental * 1.65));
        mountain = clamp01(mountain * settings.mountainScale());
        double distance = Math.abs(valleyNoise.sample(wx / settings.valleyWavelength() + 23.1, wz / settings.valleyWavelength() - 13.7));
        // Preserve the existing drainage corridors, but vary their cross section at range scale.
        // Broad floors fully remove the residual massif incline; narrow sections remain gorges.
        double character = continentalNoise.sample(wx/2300.0-5.2,wz/2300.0+14.8);
        double width = .025 + .13 * smoothstep(clamp01((character+.1)/.55));
        double majorValley = 1-smoothstep(clamp01((distance-width)/(.09+width*.6)));
        double tributaryDistance = Math.abs(valleyNoise.sample(wx/710.0-17.8,wz/710.0+6.3));
        double tributary = (1-smoothstep(clamp01((tributaryDistance-.012)/.075)))
            *smoothstep(clamp01((mountain-.25)/.5))*.48;
        double valley = Math.max(majorValley,tributary);
        double detail = detailNoise.fbm(x / settings.detailWavelength() + 5.7, z / settings.detailWavelength() - 8.3, 4, 2, .5);
        // Broad ribs, weathered ledges and small ground undulations interrupt contour rings.
        // The valley floor keeps low relief, while exposed massifs retain fracture-scale detail.
        double ribs = ridgeNoise.fbm(wx / 145.0 - 12.4, wz / 145.0 + 3.7, 3, 2, .45);
        double ledges = detailNoise.sample(x / 24.0 + 7.1, z / 24.0 - 19.6);
        double dome = domeAt(x, z);
        double elevation = 0,customWeight=0,customContinental=0,customRelief=0,customValley=0,customDetail=0;
        for (ProvinceInfluence influence : influences) {
            var profile = influence.province().terrain();
            var custom=landforms.get(influence.province().key());
            if(custom!=null){var s=custom.sampleAt(x,z);double w=influence.weight();elevation+=s.height()*w;
                customWeight+=w;customContinental+=s.continental()*w;customRelief+=s.relief()*w;customValley+=s.valley()*w;customDetail+=s.detail()*w;continue;}
            if(profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE) {
                elevation+=divide.sampleAt(x,z).height()*influence.weight();continue;
            }
            if(profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS) {
                elevation+=redCanyon.sampleAt(x,z).height()*influence.weight();continue;
            }
            if(profile.style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST) {
                elevation+=northern.sampleAt(x,z).height()*influence.weight();continue;
            }
            var range = profile.elevationRange();
            double shapedMajor=valleyFlank(profile,wx,wz,distance,width,majorValley);
            double shapedValley=Math.max(shapedMajor,tributary);
            double foothill = range.seaLevel() + settings.foothillOffset() * .55 + continental * 55;
            double peak = lerp(range.typicalMajorPeakMin(), range.exceptionalPeakMax() - 12, continental);
            // Regional character changes broad shoulders into steeper faces without replacing
            // the continental/massif layout or making every summit sharp.
            double massif = lerp(foothill, peak, Math.pow(mountain, 1.45+character*.5));
            double floor = range.seaLevel() + 9 + continental * 90
                + 28*smoothstep(clamp01((character-.05)/.55))*continental;
            double h = lerp(massif, floor, clamp01(shapedValley * (profile.valleyScale()+.22) * settings.valleyScale() * settings.maxValleyCarve() / 70)*valleyCutScale(profile));
            h += dome * (35 + 85 * mountain) * (1 - .85 * shapedValley) * clamp01((range.absoluteTerrainMax() - h) / 130);
            // Glacial scouring creates sheltered upland bowls. Hydrology decides if they hold water.
            h -= basinAt(x, z) * 58 * smoothstep(clamp01((h - 200) / 130));
            double relief = profile.roughness() * settings.roughnessScale();
            h += relief * (ribs * 31 + detail * settings.maxDetailAmplitude() * 4.2 + ledges * 8)
                * (1 - .7 * shapedValley) * (1 - .28 * dome);
            // Lower glacial walls were nearly smooth because the floor's damping also
            // suppressed their rock relief. Restore weathered ribs and broken shoulders
            // there, fading completely before reaching the gentle valley floor.
            double wall=smoothstep(clamp01((shapedMajor-.15)/.35))
                *(1-smoothstep(clamp01((shapedMajor-.965)/.03)))
                *smoothstep(clamp01((massif-floor-25)/100));
            if(wall>0) {
                double fractures=valleyNoise.fbm(wx/170.0+9.1,wz/170.0-15.6,3,2,.45);
                h += wall*relief*(ribs*100+fractures*86);
            }
            // Occasional fractured high ridges; ordinary mountains keep their quieter forms.
            h += ridgeNoise.sample(wx/92.0+2.1,wz/92.0-8.6)*16
                *smoothstep(clamp01((character-.18)/.35))
                *smoothstep(clamp01((mountain-.6)/.3))*(1-shapedValley);
            h=graniteCrownHeight(h,dome,profile);
            elevation += clamp(h, range.seaLevel() + 2, range.absoluteTerrainMax()) * influence.weight();
        }
        double nativeWeight=Math.max(1e-12,1-customWeight);
        double redWeight=nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS)/nativeWeight;
        if(redWeight>0) {
            var red=redCanyon.sampleAt(x,z);continental=lerp(continental,red.continental(),redWeight);
            mountain=lerp(mountain,red.relief(),redWeight);valley=lerp(valley,red.valley(),redWeight);detail=lerp(detail,red.detail(),redWeight);
        }
        double northernWeight=nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST)/nativeWeight;
        if(northernWeight>0) {
            var n=northern.sampleAt(x,z);continental=lerp(continental,.5,northernWeight);
            mountain=lerp(mountain,n.relief(),northernWeight);valley=lerp(valley,n.valley(),northernWeight);detail*=1-northernWeight;
        }
        double divideWeight=nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)/nativeWeight;
        if(divideWeight>0) {
            var d=divide.sampleAt(x,z);continental=lerp(continental,.6,divideWeight);
            mountain=lerp(mountain,d.relief(),divideWeight);valley=lerp(valley,d.valley(),divideWeight);detail*=1-divideWeight;
        }
        if(customWeight>0) {
            continental=continental*(1-customWeight)+customContinental;mountain=mountain*(1-customWeight)+customRelief;
            valley=valley*(1-customWeight)+customValley;detail=detail*(1-customWeight)+customDetail;
        }
        if(terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.COASTLINES)elevation=coastline(x,z,influences,elevation);
        return new TerrainSample((int)Math.round(elevation), continental, mountain, valley, detail,
            influences.getFirst().province(), influences.size() > 1 ? influences.get(1).province() : influences.getFirst().province(), influences.getFirst().weight(), elevation);
    }
    /**
     * Terrain 25: where the open sea of the archipelago meets another province, the blend of the
     * two heights drew the shore along the province border as one smooth arc for kilometres.
     * A shore-zone relief of large bays, headlands and small points (plus a few offshore
     * islets) breaks that arc. It fades to nothing away from sea level and inside either province.
     */
    private double coastline(int x,int z,List<ProvinceInfluence> influences,double elevation) {
        double sea=0;
        for(var i:influences)if(landforms.get(i.province().key()) instanceof TropicalIslandLandform)sea+=i.weight();
        if(sea<=0||sea>=1)return elevation;
        double zone=Math.min(1,sea*(1-sea)*8)*(1-smoothstep(clamp01((Math.abs(elevation-64)-45)/35)));
        if(zone<=0)return elevation;
        double qx=x+coastWarp.sample(x/700.0+3.7,z/700.0-9.2)*260,qz=z+coastWarp.sample(x/700.0-12.4,z/700.0+5.5)*260;
        double bays=coastWarp.fbm(qx/1700.0+41.2,qz/1700.0-7.7,2,2,.5)*72;
        double heads=coastWarp.fbm(qx/420.0-5.3,qz/420.0+18.1,2,2,.5)*28;
        double points=coastWarp.sample(qx/95.0+9.9,qz/95.0-3.1)*7;
        // Headlands rise less than bays sink, so the shore zone gains no line of coastal hills.
        double shift=bays+heads+points;
        return elevation+(shift>0?shift*.6:shift)*zone;
    }
    /** Absolute influence of original landforms, excluding custom replacements and their descriptors. */
    public double nativeInfluenceAt(int x,int z,com.owenbard.backcountry_wilds.terrain.TerrainStyle style) {
        if(!nativeLandformsPresent)return 0;
        if(landforms.isEmpty())return provinceEngine.influenceAt(x,z,style);
        var sum=new com.owenbard.backcountry_wilds.core.StreamSum();
        for(var p:provinceEngine.weightedInfluencesAt(x,z))if(p.province().terrain().style()==style&&!landforms.containsKey(p.province().key()))sum.add(p.weight());
        return sum.sum();
    }
    public RedCanyonTerrain redCanyon(){return redCanyon;}
    /** Terrain 21+: the real places outside the mountains and Red Canyon Country. */
    public java.util.Optional<RegionalDemLandforms> regionalPlaces(){return java.util.Optional.ofNullable(regionalDem);}
    public TropicalIslandLandform tropical(){if(tropical==null)throw new IllegalStateException("No tropical provider in this world");return tropical;}
    public boolean hasTropicalProvider(){return tropical!=null;}
    public double tropicalInfluenceAt(int x,int z){return tropical==null?0:provinceEngine.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO);}
    /** Only a definition-bound provider can authorize a reservoir; native basins stay unchanged. */
    private int providerWaterPlaneAt(int x,int z,double height) {
        if(seas!=null&&height<64&&seaAt(x,z).sea())return 64;
        if(landforms.isEmpty())return -1;
        if(regionalDem!=null&&height<64&&regionalDemAt(x,z).marine())return 64;
        int plane=-1;
        for(var p:provinceEngine.weightedInfluencesAt(x,z)) {
            var provider=landforms.get(p.province().key());if(provider==null)continue;
            int candidate=provider.waterPlaneAt(x,z);
            if(candidate>=0&&height<candidate)plane=Math.max(plane,candidate);
        }
        return plane;
    }
    public int oceanPlaneAt(int x,int z){return providerWaterPlaneAt(x,z,elevationAt(x,z));}
    public int lavaPlaneAt(int x,int z) {
        if(tropicalInfluenceAt(x,z)<.999)return -1;
        int plane=tropical.lavaPlaneAt(x,z);return plane>elevationAt(x,z)?plane:-1;
    }
    public com.owenbard.backcountry_wilds.terrain.landforms.AncientRainforestLandform rainforest(){return (com.owenbard.backcountry_wilds.terrain.landforms.AncientRainforestLandform)landforms.get("backcountry_wilds:ancient_rainforest");}
    public NorthernTerrain northern(){return northern;}
    public DivideTerrain divide(){return divide;}
    public int divideLakeLevelAt(int x,int z) {
        if(nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)<.999)return -1;
        return divide.sampleAt(x,z).lakeLevel();
    }
    public int northernLakeLevelAt(int x,int z) {
        if(terrainRevision>=WorldgenRevisions.LAKE_PLACES&&regionalDem!=null) {
            // Terrain 29: a lake district place's own water, read as a northern lake.
            // Low ground in the raised shore band joins the lake instead of leaving a pit beside it.
            var dem=regionalDemAt(x,z);if(dem.lakeOpen()||dem.lakeLevel()>=0&&dem.lakeWeight()>.5)return dem.lakeLevel();
        }
        return nativeNorthernLakeLevelAt(x,z);
    }
    private int nativeNorthernLakeLevelAt(int x,int z) {
        if(nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST)<.999)return -1;
        return northern.sampleAt(x,z).lakeLevel();
    }
    /** Drainage sees lake surfaces instead of submerged bedrock; no hydrology dependency. */
    public double drainageHeightAt(int x,int z) {
        double height=sampleAt(x,z).preciseElevation();int plane=northernLakeLevelAt(x,z);
        plane=Math.max(plane,providerWaterPlaneAt(x,z,height));
        plane=Math.max(plane,alpineLakePlaneAt(x,z));
        if(nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)>=.999) {
            var d=divide.sampleAt(x,z);plane=Math.max(plane,Math.max(d.lakeLevel(),d.streamLevel()));
        }
        return plane<0?height:Math.max(height,plane+1.0);
    }
    public RedCanyonTerrain.Opening openingAt(int x,int z) {
        return nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS)>.98
            ?redCanyon.openingAt(x,z):RedCanyonTerrain.NO_OPENING;
    }

    /** Dedicated, irregular elliptical granite masses; compact support keeps cell edges smooth. */
    public double domeAt(int x, int z) {
        double best = 0;
        double warpedX = x + 48 * detailNoise.sample(x / 190.0 + 1.3, z / 190.0 - 11.8);
        double warpedZ = z + 48 * ridgeNoise.sample(x / 190.0 - 9.7, z / 190.0 + 4.2);
        int cx = Math.floorDiv(x, 960), cz = Math.floorDiv(z, 960);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long hash = Hash64.mix(seed ^ ((long)(cx + dx) * 0x9E3779B97F4A7C15L) ^ ((long)(cz + dz) * 0xC2B2AE3D27D4EB4FL));
            double px = (cx + dx) * 960.0 + 180 + ((hash >>> 8) & 511);
            double pz = (cz + dz) * 960.0 + 180 + ((hash >>> 20) & 511);
            double angle = ((hash >>> 40) & 255) * Math.PI / 128;
            int form=(int)(hash&7);
            double rx=(160+((hash>>>32)&127))*(form==4?1.65:form==5?1.35:1);
            double rz=(110+((hash>>>48)&127))*(form==5?1.4:1);
            double u = ((warpedX - px) * Math.cos(angle) + (warpedZ - pz) * Math.sin(angle)) / rx;
            double v = (-(warpedX - px) * Math.sin(angle) + (warpedZ - pz) * Math.cos(angle)) / rz;
            double r2 = u*u + v*v;
            double exponent=form==6?3:form==5?(terrainRevision>=6?2.2:1.25):2;
            if (r2 < 1) {
                double value=Math.pow(1 - r2, exponent) * (.8 + .2 * detailNoise.sample(x / 180.0, z / 180.0));
                // Terrain 6: a smooth maximum. A hard max printed knife-edged creases where two domes met,
                // and the 1.25 exponent drew a cliff along an exact ellipse.
                if(terrainRevision>=6){double k=.18,h=Math.max(k-Math.abs(best-value),0)/k;best=Math.max(best,value)+h*h*k*.25;}
                else best = Math.max(best, value);
            }
        }
        return best;
    }

    public double slopeAt(int x, int z) {
        double dx = (sampleAt(x + 4, z).preciseElevation() - sampleAt(x - 4, z).preciseElevation()) / 8.0;
        double dz = (sampleAt(x, z + 4).preciseElevation() - sampleAt(x, z - 4).preciseElevation()) / 8.0;
        return Math.hypot(dx, dz);
    }

    private double basinAt(int x, int z) {
        double warpedX=x+24*detailNoise.sample(x/115.0+7.3,z/115.0-4.1);
        double warpedZ=z+24*ridgeNoise.sample(x/115.0-2.7,z/115.0+9.6);
        int cx = Math.floorDiv(x, 640), cz = Math.floorDiv(z, 640);
        double sum = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long h = Hash64.mix(seed ^ 0x424153494eL ^ ((long)(cx + dx) << 32) ^ (cz + dz));
            double px = (cx + dx) * 640.0 + 128 + ((h >>> 8) & 383);
            double pz = (cz + dz) * 640.0 + 128 + ((h >>> 24) & 383);
            double u = (warpedX - px) / (72 + ((h >>> 40) & 31));
            double v = (warpedZ - pz) / (84 + ((h >>> 48) & 31));
            double r2 = u*u + v*v;
            if (r2 < 1) sum += Math.pow(1-r2, 3);
            // Rare subsidiary cirques reuse the same scouring field and contained lake fill.
            // Their offset, rotation and asymmetric warp make secluded tarns rather than ponds
            // stamped onto a grid. Low country receives no scouring (height gate above).
            if((h&3)==0) {
                double tx=(cx+dx)*640.0+420+((h>>>16)&127);
                double tz=(cz+dz)*640.0+80+((h>>>32)&255);
                double angle=((h>>>52)&63)*Math.PI/32,cos=Math.cos(angle),sin=Math.sin(angle);
                double a=(warpedX-tx)*cos+(warpedZ-tz)*sin;
                double b=-(warpedX-tx)*sin+(warpedZ-tz)*cos;
                double radius=a*a/Math.pow(38+((h>>>40)&31),2)+b*b/Math.pow(27+((h>>>46)&31),2);
                if(radius<1)sum+=Math.pow(1-radius,2)*.75;
            }
        }
        return sum;
    }

	private static double normalize01(double signedNoise) {
		return clamp01((signedNoise + 1.0) / 2.0);
	}

	private static double stretchContinentalGate(double value) {
		return clamp01((value - CONTINENTAL_GATE_LOW) / (CONTINENTAL_GATE_HIGH - CONTINENTAL_GATE_LOW));
	}

	private static double clamp01(double value) {
		return clamp(value, 0.0, 1.0);
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private static double smoothstep(double t) {
		return t * t * (3.0 - 2.0 * t);
	}

	private static double lerp(double a, double b, double t) {
		return a + t * (b - a);
	}
}
