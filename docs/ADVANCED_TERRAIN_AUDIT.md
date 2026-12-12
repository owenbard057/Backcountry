# Advanced terrain migration: architecture audit

## Implemented migration

Terrain revision2 activates independent advanced recipes for all five registered families. The production preset now selects revision2; the explicit legacy preset retains revision1. The audit below records the starting alpha9 architecture, rather than the final default settings.

Northern Divide uses a new macro hierarchy. Granite applies a smooth lower crown response to its existing broad masses. Red retains native plateau/channel geography and adds angular drainage-oriented wall cuts and buttresses. Northern retains its lake-country macro geometry with restrained geological detail. Tropical retains native island descriptors and ocean structure, while replacing volcanic summits and tiny-cay footprints. Explicit custom landform factories and disabled profiles retain their extension contracts.

This intentionally preserves functioning native geography and reservoir descriptors. Purpose-built adapters are original recipe components, not alternate terrain visible only in debug maps. Their output feeds the authoritative shared terrain sampler and density/surface/hydrology consumers.

Alpine vegetation now uses a shared irregular limit with progressively stronger growth downhill; brighter Divide foliage is handled through registered client tint resolution without warming its climate. Accepted very high glacial reservoirs use a shared fluid-layer cover query for ice/partial snow. The query is downstream of basin selection and preserves the existing plane and deeper water.

The regional graph remains bounded local analysis, not a full continental watershed solver. Column caches remain bounded per worker; regional pages are shared, immutable and single-flight. Cascade/Meadow and the environmental-detail-piece drafts remain future work and are not registered by this migration.

## Current production baseline

Alpha.9 has five registered provinces: Granite Highlands, Red Canyon Country, Great Northern Forest, Northern Divide and Tropical Archipelago. Cascade Wilderness and Meadow & Plains are not registered. Environmental phase drafts in workspace `tmp/alpha10-staging` have not been applied. Do not assume that those drafts are a functioning subsystem. Alpha.9's model suite passed; the latest server run passed 18/19 tests with the new cay-root assertion unresolved. Preserve that known limitation rather than silently treating the baseline as fully accepted.

`WorldgenContext` owns province → terrain → climate → hydrology → vegetation → surface. The generator serializes layout, environment and terrain revisions plus the explicit family set; binds the world seed when constructing runtime noise; delegates chunk density, carvers, ores, aquifers and structure machinery to Minecraft. The default saved revisions are layout2/environment2/terrain1. Old missing revisions follow legacy defaults.

## Responsibilities and dependencies

| Responsibility | Current implementation | Migration decision |
|---|---|---|
| Province placement/blending | `ProvinceEngine`, seeded placement, weighted multi-neighbor influences, compact layout2 | Retain placement and fixed-scale weighted recipe sampling. |
| Macro geography | `TerrainEngine.sampleUncached`, native `DivideTerrain`, `RedCanyonTerrain`, `NorthernTerrain`, definition-bound `TropicalIslandLandform` | Keep legacy; replace individual macro recipes behind terrain revision2. |
| Ridge/valley/basin shapes | Native provider mathematics plus generic Granite massifs/domelike fields | Introduce composable purpose-specific fields; preserve existing reservoir descriptor architecture. |
| Shared analysis | `RegionalTopography`: 64-block global nodes, deterministic D8 links, bounded16-step contributing horizon, slopes/curvature and interpolated drainage envelopes | Reuse the global graph, add shared bounded regional pages and versioned tiny-pit handling; do not make tile edges outlets. |
| Erosion/meso geology | `TerrainDetailEngine`: H0→H1 incision, deposition, fracture ribs, weathering, ledges, protected lake/crater envelopes | Preserve terrain1; introduce advanced hierarchical responses with compatible diagnostic data. |
| Final density | `TerrainDensity`: height-relative solid field and current surface cliff recesses | Add an original 3D field contract; keep shared surface height and restricted rock-face overhang/recess geometry consistent. |
| Underground generation | Vanilla final density below Y24, blend24–48, delegated aquifers/carvers/ores | Preserve this handoff and sealing behavior. |
| Hydrology | `ConnectedDrainage` on shared H0 graph, final-bank validation, `WatershedEngine` basins, native Divide chains/Northern lakes/Red rivers/Tropical terminals | Supply advanced H0 and compatible graph fields; use `terrainRevision>=1` for shared contracts instead of silently falling back at revision2. |
| Geology/surface/snow | `SurfaceEngine`: host rock selection, soil, cliff exposure, talus and snow; temperature from climate | Consume advanced exposure/erosion/deposition/resistance while retaining palettes and exclusions. |
| Vegetation | `VegetationEngine` reads final terrain/slope, climate and water; `LandscapeDecorator`/`TropicalDecorator` reconstruct chunk-clipped shapes | Preserve architecture and actual root/slope exclusions; expose advanced context for later detail profiles. |
| Structures | `StructureSuitability` evaluates full/piece footprints, variation, slope, water, lava and existing openings | Add advanced density support/cliff/drainage checks without flattening terrain. |
| Cache/debug | Worker bounded caches, shared bounded accepted courses, terrain layer toggles, uniform-material mode, numerical surveys and GameTests | Retain fixed salts and lifecycle fix; add region single-flight bounded sharing, counters and advanced layer diagnostics. |

## Height readers and later terrain writers

Final heights are read by climate, drainage bank containment, water terminals, surfaces/soil/snow, vegetation roots/crowns, biome labels/locators, structure validation and generator base-height queries. Advanced shapes must update that shared source; a separate visual-only height sampler would disagree with gameplay.

`buildSurface` overwrites the upper column around natural/water heights and restores soils/water/rock. `getBaseColumn` currently reconstructs the same column independently. Both consult existing cliff recesses. New density voids must be honored by both or they will disappear during surface repair. Limited overhangs remain below the published surface envelope with a supported top cap, preserving height/root contracts. Post-carver code restores water floors/bank seals and crater walls; advanced rock shaping must respect those explicit fluid protections.

After decoration, exposed Red/Northern host stone is recolored without replacing ore blocks. Vanilla structures retain their own piece processing after suitability admission; slope/support rejection is preferable to changing geography for them.

## Cycle boundaries

Macro functions read seed, coordinates, fixed province weights/profiles and native geographic descriptors. They never read climate, water, vegetation, surface or final density. Regional analysis reads macro H0 plus accepted native reservoir planes. Erosion reads that regional analysis and static geological/climate parameters. Hydrology reads final terrain and the macro drainage graph. Surface/vegetation/detail consumers are downstream.

A pre-terrain context may contain declared climate/moisture and runoff, but must not query `ClimateEngine.sampleAt`, which already reads final terrain. Actual climate and water can enrich downstream environment/debug views without feeding back into terrain production.

## Existing strengths to preserve

Organic 3,000–5,000-block province placement; enormous connected landforms; compatible landform factories; explicit saved family sets; contained native lakes/glacial chains; canyon major rivers; ocean-dominated Tropical geography including tiny cays and smaller volcanoes; warm coral and layered jungle; deterministic negative-coordinate reconstruction; caves/ores and structure delegation.

The new shared cache must not reintroduce the anonymous-map owner retention fixed in alpha.9. Cache values must be immutable, bounded, and keyed in the owning seed/version context. No shared mutable random sequence or incomplete region publication.
