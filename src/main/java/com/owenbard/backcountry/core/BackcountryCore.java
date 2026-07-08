package com.owenbard.backcountry.core;

import com.owenbard.backcountry.Backcountry;
import com.owenbard.backcountry.province.ProvinceRegistry;
import java.util.List;

public final class BackcountryCore {
	private static final List<BackcountryLayer> LAYERS = List.of(
		BackcountryLayer.CORE,
		BackcountryLayer.PROVINCE,
		BackcountryLayer.TERRAIN,
		BackcountryLayer.CLIMATE,
		BackcountryLayer.HYDROLOGY,
		BackcountryLayer.VEGETATION,
		BackcountryLayer.FEATURE_GENERATION,
		BackcountryLayer.SURFACE_DECORATION
	);

	private BackcountryCore() {
	}

	public static void initialize() {
		ProvinceRegistry.bootstrap();
		Backcountry.LOGGER.info(
			"Backcountry initialized with {} province definition(s) across {} planned generation layer(s).",
			ProvinceRegistry.all().size(),
			LAYERS.size()
		);
	}

	public static List<BackcountryLayer> layers() {
		return LAYERS;
	}
}