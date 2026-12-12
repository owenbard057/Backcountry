package com.owenbard.backcountry_wilds.core;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.climate.engine.ClimateEngine;
import com.owenbard.backcountry_wilds.climate.engine.ClimateSample;
import com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine;
import com.owenbard.backcountry_wilds.hydrology.engine.HydrologySample;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import com.owenbard.backcountry_wilds.vegetation.engine.VegetationEngine;
import com.owenbard.backcountry_wilds.vegetation.engine.VegetationSample;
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

	/** Seed for optional diagnostics outside a loaded world. */
	private static final long DIAGNOSTIC_SEED = 0L;

	private static final class Diagnostics {
		private static final ProvinceEngine PROVINCES = ProvinceEngine.fromRegistry(DIAGNOSTIC_SEED);
		private static final TerrainEngine TERRAIN = TerrainEngine.fromProvinceEngine(PROVINCES);
		private static final ClimateEngine CLIMATE = ClimateEngine.fromTerrainEngine(TERRAIN);
		private static final HydrologyEngine HYDROLOGY = HydrologyEngine.fromClimateEngine(CLIMATE);
		private static final VegetationEngine VEGETATION = VegetationEngine.fromHydrologyEngine(HYDROLOGY);
	}

	private BackcountryCore() {
	}

	public static void initialize() {
		ProvinceRegistry.bootstrap();
		Backcountry.LOGGER.info(
			"Backcountry initialized with {} province definition(s) across {} planned generation layer(s).",
			ProvinceRegistry.all().size(),
			LAYERS.size()
		);
		if (Boolean.getBoolean("backcountry_wilds.startupDiagnostics")) logDiagnostics();
	}

	private static void logDiagnostics() {
		var diagnosticProvinceEngine = diagnosticProvinceEngine();
		var diagnosticTerrainEngine = diagnosticTerrainEngine();
		var diagnosticClimateEngine = diagnosticClimateEngine();
		var diagnosticHydrologyEngine = diagnosticHydrologyEngine();
		var diagnosticVegetationEngine = diagnosticVegetationEngine();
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
		HydrologySample diagnosticHydrologySample = diagnosticHydrologyEngine.sampleAt(0, 0);
		Backcountry.LOGGER.info(
			"Hydrology engine ready. Diagnostic sample at 0,0: type={}, channelStrength={}, waterfall={}.",
			diagnosticHydrologySample.type(),
			round(diagnosticHydrologySample.channelStrength()),
			diagnosticHydrologySample.waterfall()
		);
		VegetationSample diagnosticVegetationSample = diagnosticVegetationEngine.sampleAt(0, 0);
		Backcountry.LOGGER.info(
			"Vegetation engine ready. Diagnostic sample at 0,0: zone={}, canopyDensity={}, primarySpecies={}, understoryDensity={}, groundCover={}.",
			diagnosticVegetationSample.zone(),
			round(diagnosticVegetationSample.canopyDensity()),
			diagnosticVegetationSample.primarySpecies(),
			round(diagnosticVegetationSample.understoryDensity()),
			diagnosticVegetationSample.groundCover()
		);
	}

	private static double round(double value) {
		return Math.round(value * 1000.0) / 1000.0;
	}

	public static List<BackcountryLayer> layers() {
		return LAYERS;
	}

	/**
	 * The diagnostic-seed engine created on demand. Useful for testing before any real
	 * world exists, but not bound to a player's save -- see {@link #DIAGNOSTIC_SEED}.
	 */
	public static ProvinceEngine diagnosticProvinceEngine() {
		return Diagnostics.PROVINCES;
	}

	/**
	 * The diagnostic-seed terrain engine built on top of
	 * {@link #diagnosticProvinceEngine()}. Same caveat as that engine -- not bound to a
	 * player's save.
	 */
	public static TerrainEngine diagnosticTerrainEngine() {
		return Diagnostics.TERRAIN;
	}

	/**
	 * The diagnostic-seed climate engine built on top of
	 * {@link #diagnosticTerrainEngine()}. Same caveat as that engine -- not bound to a player's
	 * save.
	 */
	public static ClimateEngine diagnosticClimateEngine() {
		return Diagnostics.CLIMATE;
	}

	/**
	 * The diagnostic-seed hydrology engine built on top of
	 * {@link #diagnosticClimateEngine()}. Same caveat as that engine -- not bound to a player's
	 * save.
	 */
	public static HydrologyEngine diagnosticHydrologyEngine() {
		return Diagnostics.HYDROLOGY;
	}

	/**
	 * The diagnostic-seed vegetation engine built on top of
	 * {@link #diagnosticHydrologyEngine()}. Same caveat as that engine -- not bound to a
	 * player's save.
	 */
	public static VegetationEngine diagnosticVegetationEngine() {
		return Diagnostics.VEGETATION;
	}
}
