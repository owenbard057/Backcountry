package com.owenbard.backcountry_wilds.climate;

public record ClimateProfile(
	ClimateBand band,
	double temperature,
	double moisture,
	String transitionBehavior
) {
}