package com.owenbard.backcountry_wilds.climate.engine;

import com.owenbard.backcountry_wilds.climate.ClimateBand;
import com.owenbard.backcountry_wilds.climate.ClimateProfile;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.province.engine.ProvinceInfluence;
import com.owenbard.backcountry_wilds.terrain.ElevationRange;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import java.util.List;
import java.util.Objects;

/**
 * Determines environmental conditions -- temperature and moisture -- from the terrain and
 * province beneath them, sitting directly on top of the Terrain Engine in the generation stack
 * (Province Engine &rarr; Terrain Engine &rarr; Climate Engine &rarr; ...).
 *
 * <p>Each province's own {@link ClimateProfile} gives a baseline temperature and moisture (its
 * "normal" conditions), the same way {@code TerrainProfile} gives a province its own elevation
 * range. The Climate Engine adjusts that baseline using the actual generated terrain at each
 * position -- queried from the {@link TerrainEngine} rather than re-derived, so climate always
 * agrees with the ground that's actually there:
 * <ul>
 *   <li><b>Elevation</b> cools things down the higher they are, relative to <em>that
 *       province's own</em> elevation range -- so a 300-block rise reads as a modest climb in a
 *       province whose peaks reach 3000 blocks, but a dramatic one in a province whose peaks
 *       only reach 400.</li>
 *   <li><b>Mountain exposure</b> ({@code mountainFactor}) cools and dries things further, and
 *       <b>valley shelter</b> ({@code valleyFactor}) warms and moistens them -- the same shared
 *       terrain signals {@link TerrainEngine} uses for shape, reused here so climate and terrain
 *       never disagree about where the mountains and valleys are.</li>
 *   <li>Smooth <b>regional noise</b>, independent per field, adds natural variation so climate
 *       isn't a perfectly mechanical function of elevation alone -- two spots at the same height
 *       in the same province can still feel subtly different.</li>
 * </ul>
 *
 * <p>At a province boundary, every nearby province's climate is sampled and blended using
 * {@link ProvinceEngine#weightedInfluencesAt}, the same smooth multi-neighbor blend
 * {@link TerrainEngine} uses, for the same reason: it stays continuous even near a Voronoi
 * triple junction, which a naive nearest-two blend would not.
 *
 * <p><b>Climate band classification.</b> This engine deliberately does <em>not</em> try to
 * independently reclassify every {@link ClimateBand} from temperature and moisture -- inventing
 * thresholds for what counts as {@code ARID} or {@code TROPICAL} without real province data to
 * check them against would just be guessing. Instead, a position's band is its dominant
 * province's own declared band, <em>unless</em> it's cold enough to overrule that: the design
 * document spells out an explicit elevation zonation (foothill &rarr; montane &rarr; upper
 * montane &rarr; subalpine &rarr; alpine) that applies regardless of a province's character --
 * a tropical volcano still gets cold at the summit. That's the one override implemented here;
 * see the "Known Follow-Ups" note in the architecture doc for the rest.
 *
 * <p>This produces temperature and moisture values only. It does not decide biomes, place
 * blocks, or touch chunk generation -- those belong to later systems (Hydrology, Vegetation,
 * Surface) and to whatever eventually hooks these engines into a real Minecraft chunk generator.
 */
public final class ClimateEngine {
	private static final int REGIONAL_OCTAVES = 3;
	private static final double LACUNARITY = 2.0;
	private static final double PERSISTENCE = 0.5;

	private static final long PURPOSE_TEMPERATURE = 201L;
	private static final long PURPOSE_MOISTURE = 202L;

	private final long seed;
	private final TerrainEngine terrainEngine;
	private final ProvinceEngine provinceEngine;
	private final ClimateEngineSettings settings;

	private final GradientNoise temperatureNoise;
	private final GradientNoise moistureNoise;

