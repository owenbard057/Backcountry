package com.owenbard.backcountry_wilds.vegetation;

import java.util.List;
import java.util.Objects;

/**
 * A province's declared vegetation identity: the descriptive character used for documentation
 * and flavor ({@code forestCharacter}, {@code canopyElements}, {@code groundCover}), plus the
 * concrete numeric/species knobs the Vegetation Engine actually consumes -- the same split
 * {@code TerrainProfile} and {@code ClimateProfile} use between prose and real data.
 *
 * <p>Only two species are declared per province, not one per elevation zone, because the design
 * philosophy's own elevation-based vegetation section describes the mid-elevation zone as a
 * <i>mixing</i> zone between the lowland broadleaf character and the upper conifer character --
 * not a third independent species set. The Vegetation Engine blends {@code lowlandSpecies} and
 * {@code signatureConifer} together across the mid-elevation band rather than needing a third
 * declared species. Birch is treated as a near-universal secondary mixing species across zones
 * (it appears in nearly every elevation zone the design doc describes) and is handled by the
 * engine directly rather than declared per province.
 *
 * @param forestCharacter    prose description of this province's forest identity.
 * @param canopyElements     prose list of canopy-defining elements, for documentation/flavor.
 * @param groundCover        prose list of ground-cover elements, for documentation/flavor.
 * @param lowlandSpecies     the dominant broadleaf character at this province's lowest forested
 *                           elevations (design doc: "Low Elevations... Oak, Birch, Dark Oak").
 * @param signatureConifer   the conifer that comes to dominate from upper montane through
 *                           subalpine (design doc: "Upper Montane Forest... Spruce").
 * @param baselineCanopyDensity 0-1, this province's characteristic canopy closure before
 *                           elevation, moisture, and exposure modulation are applied.
 */
public record VegetationProfile(
	String forestCharacter,
	List<String> canopyElements,
	List<String> groundCover,
	TreeSpecies lowlandSpecies,
	TreeSpecies signatureConifer,
	double baselineCanopyDensity
) {
	public VegetationProfile {
		canopyElements = List.copyOf(canopyElements);
		groundCover = List.copyOf(groundCover);
		Objects.requireNonNull(lowlandSpecies, "lowlandSpecies");
		Objects.requireNonNull(signatureConifer, "signatureConifer");
		if (baselineCanopyDensity < 0.0 || baselineCanopyDensity > 1.0) {
			throw new IllegalArgumentException("baselineCanopyDensity must be within [0.0, 1.0]: " + baselineCanopyDensity);
		}
	}
}
