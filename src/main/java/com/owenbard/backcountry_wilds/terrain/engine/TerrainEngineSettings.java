package com.owenbard.backcountry_wilds.terrain.engine;

/**
 * Tunable shaping parameters for the {@link TerrainEngine}, kept in one configuration record
 * instead of scattered constants -- the same data-driven approach used by
 * {@code ProvinceEngineSettings}, and a direct match for the "TerrainSettings" configuration
 * class described in the project's design philosophy (Mountain Scale, Province Scale, Valley
 * Scale).
 *
 * <p>These are global multipliers/wavelengths applied across every province. Each province's own
 * {@code TerrainProfile} (elevation range, roughness, valley character) still shapes its own
 * terrain on top of these -- the two combine multiplicatively, so a province with a low
 * {@code TerrainProfile.roughness()} stays smoother than average even if {@link #roughnessScale()}
 * is turned up globally.
 *
 * @param mountainScale        global multiplier on how strongly ridge noise pushes terrain
 *                             toward peak height.
 * @param valleyScale          global multiplier on how deeply valley corridors carve into terrain.
 * @param roughnessScale       global multiplier on fine surface detail/roughness.
 * @param continentalWavelength wavelength, in blocks, of the broad landmass noise deciding which
 *                             large regions trend toward highland vs. lowland.
 * @param ridgeWavelength      wavelength, in blocks, of the noise that places mountain ranges
 *                             and ridgelines.
 * @param valleyWavelength     wavelength, in blocks, of the noise that places valley / basic
 *                             river corridors.
 * @param detailWavelength     wavelength, in blocks, of the fine detail/roughness noise.
 * @param foothillOffset       blocks above a province's sea level for baseline foothill terrain
 *                             -- rolling approach country before real mountains begin.
 * @param maxValleyCarve       maximum depth, in blocks, a fully-developed valley corridor can
 *                             cut into terrain, before per-province and global valley scale are
 *                             applied.
 * @param maxDetailAmplitude   maximum height, in blocks, of fine surface roughness, before
 *                             per-province and global roughness scale are applied.
 */
public record TerrainEngineSettings(
	double mountainScale,
	double valleyScale,
	double roughnessScale,
	double continentalWavelength,
	double ridgeWavelength,
	double valleyWavelength,
	double detailWavelength,
	double foothillOffset,
	double maxValleyCarve,
	double maxDetailAmplitude
) {
	public TerrainEngineSettings {
		requirePositive(continentalWavelength, "continentalWavelength");
		requirePositive(ridgeWavelength, "ridgeWavelength");
		requirePositive(valleyWavelength, "valleyWavelength");
		requirePositive(detailWavelength, "detailWavelength");
		requireNonNegative(mountainScale, "mountainScale");
		requireNonNegative(valleyScale, "valleyScale");
		requireNonNegative(roughnessScale, "roughnessScale");
		requireNonNegative(foothillOffset, "foothillOffset");
		requireNonNegative(maxValleyCarve, "maxValleyCarve");
		requireNonNegative(maxDetailAmplitude, "maxDetailAmplitude");
	}

	private static void requirePositive(double value, String name) {
		if (value <= 0.0) {
			throw new IllegalArgumentException(name + " must be positive: " + value);
		}
	}

	private static void requireNonNegative(double value, String name) {
		if (value < 0.0) {
			throw new IllegalArgumentException(name + " must not be negative: " + value);
		}
	}

	/** Alpha-era defaults, tuned for Granite Highlands-scale mountains with long approaches. */
	public static TerrainEngineSettings alphaDefaults() {
		return new TerrainEngineSettings(
			1.0, 1.0, 1.0,
			8_000.0, 2_200.0, 1_600.0, 60.0,
			40.0, 70.0, 10.0
		);
	}
}
