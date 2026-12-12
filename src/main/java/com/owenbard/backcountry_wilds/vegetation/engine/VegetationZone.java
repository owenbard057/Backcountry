package com.owenbard.backcountry_wilds.vegetation.engine;

/**
 * The five-level elevation vegetation ladder described in the design philosophy's
 * "Elevation-Based Vegetation" section: vegetation should gradually change with elevation
 * rather than ending abruptly, passing through low, mixed, upper montane, subalpine, and alpine
 * character as a mountain rises.
 *
 * <p>{@link #SUBALPINE} and {@link #ALPINE} are not classified independently here -- they mirror
 * whatever {@code ClimateEngine} already decided from temperature (see
 * {@link VegetationEngine#sampleAt}), the same way {@code ClimateEngine} itself overrides a
 * province's declared band when it's cold enough. This keeps vegetation and climate from ever
 * disagreeing about where the treeline sits.
 */
public enum VegetationZone {
	/** Dense deciduous forest, larger shrubs, tall grass, wildflowers, frequent rivers/wetlands. */
	LOWLAND,
	/** Mixed forest -- lowland broadleaf character blending toward the province's conifer signature. */
	MID_ELEVATION,
	/** Conifer-dominant, more open, with granite outcrops and meadows becoming common. */
	UPPER_MONTANE,
	/** Tree density drops significantly; small isolated conifer clusters, wide meadows, exposed rock. */
	SUBALPINE,
	/** Above the treeline; forests disappear almost entirely except rare, exceptional stunted trees. */
	ALPINE
}
