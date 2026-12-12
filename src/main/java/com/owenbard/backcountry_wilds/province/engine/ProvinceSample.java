package com.owenbard.backcountry_wilds.province.engine;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;

/**
 * The result of sampling the province placement grid at a single world position.
 *
 * <p>{@code primary} is always the closest governing province. Away from a boundary,
 * {@code primaryInfluence} approaches {@code 1.0} and {@code secondary} carries no practical
 * weight. Inside a transition zone, both provinces contribute, letting downstream systems --
 * terrain, climate, vegetation, surface -- blend their outputs instead of producing a hard edge.
 */
public record ProvinceSample(ProvinceDefinition primary, ProvinceDefinition secondary, double primaryInfluence, double distanceToBoundary) {
	public ProvinceSample {
		if (primaryInfluence < 0.0 || primaryInfluence > 1.0) {
			throw new IllegalArgumentException("primaryInfluence must be within [0.0, 1.0]: " + primaryInfluence);
		}
	}

	public double secondaryInfluence() {
		return 1.0 - primaryInfluence;
	}

	/** True only when a second province is actually contributing to this position. */
	public boolean inTransitionZone() {
		return primary != secondary && secondaryInfluence() > 0.0;
	}
}
