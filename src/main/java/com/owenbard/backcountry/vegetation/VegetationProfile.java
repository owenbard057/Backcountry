package com.owenbard.backcountry.vegetation;

import java.util.List;

public record VegetationProfile(
	String forestCharacter,
	List<String> canopyElements,
	List<String> groundCover
) {
	public VegetationProfile {
		canopyElements = List.copyOf(canopyElements);
		groundCover = List.copyOf(groundCover);
	}
}