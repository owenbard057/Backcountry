package com.owenbard.backcountry_wilds.vegetation.engine;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;

/**
 * The result of sampling the vegetation engine at a single world column.
 *
 * @param zone                 the elevation vegetation zone at this position -- see
 *                             {@link VegetationZone}.
 * @param canopyDensity        0-1, tree canopy coverage/closure. {@code 0} means no trees at
 *                             all (open ground or water); values near {@code 1} mean a closed,
 *                             old-growth-style canopy.
 * @param primarySpecies       the dominant tree species in the canopy at this position.
 *                             {@code TreeSpecies.NONE} whenever {@code canopyDensity} is 0.
 * @param secondarySpecies     the secondary tree species mixed into the canopy, or
 *                             {@code TreeSpecies.NONE} where there isn't a meaningful second
 *                             species (e.g. isolated subalpine clusters).
 * @param primarySpeciesShare  0-1, the share of the canopy attributable to
 *                             {@code primarySpecies} versus {@code secondarySpecies}.
 *                             Meaningless when both species are {@code NONE}.
 * @param understoryDensity    0-1, density of the shrub/fern/bush/moss ground layer, tracked
 *                             independently of {@code canopyDensity} -- per the design
 *                             direction, this can be substantial even where there's no canopy
 *                             at all (open meadow shrubland) or light even under a dense
 *                             canopy.
 * @param groundCover          the dominant ground-layer archetype at this position -- see
 *                             {@link GroundCoverType}.
 * @param dominantWildflower   the dominant species of a wildflower community, or
 *                             {@code WildflowerSpecies.NONE} unless {@code groundCover} is
 *                             {@code WILDFLOWER_MEADOW}.
 * @param secondaryWildflower  the secondary species mixed into a wildflower community, or
 *                             {@code WildflowerSpecies.NONE} unless {@code groundCover} is
 *                             {@code WILDFLOWER_MEADOW}.
 * @param dominantProvince     the most-influential province at this position, included for
 *                             debugging, tuning, and logging.
 */
public record VegetationSample(
	VegetationZone zone,
	double canopyDensity,
	TreeSpecies primarySpecies,
	TreeSpecies secondarySpecies,
	double primarySpeciesShare,
	double understoryDensity,
	GroundCoverType groundCover,
	WildflowerSpecies dominantWildflower,
	WildflowerSpecies secondaryWildflower,
	ProvinceDefinition dominantProvince
) {
	/** {@code true} if any tree canopy grows at this position at all. */
	public boolean isForested() {
		return canopyDensity > 0.0;
	}

	/** {@code true} if this position is open water, with no terrestrial vegetation. */
	public boolean isWater() {
		return groundCover == GroundCoverType.WATER;
	}
}
