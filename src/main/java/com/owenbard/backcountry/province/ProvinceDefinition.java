package com.owenbard.backcountry.province;

import com.owenbard.backcountry.climate.ClimateProfile;
import com.owenbard.backcountry.feature.FeatureGenerationPlan;
import com.owenbard.backcountry.hydrology.HydrologyProfile;
import com.owenbard.backcountry.surface.SurfacePalette;
import com.owenbard.backcountry.terrain.TerrainProfile;
import com.owenbard.backcountry.vegetation.VegetationProfile;
import net.minecraft.resources.Identifier;

public record ProvinceDefinition(
	Identifier id,
	String name,
	ProvinceIdentity identity,
	TerrainProfile terrain,
	ClimateProfile climate,
	HydrologyProfile hydrology,
	VegetationProfile vegetation,
	SurfacePalette surfacePalette,
	FeatureGenerationPlan features
) {
}