package com.owenbard.backcountry.terrain.engine;

import com.owenbard.backcountry.core.noise.GradientNoise;
import com.owenbard.backcountry.core.noise.Hash64;
import com.owenbard.backcountry.province.ProvinceDefinition;
import com.owenbard.backcountry.province.engine.ProvinceEngine;
import com.owenbard.backcountry.province.engine.ProvinceInfluence;
import com.owenbard.backcountry.terrain.ElevationRange;
import com.owenbard.backcountry.terrain.TerrainProfile;
import java.util.List;
import java.util.Objects;

/**
 * Determines the overall shape of the land: elevation, mountain ranges, valleys, and fine
 * surface roughness. This is the "heart" of Backcountry's world generation per the project
 * architecture, sitting directly on top of the Province Engine in the generation stack.
 *
 * <p>Rather than one heightmap, terrain emerges from several independent noise layers combined
 * together, per the design philosophy's "Specialized Terrain Generation" principle:
 * <ul>
 *   <li>{@code continental} -- very low frequency noise deciding which broad regions trend
 *       toward highland vs. lowland (it also picks where a province's peaks fall between its
 *       typical and exceptional height, so a whole highland belt reads as more dramatic).</li>
 *   <li>{@code mountainFactor} -- ridged noise gated by {@code continental}, placing mountain
 *       ranges and sharpening their ridgelines. Gating by the continental trend keeps mountains
 *       clustered into coherent ranges instead of scattered everywhere.</li>
 *   <li>{@code valleyFactor} -- a second, independently-seeded ridged noise field, used for its
 *       thin corridor-like troughs rather than its crests, carving valleys and laying the
 *       groundwork for the future Hydrology Engine to trace basic rivers along.</li>
 *   <li>{@code detail} -- high frequency noise adding fine surface roughness on top of the
 *       broad shape.</li>
 * </ul>
 *
 * <p>Each province's own {@link TerrainProfile} controls how those shared noise fields map to
 * actual elevation for that province (its elevation range, roughness, and valley character), so
 * two adjacent provinces sample the exact same underlying noise but can still look completely
 * different. At a province boundary, every nearby province's terrain is sampled and blended
 * using {@link ProvinceEngine#weightedInfluencesAt}, which is what keeps a crossing gradual
 * instead of a cliff exactly on the province line (Design Pillar: Natural Transitions) -- and,
 * unlike a simple nearest-two blend, stays smooth even near a Voronoi triple junction where
 * three or more provinces meet close together.
 *
 * <p>This produces elevation values only. It does not place blocks, decide biomes, or touch
 * chunk generation -- those belong to later systems (Climate, Hydrology, Vegetation, Surface)
 * and to whatever eventually hooks this engine into a real Minecraft chunk generator.
 */
public final class TerrainEngine {
	// Shapes how sharply the mountainFactor curve favors low/mid terrain over peaks, so most of
	// a province reads as approach country and only the tail end of the range reaches real
	// summit height (Design Pillar: Scale Before Spectacle -- "the journey is part of the
	// experience").
	private static final double PROMINENCE_EXPONENT = 2.2;

	// Above this fraction of mountainFactor, elevation starts blending from a province's typical
	// peak height toward its rarer exceptional peak height.
	private static final double EXCEPTIONAL_PEAK_THRESHOLD = 0.85;

	// How strongly being deep in a mountainFactor region protects terrain from valley carving,
	// so valley noise cuts through foothills and approaches without sawing through a ridgeline.
	private static final double VALLEY_MOUNTAIN_PROTECTION = 0.7;

	// Summing several octaves of fBm narrows its practical output range toward the middle (a
	// side effect of averaging independent random layers together) -- empirically closer to
	// [0.3, 0.7] than the full [0, 1] a single octave could reach. These two bounds stretch that
	// narrow band back out to the full [0, 1] range before continental noise is used as a
	// highland/lowland gate, so highland-trending regions can actually reach full mountain
	// potential instead of being capped around ~0.7 forever.
	private static final double CONTINENTAL_GATE_LOW = 0.32;
	private static final double CONTINENTAL_GATE_HIGH = 0.68;

	private static final int CONTINENTAL_OCTAVES = 4;
	private static final int RIDGE_OCTAVES = 4;
	private static final int VALLEY_OCTAVES = 3;
	private static final int DETAIL_OCTAVES = 3;
	private static final double LACUNARITY = 2.0;
	private static final double PERSISTENCE = 0.5;

	private static final long PURPOSE_CONTINENTAL = 101L;
	private static final long PURPOSE_RIDGE = 102L;
	private static final long PURPOSE_VALLEY = 103L;
	private static final long PURPOSE_DETAIL = 104L;

	private final long seed;
	private final ProvinceEngine provinceEngine;
	private final TerrainEngineSettings settings;

