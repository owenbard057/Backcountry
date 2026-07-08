package com.owenbard.backcountry.terrain;

public record TerrainProfile(
	ElevationRange elevationRange,
	double roughness,
	double valleyScale,
	String prominenceGoal
) {
}