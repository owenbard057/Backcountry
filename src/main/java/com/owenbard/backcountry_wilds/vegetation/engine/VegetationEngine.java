package com.owenbard.backcountry_wilds.vegetation.engine;

import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

import com.owenbard.backcountry_wilds.climate.ClimateBand;
import com.owenbard.backcountry_wilds.climate.engine.ClimateEngine;
import com.owenbard.backcountry_wilds.climate.engine.ClimateSample;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine;
import com.owenbard.backcountry_wilds.hydrology.engine.HydrologySample;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.province.engine.ProvinceInfluence;
import com.owenbard.backcountry_wilds.terrain.ElevationRange;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import com.owenbard.backcountry_wilds.vegetation.VegetationProfile;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Continuous elevation ecology on shared terrain, climate and drainage fields.
 * Biome labels remain useful for spawning/debugging; canopy and species composition blend
 * independently of those labels, with sheltered treeline clusters and small alpine pockets.
 */
public final class VegetationEngine {
	private static final int REGIONAL_OCTAVES = 3;
	private static final double LACUNARITY = 2.0;
	private static final double PERSISTENCE = 0.5;

	private static final long PURPOSE_CANOPY_PATCH = 401L;
	private static final long PURPOSE_TREE_CLUSTER = 402L;
	private static final long PURPOSE_UNDERSTORY_PATCH = 403L;
	private static final long PURPOSE_UNDERSTORY_OUTLIER = 404L;
	private static final long PURPOSE_MEADOW_GATE = 405L;
	private static final long PURPOSE_WILDFLOWER = 406L;

	private static final long MIX_PATCH_X = 0xFF51AFD7ED558CCDL;
	private static final long MIX_PATCH_Z = 0xC4CEB9FE1A85EC53L;
	private static final long MIX_SPECIES = 0x2545F4914F6CDD1DL;

	private static final WildflowerSpecies[] WILDFLOWER_POOL = Arrays.stream(WildflowerSpecies.values())
		.filter(species -> species != WildflowerSpecies.NONE)
		.toArray(WildflowerSpecies[]::new);

	private final long seed;
	private final HydrologyEngine hydrologyEngine;
	private final ClimateEngine climateEngine;
	private final TerrainEngine terrainEngine;
	private final ProvinceEngine provinceEngine;
	private final VegetationEngineSettings settings;
    private final AlpineEcology alpine;
    private final ProvinceEcology ecology;
    public ProvinceEcology ecology(){return ecology;}
    private final WildflowerCommunityField wildflowers;
    public WildflowerCommunityField.Sample wildflowersAt(int x,int z){return wildflowers.sampleAt(x,z);}

	private final GradientNoise canopyPatchNoise;
	private final GradientNoise treeClusterNoise;
	private final GradientNoise understoryPatchNoise;
	private final GradientNoise understoryOutlierNoise;
	private final GradientNoise meadowGateNoise;