	private final GradientNoise continentalNoise;
	private final GradientNoise ridgeNoise;
	private final GradientNoise valleyNoise;
	private final GradientNoise detailNoise;

	public TerrainEngine(long seed, ProvinceEngine provinceEngine, TerrainEngineSettings settings) {
		this.seed = seed;
		this.provinceEngine = Objects.requireNonNull(provinceEngine, "provinceEngine");
		this.settings = Objects.requireNonNull(settings, "settings");

		this.continentalNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_CONTINENTAL));
		this.ridgeNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_RIDGE));
		this.valleyNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_VALLEY));
		this.detailNoise = new GradientNoise(Hash64.mix(seed ^ PURPOSE_DETAIL));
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
		return sampleAt(blockX, blockZ).elevation();
	}

	public TerrainSample sampleAt(int blockX, int blockZ) {
		List<ProvinceInfluence> influences = provinceEngine.weightedInfluencesAt(blockX, blockZ);

		double continental01 = stretchContinentalGate(normalize01(continentalNoise.fbm(
			blockX / settings.continentalWavelength(), blockZ / settings.continentalWavelength(),
			CONTINENTAL_OCTAVES, LACUNARITY, PERSISTENCE
		)));
		double mountainRidge01 = ridgeNoise.ridged(
			blockX / settings.ridgeWavelength(), blockZ / settings.ridgeWavelength(),
			RIDGE_OCTAVES, LACUNARITY, PERSISTENCE
		);
		double valleyRidge01 = valleyNoise.ridged(
			blockX / settings.valleyWavelength(), blockZ / settings.valleyWavelength(),
			VALLEY_OCTAVES, LACUNARITY, PERSISTENCE
		);
		double detailRaw = detailNoise.fbm(
			blockX / settings.detailWavelength(), blockZ / settings.detailWavelength(),
			DETAIL_OCTAVES, LACUNARITY, PERSISTENCE
		);

		double blendedElevation = 0.0;
		double blendedMountainFactor = 0.0;
		double blendedDetail = 0.0;

		for (ProvinceInfluence influence : influences) {
			ProvinceElevation forProvince = elevationForProvince(influence.province(), continental01, mountainRidge01, valleyRidge01, detailRaw);
			blendedElevation += forProvince.elevation() * influence.weight();
			blendedMountainFactor += forProvince.mountainFactor() * influence.weight();
			blendedDetail += forProvince.detail() * influence.weight();
		}

		ProvinceDefinition dominant = influences.get(0).province();
		ProvinceDefinition runnerUp = influences.size() > 1 ? influences.get(1).province() : dominant;

		return new TerrainSample(
			(int) Math.round(blendedElevation),
			continental01, blendedMountainFactor, valleyRidge01, blendedDetail,
			dominant, runnerUp, influences.get(0).weight()
		);
	}

	/** One province's raw, unblended reading of the shared noise fields -- an internal detail, not a public result type. */
	private record ProvinceElevation(double elevation, double mountainFactor, double detail) {
	}

	private ProvinceElevation elevationForProvince(
		ProvinceDefinition province,
		double continental01, double mountainRidge01, double valleyRidge01, double detailRaw
	) {
		TerrainProfile profile = province.terrain();
		ElevationRange range = profile.elevationRange();

		double mountainFactor = clamp01(continental01 * mountainRidge01 * settings.mountainScale());
		double prominence = Math.pow(mountainFactor, PROMINENCE_EXPONENT);

		double foothill = range.seaLevel() + settings.foothillOffset();
		double typicalPeak = lerp(range.typicalMajorPeakMin(), range.typicalMajorPeakMax(), continental01);
		double elevation = lerp(foothill, typicalPeak, prominence);

		double exceptionalBlend = smoothstep(clamp01(
			(mountainFactor - EXCEPTIONAL_PEAK_THRESHOLD) / (1.0 - EXCEPTIONAL_PEAK_THRESHOLD)
		));
		if (exceptionalBlend > 0.0) {
			double exceptionalPeak = lerp(range.exceptionalPeakMin(), range.exceptionalPeakMax(), continental01);
			elevation = lerp(elevation, exceptionalPeak, exceptionalBlend);
		}

		double valleyStrength = valleyRidge01 * profile.valleyScale() * settings.valleyScale()
			* (1.0 - mountainFactor * VALLEY_MOUNTAIN_PROTECTION);
		elevation -= valleyStrength * settings.maxValleyCarve();

		double detail = detailRaw * profile.roughness() * settings.roughnessScale() * settings.maxDetailAmplitude();
		elevation += detail;

		double minSafeElevation = range.seaLevel() - settings.maxValleyCarve();
		elevation = clamp(elevation, minSafeElevation, range.absoluteTerrainMax());

		return new ProvinceElevation(elevation, mountainFactor, detail);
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
