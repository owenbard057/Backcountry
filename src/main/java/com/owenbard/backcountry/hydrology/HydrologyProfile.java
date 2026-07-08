package com.owenbard.backcountry.hydrology;

public record HydrologyProfile(
	String riverCharacter,
	String lakeCharacter,
	boolean waterfallsAllowed
) {
}