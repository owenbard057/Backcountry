package com.owenbard.backcountry_wilds.vegetation.engine;

/**
 * The dominant ground-layer archetype at a position, categorical like {@code ClimateBand} or
 * {@code WaterFeatureType} rather than a continuous quantity -- see {@link VegetationEngine} for
 * why categorical values use the dominant province instead of being blended across a boundary.
 *
 * <p>Deliberately not gated to any particular province, biome, or elevation zone the way vanilla
 * Minecraft ties certain ground cover to specific biomes (bushes to jungle/jungle edge, for
 * example). {@link #SHRUBLAND} can appear anywhere the underlying understory signal is strong
 * enough -- including inside {@link VegetationZone#ALPINE} -- because the design direction was
 * explicit that this kind of undergrowth should read as realistic wherever conditions support
 * it, not as a hard-coded biome feature.
 */
public enum GroundCoverType {
	/** Beneath a closed-enough canopy: podzol, moss, leaf litter, fallen logs, fern understory. */
	FOREST_FLOOR,
	/** Open canopy with strong shrub/bush/fern presence -- the "bushes spread more freely" case. */
	SHRUBLAND,
	/** Open ground dominated by a coherent wildflower community (see {@link WildflowerSpecies}). */
	WILDFLOWER_MEADOW,
	/** Open grassy ground without a dominant wildflower community. */
	GRASS_MEADOW,
	/** Above the treeline: grass patches, moss, lichen, and scattered low shrubs. */
	ALPINE_TUNDRA,
	/** Exposed rock, talus, or scree with minimal vegetation. */
	BARE_ROCK,
	/** Marsh/bog ground cover, deferred to a province's own declared {@code ClimateBand.WETLAND}. */
	WETLAND,
	/** This position is open water (river, creek, lake, alpine lake, or ocean) -- no terrestrial vegetation. */
	WATER
}