	public ClimateEngine(long seed, TerrainEngine terrainEngine, ProvinceEngine provinceEngine, ClimateEngineSettings settings) {
		this.seed = seed;
		this.terrainEngine = Objects.requireNonNull(terrainEngine, "terrainEngine");
		this.provinceEngine = Objects.requireNonNull(provinceEngine, "provinceEngine");
		this.settings = Objects.requireNonNull(settings, "settings");

		this.temperatureNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_TEMPERATURE));
		this.moistureNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_MOISTURE));
	}

	/**
	 * Convenience factory that shares its seed and province engine with an existing
	 * {@link TerrainEngine}, so all three engines agree on the same world.
	 */
	public static ClimateEngine fromTerrainEngine(TerrainEngine terrainEngine) {
		return new ClimateEngine(terrainEngine.seed(), terrainEngine, terrainEngine.provinceEngine(), ClimateEngineSettings.alphaDefaults());
	}

	public static ClimateEngine fromTerrainEngine(TerrainEngine terrainEngine, ClimateEngineSettings settings) {
		return new ClimateEngine(terrainEngine.seed(), terrainEngine, terrainEngine.provinceEngine(), settings);
	}

	public long seed() {
		return seed;
	}

	/** The terrain engine this climate engine reads elevation and terrain shape from -- shared so downstream engines (Hydrology, Vegetation) can build on the exact same terrain rather than constructing their own. */
	public TerrainEngine terrainEngine() {
		return terrainEngine;
	}

	/** The province engine underlying both this climate engine and its terrain engine. */
	public ProvinceEngine provinceEngine() {
		return provinceEngine;
	}

	public ClimateEngineSettings settings() {
		return settings;
	}

	public ClimateSample sampleAt(int blockX, int blockZ) {
		TerrainSample terrain = terrainEngine.sampleAt(blockX, blockZ);
		List<ProvinceInfluence> influences = provinceEngine.weightedInfluencesAt(blockX, blockZ);

		double regionalTemperature = temperatureNoise.fbm(
			blockX / settings.regionalTemperatureWavelength(), blockZ / settings.regionalTemperatureWavelength(),
			REGIONAL_OCTAVES, LACUNARITY, PERSISTENCE
		);
		double regionalMoisture = moistureNoise.fbm(
			blockX / settings.regionalMoistureWavelength(), blockZ / settings.regionalMoistureWavelength(),
			REGIONAL_OCTAVES, LACUNARITY, PERSISTENCE
		);

		double blendedTemperature = 0.0;
		double blendedMoisture = 0.0;
        ProvinceClimate meadowClimate=null;
        double inheritedMeadowShare=0;
        if(provinceEngine.layoutRevision()>=5){
            double mapped=0,original=0,temperature=0,moisture=0,total=0;
            for(var w:influences)if(w.province().terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS)mapped+=w.weight();
            if(mapped>0){
                for(var w:provinceEngine.underlyingInfluencesAt(blockX,blockZ)){
                    if(w.province().terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS){original+=w.weight();continue;}
                    var local=climateForProvince(w.province(),terrain,regionalTemperature,regionalMoisture);
                    temperature+=local.temperature()*w.weight();moisture+=local.moisture()*w.weight();total+=w.weight();
                }
                if(mapped>original+1e-9&&total>0){meadowClimate=new ProvinceClimate(temperature/total,moisture/total);inheritedMeadowShare=(mapped-original)/mapped;}
            }
        }

		for (ProvinceInfluence influence : influences) {
			ProvinceClimate forProvince = climateForProvince(influence.province(), terrain, regionalTemperature, regionalMoisture);
            if(meadowClimate!=null&&influence.province().terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS)
                forProvince=new ProvinceClimate(forProvince.temperature()*(1-inheritedMeadowShare)+meadowClimate.temperature()*inheritedMeadowShare,
                    forProvince.moisture()*(1-inheritedMeadowShare)+meadowClimate.moisture()*inheritedMeadowShare);
			blendedTemperature += forProvince.temperature() * influence.weight();
			blendedMoisture += forProvince.moisture() * influence.weight();
		}

		blendedTemperature = clamp01(blendedTemperature);
		blendedMoisture = clamp01(blendedMoisture);

		ProvinceDefinition dominant = influences.get(0).province();
		ClimateBand band = classifyBand(blendedTemperature, dominant.climate().band());

		return new ClimateSample(blendedTemperature, blendedMoisture, band, dominant);
	}

	/** One province's raw, unblended reading of the shared terrain signals -- an internal detail, not a public result type. */
	private record ProvinceClimate(double temperature, double moisture) {
	}

	private ProvinceClimate climateForProvince(ProvinceDefinition province, TerrainSample terrain, double regionalTemperature, double regionalMoisture) {
		ClimateProfile profile = province.climate();
		ElevationRange range = province.terrain().elevationRange();

		double elevationSpan = Math.max(1.0, range.absoluteTerrainMax() - range.seaLevel());
		double elevationFraction = clamp01((terrain.elevation() - range.seaLevel()) / elevationSpan);
        if(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO)
            return new ProvinceClimate(clamp01(profile.temperature()-elevationFraction*.22+regionalTemperature*.07),clamp01(profile.moisture()+terrain.valleyFactor()*.10+regionalMoisture*.07));

		double temperature = profile.temperature();
		temperature -= elevationFraction * settings.lapseStrength()
            *(province.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST?.25:1);
		temperature -= terrain.mountainFactor() * settings.windExposureStrength();
		temperature += regionalTemperature * settings.regionalVariationStrength();

		double moisture = profile.moisture();
		moisture += terrain.valleyFactor() * settings.valleyMoistureBonus();
		moisture -= terrain.mountainFactor() * settings.ridgeDrynessStrength();
		moisture += regionalMoisture * settings.regionalVariationStrength();

		return new ProvinceClimate(clamp01(temperature), clamp01(moisture));
	}

	private ClimateBand classifyBand(double temperature, ClimateBand declaredBand) {
		if (temperature <= settings.alpineTemperatureThreshold()) {
			return ClimateBand.ALPINE;
		}
		if (temperature <= settings.subalpineTemperatureThreshold()) {
			return ClimateBand.SUBALPINE;
		}
		return declaredBand;
	}

	private static double clamp01(double value) {
		return Math.max(0.0, Math.min(1.0, value));
	}
}
