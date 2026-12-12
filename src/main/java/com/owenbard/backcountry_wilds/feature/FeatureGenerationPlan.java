package com.owenbard.backcountry_wilds.feature;

import java.util.List;

public record FeatureGenerationPlan(
	List<String> landmarks,
	List<String> microDetails
) {
	public FeatureGenerationPlan {
		landmarks = List.copyOf(landmarks);
		microDetails = List.copyOf(microDetails);
	}
}