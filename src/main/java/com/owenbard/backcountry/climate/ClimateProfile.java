package com.owenbard.backcountry.climate;

public record ClimateProfile(
	ClimateBand band,
	double temperature,
	double moisture,
	String transitionBehavior
) {
}