package com.owenbard.backcountry_wilds.vegetation;

/**
 * A vanilla Minecraft tree species Backcountry composes forests from, per the design
 * philosophy's vegetation guidance: reuse Minecraft's existing tree types in new densities,
 * placements, and mixes rather than adding new block content.
 *
 * <p>Lives in the parent {@code vegetation} package (not {@code vegetation.engine}) because both
 * {@link VegetationProfile} (a province's declared species identity) and the Vegetation Engine's
 * sampling result reference it -- the same reason {@code ClimateBand} lives in the parent
 * {@code climate} package instead of {@code climate.engine}.
 *
 * <p>This list is deliberately small and alpine/temperate-mountain-flavored, matching Granite
 * Highlands -- the only province built so far. Per the "Extensibility" design pillar, later
 * provinces (tropical, desert, wetland) should add species here rather than forcing changes to
 * how the engine blends them.
 */
public enum TreeSpecies {
	OAK,
	BIRCH,
	DARK_OAK,
	SPRUCE,
    JUNGLE,
	/** No tree here -- open ground, water, or above the treeline. */
	NONE
}
