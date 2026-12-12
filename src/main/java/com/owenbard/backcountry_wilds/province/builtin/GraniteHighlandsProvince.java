package com.owenbard.backcountry_wilds.province.builtin;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.ClimateBand;
import com.owenbard.backcountry_wilds.climate.ClimateProfile;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.province.ProvinceIdentity;
import com.owenbard.backcountry_wilds.surface.BlockPaletteEntry;
import com.owenbard.backcountry_wilds.surface.SurfacePalette;
import com.owenbard.backcountry_wilds.terrain.ElevationRange;
import com.owenbard.backcountry_wilds.terrain.TerrainProfile;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import com.owenbard.backcountry_wilds.vegetation.VegetationProfile;
import java.util.ArrayList;
import java.util.List;

public final class GraniteHighlandsProvince {
	private GraniteHighlandsProvince() {
	}

	public static ProvinceDefinition create() {
		ProvinceTuning tuning = ProvinceTuning.load();
		List<BlockPaletteEntry> graniteBlocks = new ArrayList<>();
		graniteBlocks.add(new BlockPaletteEntry("minecraft:stone", "primary cool-gray mass"));
		graniteBlocks.add(new BlockPaletteEntry("minecraft:andesite", "subtle weathered variation"));
		graniteBlocks.add(new BlockPaletteEntry("minecraft:tuff", "deep weathered fractures"));
		graniteBlocks.add(new BlockPaletteEntry("minecraft:gravel", "talus, scree, and stream edges"));
		graniteBlocks.add(new BlockPaletteEntry("minecraft:moss_block", "wet cracks and forest floor accents"));

		return new ProvinceDefinition(
			Backcountry.id("granite_highlands"),
			"Granite Highlands",
			new ProvinceIdentity(
				"Massive pale-stone wilderness with long forested approaches, glacial valleys, cliffs, domes, waterfalls, and alpine basins.",
				List.of("Yosemite National Park", "Kings Canyon National Park", "Sequoia National Park", "Inyo National Forest"),
				List.of("Granite domes", "U-shaped valleys", "High waterfalls", "Alpine lakes", "Giant sequoia groves"),
				List.of("Scale before spectacle", "Visual authenticity over literal block names", "Perfect one province before creating ten")
			),
			new TerrainProfile(
				tuning.elevations(),
				tuning.roughness(),
				tuning.valleyScale(),
                "Prominence should come from long approaches, valley relief, and coherent mountain structure.",
                com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS,tuning.detailProfile(),null,tuning.advancedProfile()
			),
			new ClimateProfile(
				ClimateBand.TEMPERATE_MONTANE,
				tuning.temperature(),
				tuning.moisture(),
				"Cooler, thinner, and more exposed with elevation rather than an abrupt biome border."
			),
			new HydrologyProfile(
				"Headwater streams gather into steep river corridors through glacial valleys.",
				"Alpine lakes and tarns should feel earned after a climb.",
				true
			),
			new VegetationProfile(
				"Conifer forests open gradually into subalpine meadows and sparse alpine terrain.",
				List.of("spruce", "pine-shaped spruce variants", "giant sequoia-inspired groves"),
				List.of("fern patches", "moss", "coarse dirt", "fallen logs", "wildflowers"),
				TreeSpecies.OAK,
				TreeSpecies.SPRUCE,
				tuning.canopy()
			),
			new SurfacePalette(
				"Pale Sierra granite impression using Minecraft's existing stone palette.",
				graniteBlocks,
				"Do not default to the vanilla Granite block just because of its name."
			),
			new FeatureGenerationPlan(
				List.of("hidden alpine lake", "scenic overlook", "remote granite basin", "waterfall headwall"),
				List.of("boulder fields", "talus slopes", "fallen trees", "springs")
			)
		);
	}
}
