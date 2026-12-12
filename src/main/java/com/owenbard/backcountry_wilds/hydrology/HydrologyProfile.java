package com.owenbard.backcountry_wilds.hydrology;

public record HydrologyProfile(
	String riverCharacter,
	String lakeCharacter,
	boolean waterfallsAllowed
) {
}