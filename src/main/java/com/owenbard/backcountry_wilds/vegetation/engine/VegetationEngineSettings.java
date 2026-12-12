package com.owenbard.backcountry_wilds.vegetation.engine;

/**
 * Tunable shaping parameters for the {@link VegetationEngine}, kept in one configuration record
 * instead of scattered constants -- the same data-driven approach used by the other four
 * engines' settings records. The design philosophy calls out "tree density" and "vegetation
 * composition" by name as things that belong in configurable data rather than hardcoded values.
 *
 * @param lowlandElevationCeiling  elevation fraction (relative to the dominant province's own
 *                                 elevation range, matching how {@code ClimateEngine} and
 *                                 {@code HydrologyEngine} scale their own elevation-relative
 *                                 thresholds) below which a position reads as
 *                                 {@link VegetationZone#LOWLAND}.
 * @param midElevationCeiling      elevation fraction below which (but above
 *                                 {@code lowlandElevationCeiling}) a position reads as
 *                                 {@link VegetationZone#MID_ELEVATION}; above this, it's
 *                                 {@link VegetationZone#UPPER_MONTANE} -- unless
 *                                 {@code ClimateEngine} has already classified it colder, per
 *                                 {@link VegetationZone}'s docs.
 * @param midElevationCanopyMultiplier multiplier on a province's baseline canopy density in the
 *                                 mid-elevation band. Lowland itself uses a fixed {@code 1.0}
 *                                 multiplier -- a province's declared baseline density
 *                                 <em>is</em> its lowland character.
 * @param upperMontaneCanopyMultiplier multiplier on baseline canopy density in the upper montane
 *                                 band, per the design doc's "forests become more open with
 *                                 wider spacing" description.
 * @param subalpineCanopyMultiplier multiplier on baseline canopy density in the subalpine band,
 *                                 before {@code subalpineClusterThreshold} patchiness is applied
 *                                 on top.
 * @param moistureCanopyStrength   how much {@code ClimateSample.moisture()} shifts canopy
 *                                 density up (wet) or down (dry) from its zone baseline.
 * @param mountainExposureCanopyPenalty how much {@code TerrainSample.mountainFactor()} thins
 *                                 canopy on exposed, rocky terrain -- granite outcrops with few
 *                                 trees even within an otherwise forested zone.
 * @param canopyPatchWavelength    wavelength, in blocks, of the noise field creating natural
 *                                 canopy patchiness -- old growth, young growth, and small
 *                                 clearings within an otherwise uniform forest.
 * @param canopyPatchStrength      amplitude of that patchiness on top of the baseline canopy
 *                                 density.
 * @param subalpineClusterThreshold fraction of {@code treeClusterWavelength} noise, at or above
 *                                 which a subalpine position sits inside one of the "small
 *                                 clusters of spruce" the design doc describes, rather than
 *                                 open meadow between clusters.
 * @param treeClusterWavelength    wavelength, in blocks, of the noise field used for both
 *                                 subalpine tree clustering and the alpine stunted-tree
 *                                 exception below -- shared because both represent the same
 *                                 kind of isolated, exceptional tree pocket at different
 *                                 severities.
 * @param alpineStuntedTreeThreshold fraction of {@code treeClusterWavelength} noise, at or above
 *                                 which an alpine position gets the rare "isolated, stunted
 *                                 tree under exceptional conditions" the design doc allows for
 *                                 -- deliberately a much higher bar than
 *                                 {@code subalpineClusterThreshold} so it stays rare.
 * @param alpineStuntedTreeCanopy  the (small) canopy density assigned when the alpine stunted
 *                                 tree exception triggers.
 * @param understoryBaseline       baseline density (0-1) of the shrub/fern/bush/moss ground
 *                                 layer, before zone, moisture, and patch modulation.
 * @param alpineUnderstoryMultiplier multiplier on understory density above the treeline --
 *                                 reduced but deliberately not zero, matching the design doc's
 *                                 "small shrubs... wildflowers... lichen-like vegetation" for
 *                                 the alpine zone. Every other zone uses a fixed {@code 1.0}
 *                                 multiplier: per the design direction, this ground layer isn't
 *                                 gated to a particular zone or province the way vanilla
 *                                 Minecraft ties it to specific biomes.
 * @param understoryMoistureStrength how much {@code ClimateSample.moisture()} adds to
 *                                 understory density.
 * @param understoryPatchWavelength wavelength, in blocks, of the noise field clustering
 *                                 shrubs/ferns/bushes into "communities" rather than scattering
 *                                 them individually, per the design doc's wildflower/shrub
 *                                 placement guidance.
 * @param understoryPatchStrength  how strongly patch noise can swing understory density above
 *                                 or below its baseline (as a multiplier range, so {@code 0.6}
 *                                 means a factor between {@code 0.4x} and {@code 1.6x}).
 * @param understoryOutlierWavelength wavelength, in blocks, of a separate, much finer noise
 *                                 field producing the "outliers that spawn randomly" the design
 *                                 doc calls for outside the main patches.
 * @param understoryOutlierThreshold fraction of outlier noise at or above which an isolated
 *                                 outlier is placed regardless of the patch signal.
 * @param understoryOutlierBoost   minimum understory density guaranteed when an outlier
 *                                 triggers.
 * @param forestFloorCanopyThreshold canopy density at or above which ground cover reads as
 *                                 {@code FOREST_FLOOR}.
 * @param shrublandUnderstoryThreshold understory density at or above which (with canopy below
 *                                 {@code forestFloorCanopyThreshold}) ground cover reads as
 *                                 {@code SHRUBLAND}.
 * @param meadowWavelength         wavelength, in blocks, of the noise field deciding, in an
 *                                 otherwise low-canopy/low-understory area, whether ground
 *                                 reads as open meadow or bare rock.
 * @param meadowThreshold          fraction of that noise at or above which a low-canopy,
 *                                 low-understory position reads as meadow rather than bare
 *                                 rock.
 * @param wildflowerMoistureThreshold {@code ClimateSample.moisture()} at or above which a
 *                                 meadow reads as {@code WILDFLOWER_MEADOW} rather than plain
 *                                 {@code GRASS_MEADOW}.
 * @param wildflowerPatchSize      size, in blocks, of one wildflower "community" patch -- the
 *                                 area that shares the same dominant and secondary species, per
 *                                 the design doc's guidance that flower fields should form
 *                                 large, coherent patches rather than flickering block to
 *                                 block.
 * @param lowlandPrimarySpeciesShare 0-1, the canopy share of the primary species versus the
 *                                 (fixed) secondary Birch companion at low elevations.
 * @param upperMontanePrimarySpeciesShare 0-1, the canopy share of the province's signature
 *                                 conifer versus sparse Birch at upper montane elevations.
 */
