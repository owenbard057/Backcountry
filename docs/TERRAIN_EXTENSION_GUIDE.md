# Extending Backcountry terrain

The shared engine supports new province profiles without changes to its erosion/detail equations. Normal worlds bind the same registered province definitions again after generator reload, so providers must be recreated from the actual world seed rather than saved as runtime objects.

## Adding a province

1. Add its bundled province JSON and definition. Supply validated `terrain_detail` tuning along with the existing elevation, climate, vegetation, palette, placement, and feature definitions. Register the definition in ProvinceRegistry and intentionally add its id to the normal preset's `province_set`.
2. Reuse an existing terrain family when appropriate. For distinctive geography, implement `TerrainLandform` and provide a `TerrainLandform.Factory` in the province's TerrainProfile. The factory receives the world seed and shared ProvinceEngine and automatically binds into TerrainEngine. There is no province-name switch to add inside the shared erosion service.
3. Implement climate, ecology, surface-palette, and biome compatibility rules required by the new province. The shared erosion interface does not automatically create tropical plants, a global ocean, volcanic craters, or additional Minecraft biome resources.
4. Add pure-province and mixed-transition tests, preserve old fixtures, measure actual connected province footprints, and generate disposable real Minecraft visual worlds.

An optional custom landform is constructed like this:

```java
new TerrainProfile(elevations, roughness, valleyScale, prominenceGoal,
    existingCompatibleStyle, detailProfile,
    (worldSeed, provinces) -> new TropicalIslandLandform(worldSeed, provinces));
```

`TropicalIslandLandform` is the registered alpha.9 example. A provider returns `TerrainLandform.Sample(height, continental, relief, valley, detail)` from global coordinates. It must be deterministic, stay inside its elevation bounds, and may query province geography. It must not query final terrain, climate, hydrology, surface, or decoration: doing that would create a dependency cycle.

Custom metadata blends with the normalized native remainder. Replacing a landform also excludes that provider from native lake/stream/opening descriptors and their protection masks: those descriptors were measured against the original family terrain. Supply compatible accepted-water geography separately when implementing a new landmark. A fallback style still selects compatibility rules and palettes; it cannot safely authorize inherited water planes for a replacement landform.

Existing family providers remain intact. `baseSampleAt` is H0; `sampleAt` is the final H1 consumed by actual generation. New providers automatically participate in shared profiles, topographic derivatives, drainage, detail masks, and density/surface reconciliation.

Native providers retain a final floor of sea level plus two blocks. Ocean providers override `minimumHeight(int seaLevel)` and `waterPlaneAt(int x,int z)`; Tropical uses a floor of 8 and sea plane 64. The engine blends minimum bounds by province weight, protects provider shores, and exposes accepted reservoir surfaces to shared drainage. Return -1 for no reservoir. Generic oceans use sand/gravel seabeds and post-carver bottom/side-wall seals. Coastal biome/ecology still require their own rules.

Volcanic lava is separate from water: Tropical's contained crater descriptor supplies its reservoir, the generator reconciles actual and queried columns, and structure suitability rejects its footprint. Plants use surface and crater suitability. Adding another lava-bearing family requires the same explicit contract and containment tests; an ordinary water-plane override does not create lava.

Saved `province_set`, layout, environment and terrain revisions control compatibility. Alpha.9's new preset uses environment revision 2 and five provinces. Missing/older revisions retain their original four-family set; do not expand saved sets implicitly. Compact Divide basin descriptors and island-stream acceptance are revision-gated. Replacement Tropical providers without island descriptors sample normally, and island/volcano locators return absent.

## Profile controls

Each `terrain_detail` object defines:

| Field | Effect |
| --- | --- |
| ruggedness | Response of exposed slopes to geological detail |
| erosion_depth / gully_depth | Maximum broad tributary incision and narrower channel incision |
| ridge_strength / ridge_sharpness | Intersecting angular spurs, subordinate ribs, and crest response |
| cliff_strength | Local ledges and supported exposed-skin recesses |
| talus_strength | Debris response on receiving slopes below steeper rock |
| warp_strength | Bounded coherent distortion and slope-aligned outline dissection in block units |
| glacial_influence | Protection of broad glacial valley floors |
| rock_resistance | Resistance to incision |
| runoff / channel_threshold | Catchment and climate response for perennial sources and wet-course width |
| deposition | Bounded receiving-slope deposition |
| bands | Purpose-specific wavelength and amplitude in blocks |

Every profile includes exactly one `ridge`, `weathering`, and `ledge` band. A zero amplitude disables its contribution. Invalid/NaN tuning fails startup with the province resource path. Keep high-frequency amplitudes restrained. Parameters blend continuously with province weights; spectral signals are sampled at each fixed profile wavelength before their contributions blend, preventing phase discontinuities far from the world origin.

