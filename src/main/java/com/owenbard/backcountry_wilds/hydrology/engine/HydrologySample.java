package com.owenbard.backcountry_wilds.hydrology.engine;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;

/**
 * The result of sampling the hydrology engine at a single world column.
 *
 * @param type                the water feature (if any) here.
 * @param surfaceElevation    the Y level water should sit at: sea level for {@code OCEAN}, an
 *                            approximated basin-fill level for {@code LAKE}/{@code ALPINE_LAKE},
 *                            or the terrain elevation itself for a flowing {@code RIVER}/
 *                            {@code CREEK} (flowing water follows the ground). Meaningless for
 *                            {@code NONE}.
 * @param waterfall           true if flowing water here plunges over a steep enough drop to read
 *                            as a waterfall. Always false for non-flowing types.
 * @param channelStrength     0-1 continuous signal behind the discrete classification -- how
 *                            developed a channel or basin this position is. Left in for tuning,
 *                            debugging, and any future system that wants variable-width rivers
 *                            or variable-depth lakes instead of a flat classification.
 * @param flowDirectionRadians the compass direction (radians, 0 = +X axis, increasing
 *                            counter-clockwise) water would flow away from this position. Only
 *                            meaningful for {@code RIVER}/{@code CREEK}.
 * @param dominantProvince    the most-influential province at this position, included for
 *                            debugging, tuning, and logging.
 */
public record HydrologySample(
	WaterFeatureType type,
	double surfaceElevation,
	boolean waterfall,
	double channelStrength,
	double flowDirectionRadians,
	ProvinceDefinition dominantProvince
) {
}