public record VegetationEngineSettings(
	double lowlandElevationCeiling,
	double midElevationCeiling,
	double midElevationCanopyMultiplier,
	double upperMontaneCanopyMultiplier,
	double subalpineCanopyMultiplier,
	double moistureCanopyStrength,
	double mountainExposureCanopyPenalty,
	double canopyPatchWavelength,
	double canopyPatchStrength,
	double subalpineClusterThreshold,
	double treeClusterWavelength,
	double alpineStuntedTreeThreshold,
	double alpineStuntedTreeCanopy,
	double understoryBaseline,
	double alpineUnderstoryMultiplier,
	double understoryMoistureStrength,
	double understoryPatchWavelength,
	double understoryPatchStrength,
	double understoryOutlierWavelength,
	double understoryOutlierThreshold,
	double understoryOutlierBoost,
	double forestFloorCanopyThreshold,
	double shrublandUnderstoryThreshold,
	double meadowWavelength,
	double meadowThreshold,
	double wildflowerMoistureThreshold,
	double wildflowerPatchSize,
	double lowlandPrimarySpeciesShare,
	double upperMontanePrimarySpeciesShare
) {
	public VegetationEngineSettings {
		requireUnitRange(lowlandElevationCeiling, "lowlandElevationCeiling");
		requireUnitRange(midElevationCeiling, "midElevationCeiling");
		if (lowlandElevationCeiling > midElevationCeiling) {
			throw new IllegalArgumentException(
				"lowlandElevationCeiling (" + lowlandElevationCeiling + ") must not exceed midElevationCeiling (" + midElevationCeiling + ")"
			);
		}
		requireNonNegative(midElevationCanopyMultiplier, "midElevationCanopyMultiplier");
		requireNonNegative(upperMontaneCanopyMultiplier, "upperMontaneCanopyMultiplier");
		requireNonNegative(subalpineCanopyMultiplier, "subalpineCanopyMultiplier");
		requireNonNegative(moistureCanopyStrength, "moistureCanopyStrength");
		requireNonNegative(mountainExposureCanopyPenalty, "mountainExposureCanopyPenalty");
		requirePositive(canopyPatchWavelength, "canopyPatchWavelength");
		requireNonNegative(canopyPatchStrength, "canopyPatchStrength");
		requireUnitRange(subalpineClusterThreshold, "subalpineClusterThreshold");
		requirePositive(treeClusterWavelength, "treeClusterWavelength");
		requireUnitRange(alpineStuntedTreeThreshold, "alpineStuntedTreeThreshold");
		requireUnitRange(alpineStuntedTreeCanopy, "alpineStuntedTreeCanopy");
		requireUnitRange(understoryBaseline, "understoryBaseline");
		requireNonNegative(alpineUnderstoryMultiplier, "alpineUnderstoryMultiplier");
		requireNonNegative(understoryMoistureStrength, "understoryMoistureStrength");
		requirePositive(understoryPatchWavelength, "understoryPatchWavelength");
		requireNonNegative(understoryPatchStrength, "understoryPatchStrength");
		requirePositive(understoryOutlierWavelength, "understoryOutlierWavelength");
		requireUnitRange(understoryOutlierThreshold, "understoryOutlierThreshold");
		requireUnitRange(understoryOutlierBoost, "understoryOutlierBoost");
		requireUnitRange(forestFloorCanopyThreshold, "forestFloorCanopyThreshold");
		requireUnitRange(shrublandUnderstoryThreshold, "shrublandUnderstoryThreshold");
		requirePositive(meadowWavelength, "meadowWavelength");
		requireUnitRange(meadowThreshold, "meadowThreshold");
		requireUnitRange(wildflowerMoistureThreshold, "wildflowerMoistureThreshold");
		requirePositive(wildflowerPatchSize, "wildflowerPatchSize");
		requireUnitRange(lowlandPrimarySpeciesShare, "lowlandPrimarySpeciesShare");
		requireUnitRange(upperMontanePrimarySpeciesShare, "upperMontanePrimarySpeciesShare");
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

	private static void requireUnitRange(double value, String name) {
		if (value < 0.0 || value > 1.0) {
			throw new IllegalArgumentException(name + " must be within [0.0, 1.0]: " + value);
		}
	}

	/** Alpha-era defaults, tuned so a single mountainous province already shows believable canopy/understory/meadow variety across its full elevation range. */
	public static VegetationEngineSettings alphaDefaults() {
		return new VegetationEngineSettings(
			0.17, 0.36,
			1.15, 0.80, 0.40,
			0.35, 0.40,
			220.0, 0.30,
			0.43, 160.0,
			0.64, 0.06,
			0.35, 0.50, 0.30,
			90.0, 0.60,
			24.0, 0.94, 0.50,
			0.45, 0.55,
			300.0, 0.50,
			0.50, 56.0,
			0.78, 0.88
		);
	}
}
