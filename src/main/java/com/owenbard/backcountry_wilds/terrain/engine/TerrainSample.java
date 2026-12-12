package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;

/**
 * The result of sampling the terrain engine at a single world column.
 *
 * <p>The individual noise contributions ({@code continental}, {@code mountainFactor},
 * {@code valleyFactor}, {@code detail}) are included for debugging, tuning, and logging -- not
 * because downstream systems need them. Most callers only need {@code elevation}.
 */
public record TerrainSample(
	int elevation,
	double continental,
	double mountainFactor,
	double valleyFactor,
	double detail,
	ProvinceDefinition primaryProvince,
	ProvinceDefinition secondaryProvince,
	double primaryInfluence,
	double preciseElevation
) {
}
