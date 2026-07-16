package com.owenbard.backcountry.core;

import com.owenbard.backcountry.Backcountry;
import com.owenbard.backcountry.climate.engine.ClimateEngine;
import com.owenbard.backcountry.climate.engine.ClimateSample;
import com.owenbard.backcountry.province.ProvinceRegistry;
import com.owenbard.backcountry.province.engine.ProvinceEngine;
import com.owenbard.backcountry.terrain.engine.TerrainEngine;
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

	/**
	 * No real Minecraft world exists yet at mod-init time, so this seed is only used to prove
	 * the province, terrain, and climate engines place, shape, and blend provinces correctly at
	 * startup; it is not tied to any save. Once these engines hook into real world generation,
	 * that hook should build its own {@link ProvinceEngine} (and the {@link TerrainEngine} and
	 * {@link ClimateEngine} built from it) from the real world seed instead of reading this one.
	 */
	private static final long DIAGNOSTIC_SEED = 0L;

	private static ProvinceEngine diagnosticProvinceEngine;
	private static TerrainEngine diagnosticTerrainEngine;
	private static ClimateEngine diagnosticClimateEngine;

	private BackcountryCore() {
	}

	public static void initialize() {
		ProvinceRegistry.bootstrap();
		diagnosticProvinceEngine = ProvinceEngine.fromRegistry(DIAGNOSTIC_SEED);
		diagnosticTerrainEngine = TerrainEngine.fromProvinceEngine(diagnosticProvinceEngine);
		diagnosticClimateEngine = ClimateEngine.fromTerrainEngine(diagnosticTerrainEngine);

		Backcountry.LOGGER.info(
			"Backcountry initialized with {} province definition(s) across {} planned generation layer(s).",
			ProvinceRegistry.all().size(),
			LAYERS.size()
		);
		Backcountry.LOGGER.info(
			"Province engine placement grid ready ({}-block cells, {}-block transition zones). Diagnostic sample at 0,0: {}.",
			(long) diagnosticProvinceEngine.settings().cellSize(),
			(long) diagnosticProvinceEngine.settings().transitionWidth(),
			diagnosticProvinceEngine.describeAt(0, 0)
		);
		Backcountry.LOGGER.info(
			"Terrain engine ready. Diagnostic elevation samples -- (0,0): {}, (10000,0): {}, (0,10000): {}.",
			diagnosticTerrainEngine.elevationAt(0, 0),
			diagnosticTerrainEngine.elevationAt(10_000, 0),
			diagnosticTerrainEngine.elevationAt(0, 10_000)
		);
		ClimateSample diagnosticClimateSample = diagnosticClimateEngine.sampleAt(0, 0);
		Backcountry.LOGGER.info(
			"Climate engine ready. Diagnostic sample at 0,0: temperature={}, moisture={}, band={}, dominant province={}.",
			round(diagnosticClimateSample.temperature()),
			round(diagnosticClimateSample.moisture()),
			diagnosticClimateSample.band(),
			diagnosticClimateSample.dominantProvince().name()
		);
	}

	private static double round(double value) {
		return Math.round(value * 1000.0) / 1000.0;
	}

	public static List<BackcountryLayer> layers() {
		return LAYERS;
	}

	/**
	 * The diagnostic-seed engine created at mod init. Useful for early testing before any real
	 * world exists, but not bound to a player's save -- see {@link #DIAGNOSTIC_SEED}.
	 */
	public static ProvinceEngine diagnosticProvinceEngine() {
		return diagnosticProvinceEngine;
	}

	/**
	 * The diagnostic-seed terrain engine created at mod init, built on top of
	 * {@link #diagnosticProvinceEngine()}. Same caveat as that engine -- not bound to a
	 * player's save.
	 */
	public static TerrainEngine diagnosticTerrainEngine() {
		return diagnosticTerrainEngine;
	}

	/**
	 * The diagnostic-seed climate engine created at mod init, built on top of
	 * {@link #diagnosticTerrainEngine()}. Same caveat as that engine -- not bound to a player's
	 * save.
	 */
	public static ClimateEngine diagnosticClimateEngine() {
		return diagnosticClimateEngine;
	}
}