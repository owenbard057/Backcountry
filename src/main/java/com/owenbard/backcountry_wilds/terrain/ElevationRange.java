package com.owenbard.backcountry_wilds.terrain;

public record ElevationRange(
	int seaLevel,
	int typicalMajorPeakMin,
	int typicalMajorPeakMax,
	int exceptionalPeakMin,
	int exceptionalPeakMax,
	int absoluteTerrainMax
) {
}