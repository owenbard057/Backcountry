package com.owenbard.backcountry_wilds.climate.engine;

import com.owenbard.backcountry_wilds.climate.ClimateBand;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;

/**
 * The result of sampling the climate engine at a single world column.
 *
 * @param temperature       0-1 normalized, matching {@code ClimateProfile.temperature()}'s scale.
 * @param moisture          0-1 normalized, matching {@code ClimateProfile.moisture()}'s scale.
 * @param band              the classified climate band at this exact position -- not
 *                          necessarily the same as the dominant province's own declared band;
 *                          see {@link ClimateEngine} for when and why it can differ.
 * @param dominantProvince  the most-influential province at this position, included for
 *                          debugging, tuning, and logging.
 */
public record ClimateSample(
	double temperature,
	double moisture,
	ClimateBand band,
	ProvinceDefinition dominantProvince
) {
}