Tropical examples should generally emphasize high runoff, differential weathering, deep converging drainage, and little glacial influence. Moderate uplands can reduce exposed-face amplitudes and incision while retaining connected channels. Mountain families can independently favor massive slabs, sharp ridge crowns, or glacial basins. These are tuning directions, not new registered provinces.

## Drainage contract and limits

RegionalTopography derives a global 64-block H0 lattice, using a fixed 25-tap regional smoothing stencil, downhill links, and bounded upstream contributions with a 16-edge horizon. Values do not depend on storage pages, chunk order, workers, or cache eviction. This is a regional contributing-area estimate, not an unlimited continental river model or a physical erosion simulation.

Continuous drainage envelopes incise H1. Closest-reach directions and accumulation remain discrete diagnostics; terrain incision uses continuous combined potentials so changes of closest reach do not create seams. Minor unconverged headwaters do not mask broad rock spurs. Existing lake planes and outlet descriptors protect their geometry. New wet courses reuse the graph and validate their grades/banks against H1. They sample basin entries between graph nodes, require sufficient profile/climate runoff, and terminate at measured contained water. Complete feeders as short as 384 blocks can form creeks. Unmeasured sinks remain dry; upgraded wet courses do not switch to a second graph at a sink.

Environment revision 1 protects dry cardinal bank walls beside non-waterfall wet columns after carving. `HydrologyEngine.dryBankSealAt` defines the shallow interval up to the water-contact plane, bounded below at Y=48; surface recesses must respect the same interval. Preserve this agreement when adding accepted-water geography.

Keep lake geography separate from province placement. Layout revision 2 targets typical 3-5km footprints; rare Northern inland-sea landmark regions are intentionally larger. Mountain and canyon wavelengths stay enormous. Old layouts and old terrain revisions remain selectable through saved generator settings.

## Development tools

- `engineTest -PengineScope=compactlayout`: five-seed connected-region measurements.
- `engineTest -PengineScope=legacyfixtures`: exact frozen Granite, Red, and alpha.6 preservation rows without recapturing them.
- `engineTest -PengineScope=gradedredpalette`: warm neighboring strata in upgraded Red Canyon; the existing `redpalette` scope retains the older ground-palette checks.
- `engineTest -PengineScope=regionaltopography`: analytic downhill/convergence/order checks.
- `engineTest -PengineScope=terrainprofiles`: future-profile blending and custom providers.
- `engineTest -PengineScope=terrainseams`: additional-detail boundary discontinuity check.
- `engineTest -PengineScope=upgradedmorphology`: three-seed H0/H1 morphology/quiet-floor checks.
- `engineTest -PengineScope=sharedwater`: shared-graph course grades and bank containment.
- `engineTest -PengineScope=surfacegeometry`: supported recess/density agreement.
- `engineTest -PengineScope=terrainfields`: CSV fields and paired hillshades under `docs/terrain-upgrade-evidence`.
- `engineTest -PengineScope=terrainperformance`: separate cold/warm terrain-column timings and approximate retained heap, without CSV formatting inside the timers. These are not whole-chunk or client-FPS benchmarks.
- `runClientGameTest -PvisualProvince=terrain`: actual normal-preset screenshots at rediscovered sites.

Client options: `-PterrainLayers=BASE|RIDGES|EROSION|DETAIL|FULL`, `-PuniformTerrain`, `-PvisualSeeds=8675309`, and `-PvisualSites=granite_highlands-aerial` (comma-separated filters must be quoted in PowerShell). Debug settings are fixed per run; use disposable worlds. They are not saved tuning controls for production worlds.

Uniform-material views deliberately replace surface palettes with stone and disable foliage and snow. Label them as geometry diagnostics, never as previews of normal generation. Normal runs retain trees, grasses, shrubs, flowers, soil, rock palettes, and snow. Highest-summit views can still be naturally bare; also inspect lower approaches with the explicit filters `granite_highlands-wilderness`, `red_canyon_country-wilderness`, `great_northern_forest-wilderness`, and `northern_divide-wilderness`. Those rediscovered targets use H0 so BASE/FULL comparisons retain the same camera coordinates.

For each family inspect aerial, face, and ground views, plus additional valley/summit/long-distance sites as its morphology requires. Use the same camera coordinates for comparisons and verify all requested screenshot completion markers, since a successful Gradle exit alone cannot establish client-test completion.

## 0.1.3 climate-aware adjacency

New production worlds use layout 5/environment 7/terrain 5. [Province transitions](PROVINCE_TRANSITIONS.md) explains the shared compatibility policy, optional openings, required contrasting buffers and climate inheritance. A future province participates through its climate profile without an adjacency ID list. Include Meadow & Plains in the mixed preset to provide the buffer recipe; preserve saved sets and earlier revision paths. Cascade's higher canopy, reduced lower snow and lake-fed outlet preference are environment-7 changes. [Optimization evidence](optimization-evidence/REPORT.md) documents the measured cache and sampling changes.