	public VegetationEngine(
		long seed,
		HydrologyEngine hydrologyEngine,
		ClimateEngine climateEngine,
		TerrainEngine terrainEngine,
		ProvinceEngine provinceEngine,
		VegetationEngineSettings settings
	) {
		this.seed = seed;
		this.hydrologyEngine = Objects.requireNonNull(hydrologyEngine, "hydrologyEngine");
		this.climateEngine = Objects.requireNonNull(climateEngine, "climateEngine");
		this.terrainEngine = Objects.requireNonNull(terrainEngine, "terrainEngine");
        this.ecology=new ProvinceEcology(provinceEngine,hydrologyEngine.environmentRevision()>=6);
        this.alpine = new AlpineEcology(terrainEngine,ecology,hydrologyEngine.environmentRevision()>=7);
        this.wildflowers=new WildflowerCommunityField(seed);
		this.provinceEngine = Objects.requireNonNull(provinceEngine, "provinceEngine");
		this.settings = Objects.requireNonNull(settings, "settings");

		this.canopyPatchNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_CANOPY_PATCH));
		this.treeClusterNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_TREE_CLUSTER));
		this.understoryPatchNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_UNDERSTORY_PATCH));
		this.understoryOutlierNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_UNDERSTORY_OUTLIER));
		this.meadowGateNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_MEADOW_GATE));
	}

	/**
	 * Convenience factory that shares its seed, climate engine, terrain engine, and province
	 * engine with an existing {@link HydrologyEngine}, so all five engines agree on the same
	 * world.
	 */
	public static VegetationEngine fromHydrologyEngine(HydrologyEngine hydrologyEngine) {
		return fromHydrologyEngine(hydrologyEngine, VegetationEngineSettings.alphaDefaults());
	}

	public static VegetationEngine fromHydrologyEngine(HydrologyEngine hydrologyEngine, VegetationEngineSettings settings) {
		ClimateEngine climateEngine = hydrologyEngine.climateEngine();
		TerrainEngine terrainEngine = climateEngine.terrainEngine();
		ProvinceEngine provinceEngine = terrainEngine.provinceEngine();
		return new VegetationEngine(hydrologyEngine.seed(), hydrologyEngine, climateEngine, terrainEngine, provinceEngine, settings);
	}

	public long seed() {
		return seed;
	}

	/** The hydrology engine this vegetation engine reads water features from -- shared so a future Surface Engine can build on the exact same water placement rather than constructing its own. */
	public HydrologyEngine hydrologyEngine() {
		return hydrologyEngine;
	}

	public ClimateEngine climateEngine() {
		return climateEngine;
	}

	public TerrainEngine terrainEngine() {
		return terrainEngine;
	}

	public ProvinceEngine provinceEngine() {
		return provinceEngine;
	}

	public VegetationEngineSettings settings() {
		return settings;
	}
    public AlpineEcology alpineEcology(){return alpine;}

	public VegetationSample sampleAt(int blockX, int blockZ) {
		TerrainSample terrain = terrainEngine.sampleAt(blockX, blockZ);
		ClimateSample climate = climateEngine.sampleAt(blockX, blockZ);
		ProvinceDefinition dominant = climate.dominantProvince();

		double elevationFraction = elevationFraction(dominant, terrain.elevation());
		VegetationZone zone = classifyZone(climate.band(), elevationFraction);
        if(dominant.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST)
            zone=terrain.elevation()<125?VegetationZone.MID_ELEVATION:VegetationZone.UPPER_MONTANE;

		HydrologySample hydrology = hydrologyEngine.sampleAt(blockX, blockZ);
		if (hydrologyEngine.columnAt(blockX,blockZ).wet()) {
			// Open water: no terrestrial vegetation grows here. Terrain, climate, and zone above
			// were still cheap, useful context, but everything below -- canopy/understory noise,
			// species selection, meadow classification -- is meaningless under water, so it's
			// skipped entirely rather than computed and discarded.
			return new VegetationSample(
				zone, 0.0, TreeSpecies.NONE, TreeSpecies.NONE, 1.0, 0.0,
				GroundCoverType.WATER, WildflowerSpecies.NONE, WildflowerSpecies.NONE, dominant
			);
		}

		List<ProvinceInfluence> influences = ecology.influencesAt(blockX, blockZ);

		double blendedCanopy = 0.0;
		double blendedUnderstory = 0.0;
		for (ProvinceInfluence influence : influences) {
			VegetationZone localZone=hydrologyEngine.environmentRevision()>=4?
                classifyZone(influence.province().climate().band(),elevationFraction(influence.province(),terrain.elevation())):zone;
            ProvinceVegetation forProvince = vegetationForProvince(influence.province(), localZone, terrain, climate, blockX, blockZ);
            if(terrainEngine.terrainRevision()>=2&&influence.province().terrain().advancedProfile().enabled()) {
                var c=terrainEngine.advancedContextAt(blockX,blockZ);var p=influence.province().terrain().advancedProfile();
                double bank=hydrologyEngine.columnAt(blockX,blockZ).bankMoisture();
                forProvince=new ProvinceVegetation(forProvince.canopyDensity()*com.owenbard.backcountry_wilds.terrain.fields.EnvironmentalResponse.canopyFactor(c,p,climate.moisture(),bank),
                    clamp01(forProvince.understoryDensity()+com.owenbard.backcountry_wilds.terrain.fields.EnvironmentalResponse.understoryAddition(c,p,climate.moisture(),bank)));
            }
			blendedCanopy += forProvince.canopyDensity() * influence.weight();
			blendedUnderstory += forProvince.understoryDensity() * influence.weight();
		}
		blendedCanopy = clamp01(blendedCanopy);
		blendedUnderstory = clamp01(blendedUnderstory);
        if(hydrologyEngine.environmentRevision()>=4&&blendedCanopy>.15) {
            double temperate=0;
            for(var w:influences)temperate+=w.weight()*switch(w.province().terrain().style()) {
                case GRANITE_MOUNTAINS -> .19;
                case NORTHERN_DIVIDE -> .15;
                case CASCADE_MOUNTAINS -> .30;
                case ANCIENT_RAINFOREST -> .38;
                case NORTHERN_FOREST -> .24;
                default -> 0;
            };
            if(temperate>0) {
                double groundPatch=smoothstep(clamp01((understoryPatchNoise.sample(blockX/76.0+3.7,blockZ/76.0-5.2)+.35)/.60));
                double gentle=1-smoothstep(clamp01((terrainEngine.slopeAt(blockX,blockZ)-.25)/.5));
                double moisture=smoothstep(clamp01((climate.moisture()-.20)/.5));
                blendedUnderstory=clamp01(blendedUnderstory+temperate*(.35+.65*groundPatch)*gentle*moisture);
            }
        }
        if(terrainEngine.terrainRevision()>=4){double rocks=terrainEngine.bedrockExposureAt(blockX,blockZ);blendedCanopy*=1-.9*smoothstep(clamp01((rocks-.3)/.45));}
        double alpineGrowth=alpine.densityFactorAt(blockX,terrain.elevation(),blockZ);
        blendedCanopy*=alpineGrowth;
        blendedUnderstory*=alpineGrowth;

		double meadowSignal = normalize01(meadowGateNoise.fbm(
			blockX / settings.meadowWavelength(), blockZ / settings.meadowWavelength(),
			REGIONAL_OCTAVES, LACUNARITY, PERSISTENCE
		));
		GroundCoverType groundCover = alpineGrowth==0?GroundCoverType.BARE_ROCK:classifyGroundCover(zone, blendedCanopy, blendedUnderstory, climate, meadowSignal);

		ProvinceDefinition speciesProvince=dominant;
        if(hydrologyEngine.environmentRevision()>=4&&influences.size()>1) {
            double pick=(Hash64.mix(seed^blockX*0x9e3779b97f4a7c15L^blockZ*0xc2b2ae3d27d4eb4fL^0x53504543494553L)>>>11)*0x1.0p-53;
            double ordinary=1-ecology.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO);
            if(hydrologyEngine.environmentRevision()>=6&&ordinary>1e-9){
                pick*=ordinary;for(var contributor:influences)if(contributor.province().terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO){pick-=contributor.weight();if(pick<=0){speciesProvince=contributor.province();break;}}
            }else for(var contributor:influences){pick-=contributor.weight();if(pick<=0){speciesProvince=contributor.province();break;}}
        }
        TreeSpeciesBlend species = selectSpecies(speciesProvince, zone, elevationFraction(speciesProvince,terrain.elevation()), blendedCanopy);
        double redWeight=provinceEngine.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS);
        if(redWeight>0&&blendedCanopy>0) {
            double graniteShare=.16+.84*smoothstep(clamp01((terrain.preciseElevation()-125)/130));
            double redShare=.04+.22*smoothstep(clamp01((terrain.preciseElevation()-190)/100));
            redShare*=1-hydrology.channelStrength()*.9;
            species=new TreeSpeciesBlend(TreeSpecies.SPRUCE,TreeSpecies.OAK,lerp(graniteShare,redShare,redWeight));
        }

        double north=provinceEngine.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST);
        if(north>0&&blendedCanopy>0) {
            double oldShare=species.primary()==TreeSpecies.SPRUCE?species.primaryShare():1-species.primaryShare();
            species=new TreeSpeciesBlend(TreeSpecies.SPRUCE,TreeSpecies.OAK,lerp(oldShare,northernConiferShare(blockX,blockZ),north));
        }
        double divide=provinceEngine.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE);
        if(divide>0&&blendedCanopy>0) {
            double oldShare=species.primary()==TreeSpecies.SPRUCE?species.primaryShare():1-species.primaryShare();
            double share=.74+.24*smoothstep(clamp01((terrain.preciseElevation()-150)/150));
            species=new TreeSpeciesBlend(TreeSpecies.SPRUCE,TreeSpecies.BIRCH,lerp(oldShare,share,divide));
        }
        double cascade=ecology.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);
        if(cascade>0&&blendedCanopy>0){double oldShare=species.primary()==TreeSpecies.SPRUCE?species.primaryShare():1-species.primaryShare();species=new TreeSpeciesBlend(TreeSpecies.SPRUCE,TreeSpecies.BIRCH,lerp(oldShare,.91+.07*smoothstep(clamp01((terrain.preciseElevation()-160)/120)),cascade));}
        double rain=ecology.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST);
        if(rain>0&&blendedCanopy>0){
            double oldShare=species.primary()==TreeSpecies.SPRUCE?species.primaryShare():1-species.primaryShare();
            boolean alluvialGroves=hydrologyEngine.environmentRevision()>=11&&rain>.45;
            double conifers=.98;
            if(alluvialGroves) {
                double cover=smoothstep(clamp01((treeClusterNoise.sample(blockX/155.0+12,blockZ/155.0-8)+.03)/.39));
                double shelter=smoothstep(clamp01((.56-terrainEngine.slopeAt(blockX,blockZ))/.46));
                conifers-=cover*shelter*.54*(1-smoothstep(clamp01((terrain.preciseElevation()-130)/70)));
            }
            species=new TreeSpeciesBlend(TreeSpecies.SPRUCE,alluvialGroves?TreeSpecies.OAK:TreeSpecies.BIRCH,lerp(oldShare,conifers,rain));
            if(rain>.5){zone=VegetationZone.MID_ELEVATION;groundCover=GroundCoverType.FOREST_FLOOR;}
        }
        double tropical=terrainEngine.tropicalInfluenceAt(blockX,blockZ);
        if(tropical>0&&dominant.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO
            &&(hydrologyEngine.environmentRevision()<6||ecology.influenceAt(blockX,blockZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO)>=.999999)) {
            zone=VegetationZone.MID_ELEVATION;species=new TreeSpeciesBlend(TreeSpecies.JUNGLE,TreeSpecies.JUNGLE,1);
            groundCover=blendedCanopy>.1?GroundCoverType.FOREST_FLOOR:GroundCoverType.BARE_ROCK;
        }
        if(hydrologyEngine.environmentRevision()>=10&&blendedCanopy>0) {
            double hardwood=provinceEngine.influenceAt(blockX,blockZ,TerrainStyle.APPALACHIAN_HIGHLANDS);
            if(hardwood>0) {
                double pick=(Hash64.mix(seed^blockX*0x9e3779b97f4a7c15L^blockZ*0xc2b2ae3d27d4eb4fL^0x48415244574f4f44L)>>>11)*0x1.0p-53;
                if(pick<hardwood)species=new TreeSpeciesBlend(TreeSpecies.OAK,TreeSpecies.BIRCH,.86);
            }
        }

		WildflowerPair wildflowers = groundCover == GroundCoverType.WILDFLOWER_MEADOW
			? selectWildflowerCommunity(blockX, blockZ)
			: WildflowerPair.NONE;

		return new VegetationSample(
			zone, blendedCanopy,
			species.primary(), species.secondary(), species.primaryShare(),
			blendedUnderstory, groundCover,
			wildflowers.dominant(), wildflowers.secondary(),
			dominant
		);
	}

	/** One province's raw, unblended canopy/understory reading -- an internal detail, not a public result type. */
	private record ProvinceVegetation(double canopyDensity, double understoryDensity) {
	}

	private ProvinceVegetation vegetationForProvince(
		ProvinceDefinition province, VegetationZone zone, TerrainSample terrain, ClimateSample climate, int blockX, int blockZ
	) {
		VegetationProfile profile = province.vegetation();
        var style=province.terrain().style();
        if(style==TerrainStyle.HIGH_PLATEAU||style==TerrainStyle.APPALACHIAN_HIGHLANDS) {
            double slope=terrainEngine.slopeAt(blockX,blockZ);
            double patch=canopyPatchNoise.fbm(blockX/205.0+4,blockZ/205.0-7,2,2,.45);
            double clearing=meadowGateNoise.sample(blockX/420.0-3,blockZ/420.0+9);
            boolean plateau=style==TerrainStyle.HIGH_PLATEAU;
            double open=smoothstep(clamp01((clearing+(plateau?.27:-.16))/.44));
            double exposed=smoothstep(clamp01((slope-(plateau?.40:.72))/.80));
            double meadow=plateau?smoothstep(clamp01((terrain.preciseElevation()-160)/58)):terrain.valleyFactor()*.2;
            double canopy=(profile.baselineCanopyDensity()+patch*.18)*(1-open*.78)*(1-exposed*.88)*(1-meadow*.78);
            return new ProvinceVegetation(clamp01(canopy),clamp01((.37+patch*.11+open*.14)*(1-exposed*.7)));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO&&terrainEngine.tropicalInfluenceAt(blockX,blockZ)>0) {
            var g=terrainEngine.tropical().geographyAt(blockX,blockZ);double h=terrain.elevation();
            double slope=terrainEngine.slopeAt(blockX,blockZ),patch=canopyPatchNoise.sample(blockX/175.0+3.1,blockZ/175.0-8.7);
            double barren=Math.max(g.crater(),g.volcanic()*smoothstep(clamp01((h-g.peak()*.57)/60)));
            double lush=(1-barren)*(1-smoothstep(clamp01((slope-.5)/1.0)));
            double beach=smoothstep(clamp01((h-66)/12));
            return new ProvinceVegetation(clamp01((.9+patch*.1)*lush*(.18+.82*beach)),clamp01(.92*lush*(.25+.75*beach)));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST) {
            var coast=terrainEngine.rainforest().coastAt(blockX,blockZ);double slope=terrainEngine.slopeAt(blockX,blockZ);
            double patch=canopyPatchNoise.fbm(blockX/210.0+8,blockZ/210.0-12,2,2,.4);
            double opening=smoothstep(clamp01((meadowGateNoise.sample(blockX/450.0,blockZ/450.0)-.3)/.25));
            double bank=hydrologyEngine.columnAt(blockX,blockZ).bankMoisture();
            double canopy=(.96+patch*.17)*(1-opening*.65)*(1-coast.exposure()*.40)*(1-smoothstep(clamp01((slope-.6)/.95)));
            if(terrain.preciseElevation()<72)canopy*=1-coast.beach()*.92;
            double under=(.90+patch*.17+bank*.08)*(1-smoothstep(clamp01((slope-.65)/.9)));
            return new ProvinceVegetation(clamp01(canopy),clamp01(under));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS) {
            double slope=terrainEngine.slopeAt(blockX,blockZ);
            double patch=canopyPatchNoise.fbm(blockX/230.0+8,blockZ/230.0-12,2,2,.4);
            double clearing=smoothstep(clamp01((meadowGateNoise.sample(blockX/540.0-13,blockZ/540.0+7)-.25)/.24));
            double cluster=.12+.88*smoothstep(clamp01((treeClusterNoise.sample(blockX/150.0-3,blockZ/150.0+11)+.22)/.55));
            double grouping=lerp(1,cluster,smoothstep(clamp01((terrain.preciseElevation()-250)/85)));
            double canopy=(profile.baselineCanopyDensity()+patch*.18)*(1-clearing*.82)*grouping*(1-smoothstep(clamp01((slope-.40)/(hydrologyEngine.environmentRevision()>=7?.95:.60))));
            double understory=(.78+patch*.15)*(1-smoothstep(clamp01((slope-.48)/(hydrologyEngine.environmentRevision()>=7?.85:.65))));
            if(hydrologyEngine.environmentRevision()>=11&&slope>.39&&terrain.preciseElevation()>155) {
                double chute=smoothstep(clamp01((terrainEngine.gullinessAt(blockX,blockZ)-.37)/.50))
                    *smoothstep(clamp01((slope-.39)/.55))*smoothstep(clamp01((terrain.preciseElevation()-155)/90));
                canopy*=1-.65*chute;
                understory+=.16*chute;
            }
            return new ProvinceVegetation(clamp01(canopy),clamp01(understory));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE) {
            double slope=terrainEngine.slopeAt(blockX,blockZ);
            double aspect=(terrainEngine.sampleAt(blockX,blockZ-4).preciseElevation()-terrainEngine.sampleAt(blockX,blockZ+4).preciseElevation())/8;
            double patch=canopyPatchNoise.fbm(blockX/310.0+4.7,blockZ/310.0-8.2,2,2,.4);
            var land=terrainEngine.divide().sampleAt(blockX,blockZ);
            double local=terrain.preciseElevation()+Math.clamp(aspect*18,-18,18)+patch*24-land.basin()*14;
            double thinning=1-smoothstep(clamp01((local-235)/130));
            // Terrain 20: true-scale ranges are lower and wooded higher up; trees hold on steep
            // slopes as they do on real mountainsides, thinning toward a ragged treeline.
            boolean wooded=terrainEngine.terrainRevision()>=20;
            if(wooded)thinning=1-smoothstep(clamp01((local-330)/160));
            double cluster=.10+.90*smoothstep(clamp01((treeClusterNoise.sample(blockX/170.0+11.1,blockZ/170.0-7.3)+.25)/.5));
            double grouping=lerp(1,cluster,smoothstep(clamp01((local-260)/65)));
            double clearing=smoothstep(clamp01((meadowGateNoise.sample(blockX/650.0-5.4,blockZ/650.0+9.7)-.17)/.22));
            double canopy=(profile.baselineCanopyDensity()+patch*.22)*thinning*grouping*(1-clearing*.9)
                *(wooded?1-smoothstep(clamp01((slope-.5)/.95)):1-smoothstep(clamp01((slope-.25)/.65)));
            if(terrain.elevation()>=(wooded?500:420))canopy=0;
            double pocket=smoothstep(clamp01((understoryPatchNoise.sample(blockX/140.0-7.1,blockZ/140.0+12.9)+.12)/.40));
            double understory=(.40+land.basin()*.18+patch*.12)*lerp(1,pocket*.35,smoothstep(clamp01((local-285)/110)))
                *(1-smoothstep(clamp01((slope-.3)/.65)))*(1-smoothstep(clamp01((local-415)/50)));
            return new ProvinceVegetation(clamp01(canopy),clamp01(understory));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS) {
            double bank=hydrologyEngine.columnAt(blockX,blockZ).bankMoisture();
            double patch=canopyPatchNoise.sample(blockX/180.0+3,blockZ/180.0-7);
            double grove=smoothstep(clamp01((patch-.20)/.30));
            return new ProvinceVegetation(.015+grove*.08+bank*.10,clamp01(.80+climate.moisture()*.14+understoryPatchNoise.sample(blockX/72.0,blockZ/72.0)*.12));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST) {
            double regional=canopyPatchNoise.fbm(blockX/1400.0+3.1,blockZ/1400.0-11.4,2,2,.4);
            double patch=treeClusterNoise.fbm(blockX/190.0-7.2,blockZ/190.0+13.8,2,2,.4);
            double clearing=smoothstep(clamp01((regional-.13)/.24));
            double bank=hydrologyEngine.columnAt(blockX,blockZ).bankMoisture();
            double canopy=profile.baselineCanopyDensity()+patch*.30-clearing*.64+bank*.06;
            canopy*=1-.55*smoothstep(clamp01((terrainEngine.slopeAt(blockX,blockZ)-.35)/.65));
            double ground=.34+understoryPatchNoise.sample(blockX/95.0+6.3,blockZ/95.0-17.1)*.14+bank*.12;
            return new ProvinceVegetation(clamp01(canopy),clamp01(ground));
        }
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS) {
            var red=terrainEngine.redCanyon().sampleAt(blockX,blockZ);
            double bank=hydrologyEngine.columnAt(blockX,blockZ).bankMoisture();
            double patch=canopyPatchNoise.fbm(blockX/140.0+4.7,blockZ/140.0-8.2,2,2,.4);
            double canopy=profile.baselineCanopyDensity()+red.woodland()*.13+bank*.45+patch*.035;
            double slope=terrainEngine.slopeAt(blockX,blockZ);
            canopy*=1-smoothstep(clamp01((slope-.25)/.6));
            double understory=.045+red.woodland()*.13+bank*.30+Math.max(0,patch)*.10;
            return new ProvinceVegetation(clamp01(canopy),clamp01(understory));
        }

        // Ecological labels describe the result; they never switch growth on/off.
        // North-facing slopes, moist valleys and coherent patches shift the local treeline.
        double aspect = (terrainEngine.sampleAt(blockX,blockZ-4).preciseElevation()
            - terrainEngine.sampleAt(blockX,blockZ+4).preciseElevation())/8;
        double patch = canopyPatchNoise.fbm(blockX/settings.canopyPatchWavelength()+4.7,
            blockZ/settings.canopyPatchWavelength()-8.2,REGIONAL_OCTAVES,LACUNARITY,PERSISTENCE);
        double localHeight = terrain.preciseElevation() + Math.clamp(aspect*24,-16,16)
            + patch*18 - (climate.moisture()-.5)*35 - terrain.valleyFactor()*10;
        double upper = smoothstep(clamp01((localHeight-145)/165));
        double treeline = 1-smoothstep(clamp01((localHeight-285)/95));
        double cluster = normalize01(treeClusterNoise.fbm(blockX/settings.treeClusterWavelength(),
            blockZ/settings.treeClusterWavelength(),REGIONAL_OCTAVES,LACUNARITY,PERSISTENCE));
        double grouping = lerp(1,.08+.92*smoothstep(clamp01((cluster-.35)/.3)),
            smoothstep(clamp01((localHeight-255)/90)));
        double meadow = normalize01(meadowGateNoise.fbm(blockX/settings.meadowWavelength(),
            blockZ/settings.meadowWavelength(),REGIONAL_OCTAVES,LACUNARITY,PERSISTENCE));
        double clearing = smoothstep(clamp01((meadow-.58)/.13));
        double canopy = (profile.baselineCanopyDensity()*(1-.55*upper)
            +(climate.moisture()-.5)*settings.moistureCanopyStrength()
            -terrain.mountainFactor()*.12+patch*settings.canopyPatchStrength())
            *treeline*grouping*(1-.85*clearing);
        if(terrain.elevation()>=420)canopy=0;
        canopy=clamp01(canopy);

		// Understory is deliberately not derived from canopy or gated by zone the way canopy is
		// -- see the class docs for why this ground layer should read as realistic anywhere,
		// not as a hard-coded biome feature.
		double understory = settings.understoryBaseline();

		understory += climate.moisture() * settings.understoryMoistureStrength();

		double groundPatch = normalize01(understoryPatchNoise.fbm(
			blockX / settings.understoryPatchWavelength(), blockZ / settings.understoryPatchWavelength(),
			REGIONAL_OCTAVES, LACUNARITY, PERSISTENCE
		));
		understory *= lerp(1.0 - settings.understoryPatchStrength(), 1.0 + settings.understoryPatchStrength(), groundPatch);

		double outlier = normalize01(understoryOutlierNoise.fbm(
			blockX / settings.understoryOutlierWavelength(), blockZ / settings.understoryOutlierWavelength(),
			REGIONAL_OCTAVES, LACUNARITY, PERSISTENCE
		));
		if (outlier >= settings.understoryOutlierThreshold()) {
			understory = Math.max(understory, settings.understoryOutlierBoost());
		}

		// Alpine growth survives in pockets, fading continuously toward the bare summits.
        understory *= lerp(1,.12,smoothstep(clamp01((localHeight-275)/140)));
        return new ProvinceVegetation(canopy, clamp01(understory));
	}

	public double northernConiferShare(int x,int z) {
        double community=canopyPatchNoise.fbm(x/2100.0-17.9,z/2100.0+4.2,2,2,.4);
        double height=Math.clamp((terrainEngine.elevationAt(x,z)-115)/80.0,0,1);
        return Math.clamp(.50+community*1.35+height*.15,.12,.93);
    }
    public double northernBirchShare(int x,int z) {
        return Math.clamp(.38+meadowGateNoise.sample(x/1400.0+11.1,z/1400.0-7.4)*.8,.12,.80);
    }
	private VegetationZone classifyZone(ClimateBand band, double elevationFraction) {
		if (band == ClimateBand.ALPINE) {
			return VegetationZone.ALPINE;
		}
		if (band == ClimateBand.SUBALPINE) {
			return VegetationZone.SUBALPINE;
		}
		if (elevationFraction < settings.lowlandElevationCeiling()) {
			return VegetationZone.LOWLAND;
		}
		if (elevationFraction < settings.midElevationCeiling()) {
			return VegetationZone.MID_ELEVATION;
		}
		return VegetationZone.UPPER_MONTANE;
	}

	private GroundCoverType classifyGroundCover(
		VegetationZone zone, double canopy, double understory, ClimateSample climate, double meadowSignal
	) {
		if (canopy >= settings.forestFloorCanopyThreshold()) {
			return GroundCoverType.FOREST_FLOOR;
		}
		// Checked before the zone/climate fallbacks below so a strong local understory signal
		// can still read as shrubland anywhere -- including above the treeline -- rather than
		// being overridden by a coarser zone classification.
		if (understory >= settings.shrublandUnderstoryThreshold()) {
			return GroundCoverType.SHRUBLAND;
		}
		if (zone == VegetationZone.ALPINE) {
			return meadowSignal > settings.meadowThreshold() && climate.moisture() > .42
				? GroundCoverType.WILDFLOWER_MEADOW : GroundCoverType.ALPINE_TUNDRA;
		}
		// Deferred to the province's own declared band rather than derived locally -- same
		// reasoning ClimateEngine uses for ARID/TROPICAL/etc: no real wetland province data
		// exists yet to derive independent thresholds from.
		if (climate.band() == ClimateBand.WETLAND) {
			return GroundCoverType.WETLAND;
		}
		if (meadowSignal < settings.meadowThreshold()) {
			return GroundCoverType.BARE_ROCK;
		}
		return climate.moisture() >= settings.wildflowerMoistureThreshold()
			? GroundCoverType.WILDFLOWER_MEADOW
			: GroundCoverType.GRASS_MEADOW;
	}

	/** A resolved primary/secondary tree species pair -- an internal detail, not a public result type. */
	private record TreeSpeciesBlend(TreeSpecies primary, TreeSpecies secondary, double primaryShare) {
	}

	private TreeSpeciesBlend selectSpecies(ProvinceDefinition dominant, VegetationZone zone, double elevationFraction, double canopyDensity) {
		if (canopyDensity <= 0.0) {
			return new TreeSpeciesBlend(TreeSpecies.NONE, TreeSpecies.NONE, 1.0);
		}

		VegetationProfile profile = dominant.vegetation();

        double elevation=dominant.terrain().elevationRange().seaLevel()
            + elevationFraction*(dominant.terrain().elevationRange().absoluteTerrainMax()
                - dominant.terrain().elevationRange().seaLevel());
        if(dominant.terrain().style()==TerrainStyle.APPALACHIAN_HIGHLANDS)
            return new TreeSpeciesBlend(TreeSpecies.OAK,TreeSpecies.BIRCH,.86);
        if(dominant.terrain().style()==TerrainStyle.HIGH_PLATEAU)
            return new TreeSpeciesBlend(TreeSpecies.SPRUCE,TreeSpecies.BIRCH,.77);
        double conifer=.16+.84*smoothstep(clamp01((elevation-125)/130));
        return new TreeSpeciesBlend(profile.signatureConifer(),profile.lowlandSpecies(),conifer);
	}

	/** A resolved dominant/secondary wildflower pair for one meadow patch -- an internal detail, not a public result type. */
	private record WildflowerPair(WildflowerSpecies dominant, WildflowerSpecies secondary) {
		private static final WildflowerPair NONE = new WildflowerPair(WildflowerSpecies.NONE, WildflowerSpecies.NONE);
	}

	/**
	 * Picks a meadow patch's wildflower community using rendezvous (highest-random-weight)
	 * hashing, the same technique {@link ProvinceEngine#selectProvince} uses to place provinces
	 * -- every candidate species gets its own deterministic score for this patch cell, and the
	 * top two scores become the dominant and secondary species. Selected once per
	 * {@code wildflowerPatchSize}-block cell rather than per block, so an entire meadow reads as
	 * one coherent community instead of flickering species block to block.
	 */
	private WildflowerPair selectWildflowerCommunity(int blockX, int blockZ) {
        if(hydrologyEngine.environmentRevision()>=3) {
            var weights=new java.util.ArrayList<>(wildflowersAt(blockX,blockZ).speciesWeights());
            weights.sort(java.util.Comparator.comparingDouble(WildflowerCommunityField.SpeciesWeight::weight).reversed());
            return new WildflowerPair(weights.get(0).species(),weights.get(1).species());
        }
		long patchX = Math.floorDiv(blockX, (long) settings.wildflowerPatchSize());
		long patchZ = Math.floorDiv(blockZ, (long) settings.wildflowerPatchSize());

		WildflowerSpecies best = null;
		WildflowerSpecies second = null;
		long bestScore = Long.MIN_VALUE;
		long secondScore = Long.MIN_VALUE;

		for (WildflowerSpecies candidate : WILDFLOWER_POOL) {
			long purpose = PURPOSE_WILDFLOWER ^ Hash64.mix(candidate.ordinal());
			long score = hashPatch(patchX, patchZ, purpose);
			if (score > bestScore) {
				second = best;
				secondScore = bestScore;
				best = candidate;
				bestScore = score;
			} else if (score > secondScore) {
				second = candidate;
				secondScore = score;
			}
		}

		return new WildflowerPair(best, second);
	}

	private long hashPatch(long patchX, long patchZ, long purpose) {
		long h = seed;
		h = Hash64.mix(h ^ (patchX * MIX_PATCH_X));
		h = Hash64.mix(h ^ (patchZ * MIX_PATCH_Z));
		h = Hash64.mix(h ^ (purpose * MIX_SPECIES));
		return h;
	}

	private static double elevationFraction(ProvinceDefinition province, int elevation) {
		ElevationRange range = province.terrain().elevationRange();
		double span = Math.max(1.0, range.absoluteTerrainMax() - range.seaLevel());
		return clamp01((elevation - range.seaLevel()) / span);
	}

	private static double normalize01(double signedNoise) {
		return clamp01((signedNoise + 1.0) / 2.0);
	}

	private static double smoothstep(double t) {
		return t * t * (3.0 - 2.0 * t);
	}

	private static double clamp01(double value) {
		return Math.max(0.0, Math.min(1.0, value));
	}

	private static double lerp(double a, double b, double t) {
		return a + t * (b - a);
	}
}
