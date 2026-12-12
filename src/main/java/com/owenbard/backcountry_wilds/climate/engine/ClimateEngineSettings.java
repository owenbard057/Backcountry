package com.owenbard.backcountry_wilds.climate.engine;

/**
 * Tunable shaping parameters for the {@link ClimateEngine}, kept in one configuration record
 * instead of scattered constants -- the same data-driven approach used by
 * {@code ProvinceEngineSettings} and {@code TerrainEngineSettings}. The design philosophy calls
 * out "climate values" and "transition behavior" by name as things that belong in configurable
 * data rather than hardcoded values, which is exactly what this is.
 *
 * @param lapseStrength         how much temperature falls, on the 0-1 scale, between a
 *                              province's sea level and its absolute maximum terrain elevation
 *                              -- the mountain-altitude equivalent of a real-world lapse rate.
 * @param windExposureStrength  extra cooling applied on exposed mountainous terrain
 *                              ({@code TerrainSample.mountainFactor()}), beyond what elevation
 *                              alone accounts for.
 * @param valleyMoistureBonus   extra moisture in valley corridors
 *                              ({@code TerrainSample.valleyFactor()}), representing collected
 *                              fog, streams, and shelter from drying wind.
 * @param ridgeDrynessStrength  moisture lost on exposed mountainous terrain, mirroring
 *                              {@code windExposureStrength} for temperature.
 * @param regionalTemperatureWavelength wavelength, in blocks, of the broad regional noise that
 *                              gives two spots at the same elevation in the same province a
 *                              slightly different temperature, representing weather-pattern-like
 *                              variation rather than a perfectly mechanical elevation lapse.
 * @param regionalMoistureWavelength wavelength, in blocks, of the equivalent regional moisture
 *                              noise. Deliberately a different wavelength than temperature's so
 *                              the two fields don't visibly correlate.
 * @param regionalVariationStrength amplitude of both regional noise fields' contribution to
 *                              their respective value.
 * @param alpineTemperatureThreshold at or below this computed temperature, a position reads as
 *                              {@code ClimateBand.ALPINE} regardless of which province it's in --
 *                              real mountains get cold at the top no matter the surrounding
 *                              climate.
 * @param subalpineTemperatureThreshold at or below this computed temperature (but above the
 *                              alpine threshold), a position reads as
 *                              {@code ClimateBand.SUBALPINE}.
 */
public record ClimateEngineSettings(
	double lapseStrength,
	double windExposureStrength,
	double valleyMoistureBonus,
	double ridgeDrynessStrength,
	double regionalTemperatureWavelength,
	double regionalMoistureWavelength,
	double regionalVariationStrength,
	double alpineTemperatureThreshold,
	double subalpineTemperatureThreshold
) {
	public ClimateEngineSettings {
		requirePositive(regionalTemperatureWavelength, "regionalTemperatureWavelength");
		requirePositive(regionalMoistureWavelength, "regionalMoistureWavelength");
		requireNonNegative(lapseStrength, "lapseStrength");
		requireNonNegative(windExposureStrength, "windExposureStrength");
		requireNonNegative(valleyMoistureBonus, "valleyMoistureBonus");
		requireNonNegative(ridgeDrynessStrength, "ridgeDrynessStrength");
		requireNonNegative(regionalVariationStrength, "regionalVariationStrength");
		if (alpineTemperatureThreshold > subalpineTemperatureThreshold) {
			throw new IllegalArgumentException(
				"alpineTemperatureThreshold (" + alpineTemperatureThreshold + ") must not exceed subalpineTemperatureThreshold (" + subalpineTemperatureThreshold + ")"
			);
		}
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

	/** Alpha-era defaults, tuned so a single mountainous province already shows believable low-to-alpine zonation on its own. */
	public static ClimateEngineSettings alphaDefaults() {
		return new ClimateEngineSettings(
			0.65, 0.06,
			0.20, 0.15,
			6_000.0, 5_000.0, 0.08,
			0.24, 0.35
		);
	}
}
