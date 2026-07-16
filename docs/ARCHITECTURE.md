# Backcountry Architecture

Backcountry starts as a thin Fabric 26.2 skeleton with a layered worldgen architecture. The current code intentionally defines contracts and data shapes before adding invasive terrain hooks.

## Planned Layers

1. Minecraft
2. Fabric API
3. Backcountry Core
4. Province Engine
5. Terrain Engine
6. Climate Engine
7. Hydrology Engine
8. Vegetation Engine
9. Feature Generation
10. Surface Decoration

## Current Skeleton

- `Backcountry` is the main Fabric entrypoint and owns the mod id/logger.
- `BackcountryCore` initializes the first internal systems, exposes the planned layer order, and boots diagnostic-seed `ProvinceEngine`, `TerrainEngine`, and `ClimateEngine` instances at startup to prove placement, shaping, and blending all work.
- `ProvinceRegistry` currently registers one alpha province definition: Granite Highlands.
- `ProvinceEngine` (under `province/engine`) is the placement layer: it places provinces across the world on a deterministic jittered grid (a cheap Voronoi approximation). It is self-contained and provinces-count-agnostic -- it already works the same way for one province or several. It does **not** yet touch chunk generation, biomes, or blocks; that hook belongs to whatever eventually wires these engines into real world generation.
  - `ProvinceEngineSettings` holds the tunable placement scale (cell size, jitter, transition width) in one config record instead of hardcoded numbers, per the project's data-driven philosophy.
  - Province assignment per grid cell uses rendezvous (highest-random-weight) hashing rather than a plain `hash % provinces.size()`, so that registering a new province later reshuffles only some cells instead of the whole world layout.
  - Two ways to query it: `sampleAt`/`provinceAt` pick a single governing province from the two closest seed points (right for "who owns this block" decisions), while `weightedInfluencesAt` smoothly weighs every seed point in the surrounding neighborhood (right for blending a continuous quantity like elevation). See the known-limitation javadoc on `sampleAt` for why the two exist separately.
- `TerrainEngine` (under `terrain/engine`) is the shape layer: elevation, mountain ranges, valley/basic-river corridors, and fine surface roughness, composed from independent noise layers per the design philosophy's "Specialized Terrain Generation" principle rather than one heightmap. Each province's own `TerrainProfile` (elevation range, roughness, valley character) maps the same shared noise fields to different-looking terrain, and `ProvinceEngine.weightedInfluencesAt` blends provinces together smoothly at a boundary. It produces elevation values only -- no blocks, biomes, or chunk access yet. It also exposes `provinceEngine()`, so downstream engines share the exact same placement instead of building their own.
  - `TerrainEngineSettings` holds the global shape knobs (mountain/valley/roughness scale, noise wavelengths) in one config record, mirroring `ProvinceEngineSettings` and the design doc's own "TerrainSettings" example.
- `ClimateEngine` (under `climate/engine`) sits on top of `TerrainEngine`: it turns each province's baseline `ClimateProfile` (temperature, moisture) into an actual per-position reading, adjusted for that position's real generated elevation (relative to *that province's own* elevation range), mountain exposure, and valley shelter -- all read from `TerrainEngine.sampleAt` rather than re-derived, plus smooth regional noise for natural variation. It also classifies a `ClimateBand` per position: a province's own declared band, unless it's cold enough to be overruled into `SUBALPINE`/`ALPINE`, mirroring the design doc's explicit foothill-to-alpine zonation. It does not attempt to independently reclassify bands like `ARID`/`TROPICAL`/`WETLAND` from raw values -- see Known Follow-Ups.
  - `ClimateEngineSettings` holds the global climate knobs (lapse strength, wind/valley exposure, regional noise wavelengths and strength, band thresholds) the same way the other two engines' settings records do.
  - Uses the same `ProvinceEngine.weightedInfluencesAt` multi-neighbor blend as `TerrainEngine`, for the same triple-junction-safety reason.
- `com.owenbard.backcountry.core.noise` holds infrastructure shared by every generation layer: `Hash64` (a small deterministic mixing function used anywhere a seed + coordinates need to become a reproducible pseudo-random value) and `GradientNoise` (Perlin-style 2D noise plus fBm/ridged combinators). `TerrainEngine` and `ClimateEngine` both sample through this; Hydrology and Vegetation should too rather than rolling their own noise.
- Profile records under `terrain`, `climate`, `hydrology`, `vegetation`, `surface`, and `feature` describe future data-driven inputs; `terrain`'s and `climate`'s are consumed by an engine so far.
- `data/backcountry/backcountry/provinces/granite_highlands.json` is a placeholder for the eventual province data pipeline.

## Known Follow-Ups

- No engine is bound to a real world seed yet -- only to the diagnostic seed used for the startup self-check. Wiring them to the actual Minecraft world seed is part of whatever eventually hooks these engines into real chunk generation.
- `ProvinceEngine.sampleAt` (nearest + second-nearest only) can flip which province it's paired with right at a Voronoi triple junction, even though the blend weight itself stays continuous -- harmless for picking a single governing province, but a real discontinuity if used to blend a continuous quantity. This is exactly why `TerrainEngine` and `ClimateEngine` use `weightedInfluencesAt` instead; any future engine that blends a continuous quantity across provinces (Vegetation, Surface) should do the same rather than reach for `sampleAt`.
- Sampling recomputes its neighborhood on every call, for every engine so far. That's fast enough for now (see each engine's own performance note), but once this is called per-block during real chunk generation, a small per-region cache would cut redundant work since neighboring queries mostly share the same grid cells.
- `TerrainEngine`'s elevation curve and `ClimateEngine`'s lapse/exposure curve were both tuned by inspecting statistics over synthetic tests, not by looking at real generated terrain in-game -- expect to retune once Granite Highlands can actually be walked around in.
- `ClimateEngine` only classifies `ClimateBand.SUBALPINE`/`ALPINE` dynamically (from computed temperature); every other band (`ARID`, `COASTAL`, `TROPICAL`, `WETLAND`, `TEMPERATE_LOWLAND`) is inherited from whichever province is dominant at that position rather than independently derived. `COASTAL` in particular can't really be derived without knowing where the ocean is, which needs the Hydrology Engine. Revisit this once more provinces are registered and there's real data to check a fuller classification against.

## Development Principle

Add generation behavior through small systems that can be tested independently. Avoid wiring worldgen directly into random classes just to make a fast screenshot. The long-term win is a framework where new provinces extend data and profile definitions instead of forcing rewrites to the engine.