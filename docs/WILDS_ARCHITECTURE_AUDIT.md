# Backcountry Wilds architecture audit

**Scope.** Original Backcountry 1.4.2 (layout 7, environment 11, terrain 9) and Backcountry Wilds 0.8.1 (layout 9, environment 13, terrain 20), as present in this workspace on December 7, 2026. Revision tuples in this report use the order **layout / environment / terrain**. Findings distinguish code confirmed by inspection or a probe from proposed changes and unmeasured performance opportunities. This is a design and code audit. It proposes changes to the generator without implementing them.

## Bottom line

Wilds changes **where large landforms get their shape**. Backcountry authored most relief through seeded hills, valley, ridge and erosion recipes. Wilds gives Mountains and Red Canyon Country real elevation grids, then transforms and embeds those grids into a seeded Minecraft world. The other six active provinces still generate their main topography procedurally. The original engine graph is still the correct architecture for both sources of terrain.

The code already has useful boundaries for deterministic landforms, hydrology, materials and decoration. It has accumulated complexity in three places that now merit attention: preparing and placing templates, carrying historical revision choices through hot code, and reconciling surface decisions across the chunk generator, biome lookup and Distant Horizons. **Extend the landform contract and keep one shared downstream pipeline.** Preserve the specific older recipes still reachable through saved generators and shipped presets. Start by removing measured or demonstrably redundant work from the current path and by making template builds reproducible.

The audit reproduced one data-boundary defect. Catmull–Rom interpolation of the shipped Valley of the Gods butte can produce negative normalized relief. Red Canyon raises that value to the power `0.6`, which produces `NaN`. Fixing the affected columns belongs in a new terrain revision after a world-coordinate reproduction. There are also genuine documentation and tooling leftovers, including advertised spring shelves that current terrain generation no longer places and a chunk benchmark still configured for procedural terrain 15.

## 1. The foundation Wilds inherited

The July 2026 design sets out a world designed for exploration on foot. Prominence, approaches, connected valleys and changing ecosystems create a sense of scale. Provinces carry related terrain, geology, climate and ecology. They transition into one another while preserving vanilla survival and structure behavior. The document explicitly favors specialized generators for different landforms and terrain-following drainage, with each subsystem responsible for one part of the result. See pp. 2, 4–9, 23–24 and 32–38 of the [original design philosophy][vision].

Granite Highlands was the original proving ground. Its brief describes broad connected Sierra-style massifs, irregular domes, walkable glacial valleys, long forested approaches, altitude-dependent forest zones, pale stone and downstream water. Yosemite, Kings Canyon and the Sierra give both projects a recognizable point of comparison. Original Backcountry approximates their landforms with authored functions. Wilds has named elevation templates for several of those landscapes and currently gives them the shared Mountains ecology and surface treatment. A named raster carries the landform shape. Its local rock, soil and vegetation still come from the game recipe. See pp. 1–4 and 6–8 of the [Granite Highlands brief][granite-brief], the [original terrain extension guide][original-extension], and the [Wilds template index][ranges19].

### What the original implementation already did

- **Province placement and transitions.** The main Backcountry 1.4.2 preset serializes ten province IDs, including separate Granite Highlands, Cascade Wilderness and Northern Divide. Layout 7 uses roughly 3,700-block site spacing and a 1,300-block nominal transition width. Seeded province assignments, warped boundaries and smooth weights organize neighboring terrain, palette and ecology. The legacy 24,000-block figure in the original architecture notes describes an older revision. [Original preset][original-preset] · [Original context][original-context]
- **Terrain composition.** Province-specific providers already built broad terrain, regional ridges and valleys, and local detail. Terrain blended the providers and supplied derivatives and protection masks to the shared engines. The original `TerrainLandform.Factory` contract accepts a seed and province field and produces height, continental, relief, valley and detail values. The 1.4.2 flank pass refined Granite and Cascade within that same architecture. The photo references were design inputs. The original build used procedural providers for the terrain itself. [Original terrain engine][original-terrain] · [Extension guide][original-extension] · [Living design][original-design]
- **Water and ecology.** Climate follows terrain and province influence. Hydrology combines bounded watershed and runoff sampling with connected drainage, contained water planes, beds and outlets. Vegetation consumes terrain, climate and water and supplies canopy and cover decisions. The surface and decoration stages translate them into soils, rock, snow, trees and smaller features. Bounded routing is a distinct limitation that remains relevant to future elevation-based rivers. [Original context][original-context] · [Original architecture notes][original-architecture]
- **Minecraft integration.** `BackcountryChunkGenerator.createState` binds the seed and a biome source, then builds a vanilla noise delegate with a custom surface density. Below Y24 it uses the vanilla density before the Y24–48 transition into custom mass. The generator reconciles sampled ground and water during surface building, cooperates with vanilla carving, aquifers, ores and features, and places custom decoration afterward. Structure starts have a terrain suitability check. Optional Distant Horizons support predates the fork. [Original generator][original-generator] · [Original living design][original-design]

### Release and layout changes

| Property | Backcountry 1.4.2 | Wilds 0.8.1 |
| --- | --- | --- |
| Identity and default recipe | `backcountry`, main preset 7 / 11 / 9 | `backcountry_wilds`, main preset 9 / 13 / 20. Separate mod IDs, registry keys and saves. |
| Primary layout | Ten active province identities. Granite, Cascade and Northern Divide can occupy separate sites. | Eight effective identities in the default layout. The explicit preset still lists ten IDs. Layout 9 merges the three mountain identities into `northern_divide`, displayed as Mountains. |
| Province dimensions | 3,700-block site spacing, 1,300-block nominal transitions for layout 7. | 2,240-block site spacing, 650-block nominal transitions. Seeded 3×3 groups of cells, roughly 6,720 blocks across, allocate about a quarter of groups to Mountains in the standard recipe. The 25% is a seeded placement rate before continuous blending. |
| Height contract | Custom Overworld Y−64 through Y575, sea level Y64. Highest default province caps Y500. | Current tall Overworld Y−64 through Y1983, sea level Y64. Older Wilds presets use the 1,152-block dimension, Y−64 through Y1087. The tall build limit allows terrain and caverns to fit. It is separate from measured summit heights. |
| Large landforms | Seeded procedural providers across the main preset. | Real relief for Mountains and Red Canyon Country. Original-style procedural providers and refinements remain active elsewhere. |
| Mountain appearance | Separate granite and volcanic mountain identities, surfaces and ecology. | Merged mountain presentation with a shared grey-rock palette, higher snow and treeline behavior, wooded slopes and exposed ledges. A range template alone carries no rock-family information. |
| Biomes and locating | Backcountry biome registry and original biome source. | Four public mountain biome IDs (`montane_forest`, `subalpine`, `alpine`, `mountain_lake`), merged province aliases and surface-aware biome search. Environment 13 introduces revised classification. |

The serialized defaults and their layout rules are in the [original preset][original-preset], [original dimension][original-dimension], [Wilds preset][wilds-preset], [Wilds dimension][wilds-tall], [Wilds older dimension][wilds-short], [Wilds context][context], [province placement][province-engine], [terrain 20 design][terrain20] and [Wilds handoff][handoff].

The progression explains why both old and new code exist. Early Wilds terrain revisions 10–14 built procedural high ranges and revised their foothills. Terrain 15 introduces `MajorRangeLandform` in procedural mode, the taller dimension and crystal caverns. Terrain 16 uses real mountain relief. Terrain 17 adds real Red Canyon places. Terrain 18 includes canyon drainage, spawn and dry-cavern changes. Terrain 19 sharpens the range templates and calms some incision and rock detail. Terrain 20 and layout 9 make room for real horizontal scale and broad foothills. The 0.8.1 release advances environment 13 and adds the newer surface search to merged layouts, including existing environment-12 0.8.0 saves. [Wilds design][wilds-design] · [Terrain code][terrain] · [Chunk generator][generator] · [Biome source][biomes]

## 2. How elevation data fits into the generator

```mermaid
flowchart TD
    D[Offline elevation source] --> B[Template builder]
    B --> A[Bundled elevation grids and indexes]
    P[Seeded province placement and weights] --> T[TerrainEngine and landform providers]
    A --> T
    N[Procedural landforms and local detail] --> T
    T --> C[ClimateEngine]
    T --> H[HydrologyEngine and watershed routing]
    C --> H
    H --> V[VegetationEngine]
    V --> S[SurfaceEngine and decoration]
    T --> G[Chunk density and surface reconciliation]
    H --> G
    S --> G
    H --> Q[Biome queries and distant previews]
    S --> Q
```

The diagram shows the main dependencies. Several downstream systems also read the same province, terrain and climate fields directly. The generator constructs `WorldgenContext` when it binds the world seed. Playable generation, commands and optional distant rendering use that graph. Standalone probes can construct the same recipe. Terrain produces ground information before hydrology decides beds and water surfaces. For example, density takes a terrain height while a heightmap or surface query may return the water-adjusted bed or water surface. That distinction is part of the Minecraft integration contract. [World context][context] · [Terrain density][density] · [Hydrology][hydrology] · [Generator][generator] · [Distant Horizons][dh]

### Offline inputs and packaged data

`TopoTemplateBuilder` is in `src/test`. The `topoTemplates` developer task downloads and caches Mapzen/Tilezen Terrarium elevation tiles from the AWS open dataset at zoom 11. The builder crops listed real locations, transforms their axes, resamples to 208 cells along the primary axis and prepares relief in the form each set expects. Depending on the set, it applies height shaping, a perimeter envelope and relief or slope treatment. Canyons and butte fields use their own plateau-oriented path. The original terrain-16 mountain recipe uses stronger height remapping than the detailed terrain-19 recipe. [Builder][builder] · [Gradle task][gradle] · [Mountain data design][real-ranges] · [Red Canyon data design][real-canyons] · [Data attribution][attribution]

The packaged `.bct` format is gzip-compressed and stores a versioned header, grid dimensions, cell spacing, relief in metres, and normalized unsigned 16-bit samples. Set index order is part of deterministic selection. `TopoTemplates` loads the sets on demand by holder, expands the relief into floats, finds a summit cell and derives a local concavity field from surrounding heights. That field is a valley-bottom guide. The format carries no measured flow accumulation, complete channel graph, waterbody IDs, lakebed survey, land cover or subsurface geometry. Normal world generation reads the bundled data locally. [Loader][templates] · [Indexes][ranges19] · [Canyon index][canyon-index]

| Packaged set | Use | Data size from current source |
| --- | --- | ---: |
| `ranges/` | 36 mountain locations, terrain 16–18 | 1,885,870 bytes of `.bct` files |
| `ranges19/` | Same 36 locations at terrain 19 and 20, with revised relief | 1,842,007 bytes |
| `canyons/` | 29 Red Canyon places from terrain 17, comprising 15 canyons, 6 butte fields and 8 desert ranges | 1,503,490 bytes |

That is **65 distinct entries, stored as 101 rasters** because the 36 ranges have two historical representations. The current two sets expand to about 13.9 MiB for the relief and derived drainage float arrays alone. Loading all three sets in one JVM brings that array payload to about 21.5 MiB. These figures exclude Java object overhead, temporary arrays and per-world or per-worker caches. [Old range index][ranges16] · [Current range index][ranges19] · [Canyon index][canyon-index] · [Loader][templates]

### Mountains and Red Canyon use different placement strategies

**Mountains.** `MajorRangeLandform` selects from a seeded stable list, rotates and sometimes mirrors the crop, and fits it into the world. In terrain 20 the active range anchors are centered on layout-9 mountain blocks. Horizontal scale is nominally 6 m per Minecraft block with small jitter. Vertical relief starts at roughly 5 m per block before summit easing, edge shaping and other adjustments. That is about 1.2× nominal vertical exaggeration. The range sits on a noisy foothill floor with a pedestal, neighboring apron, smooth overlap and edge-grade rules. Grid valleys provide a drainage signal. Fine rock roughness, vegetation bands, local water and all Minecraft blocks remain generated. The older terrain-15 procedural range and terrain-16–19 placement formulas are separate reachable revision behavior. [Range provider][major] · [Terrain 20 design][terrain20] · [Terrain engine][terrain]

**Red Canyon.** `RedCanyonTopography` selects a named place on a seeded 2,600-block grid with a province-interior gate. A canyon can replace the local height inside its window, a butte field flattens then raises the ground, and a desert range adds relief. The underlying regional relief, the main procedural canyon, ledges, strata, wash behavior and edge taper still shape the result. `riverAt` gives selected named canyons a channel signal, and `WatershedEngine` applies that signal to drainage subject to its routing and water rules. The river is generated for the placed terrain. The template does not contain the real river’s discharge, complete path, or bed/water elevations for Minecraft. [Canyon template placement][red-topo] · [Regional terrain][red-terrain] · [Watershed][watershed]

**Other provinces.** `MeadowPlainsLandform`, `HighPlateauLandform`, `AppalachianHighlandsLandform`, `NorthernTerrain`, `AncientRainforestLandform` and the tropical landforms still supply their own terrain. A procedurally generated sea stack, reef, glacial island or plateau ledge is part of an active province system. A terrain template for these provinces should first take over one well-defined job such as shaping an inland lake basin or setting an island shoreline. [Wilds design, sections 6 and 13][wilds-design] · [Terrain engine][terrain]

### What must remain after more provinces get elevation data

| Component | Why the DEM does not cover its job | Where DEM-derived inputs can help |
| --- | --- | --- |
| Province placement and seams | Chooses what repeats, where places fit, and how one region merges into its neighbors across an unlimited seeded world. | Provide candidate dimensions, allowed scale/orientation, border roles and anchor types. Keep deterministic placement policy. |
| Terrain and local geology | The raster is a 2.5D surface. It cannot describe cave volumes, overhangs, rooted sea stacks, strata, subsurface materials or smaller block-scale details. | Use elevation for macro shape, restrained local detail for fine form, and separate rock-family metadata. Reduce additional relief in protected shapes and valley floors. |
| Climate | The tile is reoriented and moved to a different latitude and elevation in the generated world. Its orientation, aspect, shelter and biome context determine local conditions. | Calculate exposure, valley shelter and temperature lapse from the final terrain. Use a small regional climate or geology profile where it adds recognizable character. |
| Hydrology | Rotation, mirroring, perimeter blending and local relief edits change downstream neighbors. A flattened water surface in an input tile does not give the usable bed, outlet or a continuous river. | Carry waterbody and shoreline masks, authored outlets or drainage hints where credible. Route and validate them against final terrain with the existing engines. |
| Vegetation, surface and decoration | These choose Minecraft species, soils, rock, snow and placed features using slope, water and exposure. Many elevation products include canopy as an artifact. | Use bare-earth relief for forested sites. Keep independent ecosystem, substrate, snow and feature decisions. |
| Biomes, spawning, structures and chunk integration | Registry IDs, spawn eligibility, heightmaps, water sealing, ores and vanilla placement depend on final block and biome behavior. | Share final column semantics. Avoid a separate sampler for imported terrain. |

The main contracts are defined by the [landform interface][landform], [hydrology][hydrology], [surface engine][surface], [vegetation engine][vegetation], [biome source][biomes] and [chunk generator][generator].

## 3. Where the code can be streamlined

### Fix first · the butte sampler can produce `NaN`

`TopoTemplates.Template.relief(i, j)` uses a Catmull–Rom kernel. The decoded samples are in `0…1`, and interpolation can overshoot that domain. A Java probe against the current source and bundled data sampled all six butte grids at half-cell positions inside the unwarped inner window and found **2,460 negative samples**. For `butte_valley_of_the_gods`, `(123.5, 34.5)` produced `-0.0033551966089362395`. The current butte path at `RedCanyonTopography.at` computes `Math.pow(r, .6)` and adds it to a shared uplift accumulator. That input produces `NaN`. In `RedCanyonTerrain`, the `e.add() > 0` condition then fails, so uplift already accumulated from another place can be lost. The sampler-level result is confirmed. The audit did not locate or measure affected generated columns. [Interpolation][templates] · [Butte composition][red-topo] · [Terrain consumer][red-terrain]

The narrow correction is a finite, nonnegative input at the butte exponent. A global change to the interpolation kernel would also alter mountain outlines and canyon floors. Reproduce the uplift loss in world coordinates across a feature overlap, add the bundled-grid witness and terrain fixture, and use a new terrain revision for the changed behavior. A separate seam check should examine the window noise in `at` and `riverAt`. The first salts by the sampled column’s cell and the second salts by the feature’s owning cell. Check both sides of feature-cell boundaries at positive and negative coordinates before deciding whether the two need a shared transform. [Red Canyon placement and river sampling][red-topo]

### Remove redundant work before changing algorithms

| Priority | Evidence in the current code | Recommended change and how to verify it |
| --- | --- | --- |
| High | `TerrainEngine` constructs Red Canyon topography for every terrain ≥17 context. `RedCanyonTopography` clones and sorts 29 relief grids per context to compute a rim percentile. Only the 15 canyon placements use that percentile. | Compute the exact existing percentile once per relevant template. Keep metadata immutable. Defer the canyon catalog for contexts where no placement path can reach it. Compare placement descriptors and terrain signatures for mixed, absent-canyon and forced-canyon modes. [Terrain binding][terrain] · [Canyon constructor][red-topo] |
| High | The shared loader builds the derived drainage raster for all 29 canyon templates. Canyon river detection uses local relief sampling instead. The unused channel alone occupies about 3.16 MiB of float payload when loaded. | Make decoded channels explicit per set. Keep concavity for range sets, retain canyon relief and required stats, and remove the current canyon concavity computation after checking all callers. Encapsulate the mutable arrays exposed by the current `Template` record. Preserve existing indexes and `.bct` bytes. [Loader][templates] · [Canyon river sampling][red-topo] |
| High, profile first | On each uncached base-height lookup at terrain 20, `withApron` resolves the range provider via a stream over providers and can call `apronAt` before applying the low-height and tropical multipliers. Range lookup scans a 7×7 cell neighborhood. Current layout 9 uses the middle cell of each 3×3 group for anchors. Placement and edge computations also sample the province field. | Bind the selected range provider once per context. Profile the apron and placement separately. Try conservative bounds before rotated samples, exact zero-effect gates, and earlier rejection of impossible anchors. Preserve the search extent, negative-coordinate handling and accumulation order. Verify terrain signatures and water near transitions. [Apron caller][terrain] · [Range placement and caches][major] |
| Medium, profile first | Canyon composition calculates a four-sample grade before checking whether that candidate wins the canyon blend window. `riverAt` recalculates eight fixed angular offsets inside each qualifying sample. | Move grade calculation inside the winning-window branch and precompute the same offsets. Keep threshold and operation order where they affect output. Verify named canyon interiors, place overlaps and rivers across cell edges. [Canyon composition][red-topo] |
| Medium, profile first | Bounded sample caches are intentionally worker-local. The same cold range placement can be computed by several workers because it depends on the same world seed and coarse coordinates. | Keep per-column caches worker-local. Where profiling shows repeat costs, consider a bounded per-world cache for immutable range placement or edge geometry. Test concurrent misses, eviction, reversed request order and separate seeds. [Range geometry][major] · [Bounded cache][bounded] |
| Medium | Shared height, bed, water and wall decisions appear across `getBaseColumn`, `paintSurface`, post-carver sealing, biome lookup and distant rendering. They have different query semantics and ordering requirements. | First name what each consumer needs. Extract a small shared column representation only where inputs and semantics match. Preserve raw density height, final bed, water and lava planes, ocean floor, cliff recess, and sealing as distinct values. Confirm native chunk, base query and distant preview agreement at cliffs, rivers, shorelines and lava. [Generator][generator] · [Biome query][biomes] · [Distant Horizons][dh] |

These are work and allocation observations from source. A wall-time or throughput claim requires a representative profile. In particular, the tall Overworld and vanilla noise/feature stages can dominate some workloads even if a template lookup becomes cheaper.

### Simplify revision handling at the point of construction

`TerrainEngine` assembles a mixture of native terrain, explicit `TerrainLandform.Factory` providers and revision-specific replacements. `MajorRangeLandform` then combines procedural ranges, early sampled ranges, detailed sets and terrain-20 scaled ranges. Several paths remain identical apart from their revision defaults. Extracting a clear recipe or small policy for **provider selection and asset-set binding** would make the module easier to extend. Compute immutable choices at `WorldgenContext` construction, once per world. Leave the existing formulas as tested strategy bodies and make their supported revision combinations explicit. Preserve order of floating-point blending, spatial caches, selection salt and random draws. Older environments and arbitrary accepted layout/terrain combinations deserve fixtures before consolidating flags. [World context][context] · [Terrain binding][terrain] · [Range provider][major]

Start with the decisions shared by several consumers, such as which mountain family and template set is active, and which water description a provider supports. Existing sampling interfaces already give the code a route to reuse. Introducing a separate DEM terrain engine, biome stack or watershed would create duplicate transition and integration logic. A focused extension to the current landform provider can give a new province its own source of relief and still satisfy one set of shared consumers.

### Make the offline builder reproducible before expanding the catalog

The handoff documents `-Dtopo.v2=true`. The builder reads `topo.v2` and `topo.set` from its own JVM. The Gradle `JavaExec` registration supplies paths without explicitly forwarding those properties, and the builder writes directly to the asset paths. A Gradle JVM switch and the child JVM property are separate here. A template refresh could overwrite a historical set or rebuild more assets than intended. Give the task an explicit set selection, emit into a staging directory, validate the payload and compare hashes before replacement. Keep the developer rebuild and download path separate from world generation. [Gradle task][gradle] · [Builder selection and output][builder] · [Handoff][handoff]

A per-set manifest should record stable template IDs, the frozen selection order or weights, crop footprint and orientation, source product/version and licensing, transform and datum, raster dimensions and scale, and asset checksums. Validate exact payload length, sane dimensions, unique IDs and finite scales. Retain source tile IDs and hashes for exact rebuilds. The current asset format can stay frozen for older worlds. New data can use a checked manifest and typed representations while reading old sets through the existing loader. If build time becomes a concern, reuse blur buffers and reduce repeated tile lookup work after establishing byte-for-byte output fixtures. [Builder][builder] · [Loader][templates] · [Attribution][attribution]

## 4. Keep, isolate, or retire

### Saved-world compatibility is two contracts

1. **Recipe identity.** The serialized generator captures province mode, province set, layout, environment and terrain. Omitted serialized revision fields decode to zero. Omission of `province_set` in the codec takes the historical two-ID default, which is separate from direct `WorldgenContext` construction with a null list. A persistent chunk attachment records the revisions when a new chunk reaches the surface stage. The generator settings choose the recipe for newly generated chunks. The attachment is provenance and does not reselect an independent terrain formula for each chunk. [Generator codec][generator] · [Context][context] · [Chunk stamp][stamp]
2. **Registry identity.** A terrain revision can preserve the old math while an old save still loses registered biome IDs. The packaged 0.7.0 → 0.8.x change removed ten mountain biome IDs (`foothills`, `upper_montane`, four `cascade_*` and four `divide_*`), added `mountain_lake` and changed definitions under retained IDs. The handoff explicitly calls out that break. Within 0.8.x, an environment-12 save can receive layout-9 biome search behavior while retaining its older classification. Keep the serialized generator ID `backcountry_wilds:granite_highlands`, which the default preset also references, distinct from the similarly named old single-province preset. A future compatibility promise should test both recipes and registry resources against representative saved worlds. [Wilds handoff][handoff] · [Biome source][biomes] · [Registry entry point][registry] · [Preset][wilds-preset]

| Code or asset | Reachability today | Disposition |
| --- | --- | --- |
| Province placement, hydrology, climate, ecology, surface, vanilla delegate, structure checks and decoration | Used by the default world with procedural and sampled terrain, and by the older presets. | **Keep.** Narrow the contracts and remove repeated sampling where measurements and signatures justify it. |
| Granite and Cascade definitions, providers and their registered inputs | No standalone regions in the default merged layout. They remain active in earlier worlds and selected paths. Layout 9 also builds older slot and pairing decisions before remapping them. The current preset still supplies both IDs. | **Keep and isolate.** Removing either from the layout-9 input set can remap the same seed. Use a new layout recipe if the project decides to simplify that input list. [Layout selection][province-engine] · [Commands][commands] |
| `SummitRangeLandform`, procedural terrain-15 ranges, earlier Cascade/Granite recipes and the legacy `ranges/` set | Reachable through old recipe versions. The `ranges/` set is required at terrain 16–18. The Advanced Divide and Legacy Comparison presets also exercise older branches through the normal world-type picker. Granite Highlands ships as an untagged preset. | **Retain by revision.** An explicit save-support decision and tested migration or conversion path would be necessary before dropping a historical recipe. [Terrain binding][terrain] · [Normal preset tag][preset-tag] · [Advanced preset][advanced-preset] · [Legacy preset][legacy-preset] · [Granite preset][granite-preset] |
| Template IDs, selection parameters, index order and decoded results | The seeded range pick uses set size/order. Canyon selection uses cumulative weights over its index. Both affect terrain far beyond a changed asset. | **Freeze released sets.** Give expansion a new set or revision. A stable identifier alone cannot make a changed candidate list reproduce previous assignments. [Range selection][major] · [Canyon selection][red-topo] |
| `SpringShelves` | Terrain 12–13 can place them. Terrain 14 and later disable the feature. `WildsChecks` intentionally exercises old placement and its removal. Early README language still advertises the feature. | **Remove the current-release promise from the README and handoff wording.** Keep the early recipe and fixture while those revisions are supported. [Terrain gate][terrain] · [Spring fixture][wilds-checks] · [README][wilds-readme] |
| `bench` local in `RedCanyonTerrain` | A computed pure value at line 80 with no reader in the current source. | **Remove in a small cleanup.** No terrain algorithm depends on it. [Source][red-terrain] |
| Canyon concavity channel and non-canyon rim sorts | Current canyon consumers use relief, and only canyon placements use the rim percentile. | **Remove the redundant computation and allocation** after checking consumers and verifying equivalence. Keep the range drainage channel. [Loader][templates] · [Canyon provider][red-topo] |
| Seed-zero diagnostics in `BackcountryCore` | Mod startup constructs and retains a separate diagnostic engine graph for logging. Its public diagnostic getters have zero in-repository call sites. The actual world graph is constructed independently. | **Localize or gate the diagnostics.** Preserve registry bootstrap, test startup and avoid treating absent repository callers as proof about external callers. [Bootstrap][core] · [Runtime context][context] |
| `divide_*` and `cascade_*` spruce tint branches | The prefix filters match none of the current bundled biome IDs. The `ancient_*` branch still applies. External datapacks could still provide matching names. | **Decide the desired client tint.** If it should apply to merged Mountains, use a documented biome tag or explicit current IDs. Retire the two old prefix cases if no compatibility promise covers them. [Client tint source][tint] · [Biome map][biomes] |
| Historical body of `WildsChecks.run` and summit GameTest | The current `wilds` scope immediately chooses the terrain-20 body. Its historical body is unreachable through that scope. The summit GameTest is still wired to the early 8 / 12 / 13 preset and short roof. | **Make historical coverage explicitly selectable.** Keep fixtures that defend supported outputs. Add a separate true-scale tall-dimension check so the old GameTest is not mistaken for production coverage. [Engine checks][wilds-checks] · [Summit GameTest][summit-check] · [Test presets][game-presets] |
| Test tools, visual probes, source backups and generated outputs | `src/test` and `src/gametest` provide tooling and compatibility fixtures. The release jar excludes these source-set contents and ships 38 biome JSONs referenced by the biome source. Local `build`, `bin` and `backups` are outside the runtime source path. | **Keep diagnostic tools that earn their place.** Archive local generated copies separately if desired. Deleting them would only recover disk space. Check dynamically constructed resource keys and tags before removing a JSON. [Gradle source sets][gradle] · [Biome map][biomes] |

The default path can be made smaller without withdrawing historical support. Move old decisions behind explicit recipe construction and stop eager work for features the selected recipe cannot reach. Some historical providers would become removable under a documented minimum-version policy. Current reachability makes deleting those providers a compatibility change.

## 5. What would make the next terrain revision better

### First pilot · Lake of the Clouds

Use **Lake of the Clouds and the Big Carp River outlet** as a single Great Northern Forest feature. This is already the design’s proposed pilot. It tests a coherent landform, a flat inland water surface, a real outlet and a transition from authored relief into generated terrain. Start with bare-earth relief, an independent waterbody footprint and an authored outlet position. Preserve a plausible bed where source elevations describe the water surface or omit depth. Reuse the existing hydrology to generate or validate the downstream river. Keep the existing forest, bog, surface and decorative rules. [Wilds design, section 13][wilds-design]

There is a concrete interface constraint to resolve before importing it. `TerrainLandform.waterPlaneAt` returns an untyped elevation. The generalized provider-water path in `TerrainEngine` reaches a branch in `HydrologyEngine` that labels it `OCEAN`. Treating the new inland lake that way can apply the wrong edge rules and terminate drainage incorrectly. Some replacement providers also suppress the native-style contribution that existing water, vegetation or surface rules consume. Attach the first DEM as a scoped modifier around `NorthernTerrain`, then add a typed inland water descriptor. Give it a stable waterbody ID, class, footprint, water plane, bed treatment, and an explicit outlet or closed-basin status. Feed that description into existing protection and connected drainage APIs without a Terrain → Hydrology → Terrain dependency cycle. Existing ocean, native lake and lava cases can retain their adapters. [Landform interface][landform] · [Native influence and provider water][terrain] · [Water precedence][hydrology] · [Connected routing][connected]

Acceptance should cover a constant lake level, adequate depth, a spill at the designated sill, a downhill wetted outlet, no highland or dry-shore flooding, and no seam at a chunk or province edge. Check the visual approach from the escarpment and forest. Pair this pilot with one terrain-recipe revision and a frozen template manifest so old seeds retain their original placement rules.

### Then expand by terrain behavior

| Addition | What belongs in the terrain data | What the shared generator should supply |
| --- | --- | --- |
| Low-relief plains | Wide, linearly scaled creek draws, divides and subtle local relief. Try Fox Creek in the Flint Hills. | Existing transition and mountain-apron behavior, stream routing, soil and vegetation. Limit additional relief where it would overwhelm a shallow draw. |
| Appalachian ridges | Oriented ridge spacing, complete saddles and tributary hollows, such as a cross-section of Massanutten and Fort Valley. | Compatibility with neighboring lowland drainage and the current hardwood/ecology recipe. Preserve the meaningful parallel axes when placing the crop. |
| Plateau rims and tarns | A broad table surface, scarp and benches, optional basin outlines. Grand Mesa and Crag Crest offer all three. | Shared basin typing, rim outlets, talus and regional surface materials. Linear relief preserves the top’s grade. |
| Temperate coast | Fine shoreline and river-mouth masks plus land elevations. Rialto–Quillayute is a strong first coastal fixture. | Datum-aligned tidal or ocean water, freshwater continuity, cliff recess and rooted sea stacks. Compensate for any missing measured bathymetry with an explicitly generated shelf. |
| Tropical islets, reefs and jungle | A separately sampled land/shore mask and, where available, seabed depths and reef outlines. Wayag tests tiny islands, and Kauaʻi or El Yunque tests ridge and valley detail. | Reef ecology, lava and crater behavior where applicable, fine island details, appropriate material and canopy. Ground steep towers in geometry features when the raster would erase their width or an overhang. |
| Regional mountain geology | Store a per-template rock-family hint with provenance or use an explicitly authored stylistic class when no geological data has been reviewed. | Pass the class through the existing geology, surface and ecology rules. Return Sierra-style pale granite or Cascade-style volcanic material as range character inside the Mountains province. |

For every new crop, define which landform relationships must survive downsampling, the fitting scale and edge behavior, and the acceptable relief range after placing it. Preserve shorelines and water levels in their own data channels at a resolution appropriate to the smallest feature. A long-term regional river graph could connect a range valley, the intervening plains and a coast. Build that on the existing coarse routing and per-province outlet information. Establish reliable local outlets and test mountain-to-lowland continuity before investing in continental-scale accumulation. [Terrain extension guide][original-extension] · [Wilds candidate design][wilds-design] · [Watershed][watershed] · [Connected drainage][connected]

## 6. Verification and rollout

### What this audit checked

- Read the original design and Granite Highlands PDFs, the original running design and preset, and the Wilds handoff, terrain design, source and relevant packaged assets. Checked both current template indexes against the bundled files and compared the mountain biome registry change across packaged versions. The repository also contains historical documents and old generated outputs. Release claims here use the current recipe and code or are labeled historical.
- The standard offline Gradle command stopped before running tests because the wrapper could not open its lock in the user Gradle cache. As a fallback, Java 25 compiled **233 current Wilds main/test source files** using the existing dependency classpath. The standalone `WorldgenRegression mountainbiomelocate` and `WorldgenRegression wilds` scopes, run against those fresh classes and current resources, both exited **0**. The locator fixture covered environments 12 and 13 with a stand-in biome registry. The layout-9 true-scale fixture uses environment 12, terrain 20 and seed `8675309`. It checked eight ranges, five outer climbs, crystal caverns, Red Canyon places and the historical spring fixtures. This run covers engine behavior. Full Minecraft GameTests, an environment-13 generation pass through the entire Fabric server, client or distant-preview parity and a performance profile remain outside the results. [Locator fixture][locate-check] · [True-scale fixtures][wilds-checks] · [Locator run][audit-locate-log] · [Wilds run][audit-wilds-log]
- A separate Java probe sampled the current Canyon BCT grids with the production interpolation method and confirmed the negative-relief/`NaN` witness in section 3. It does not establish the frequency or location of affected playable columns. [Loader][templates] · [Canyon composition][red-topo]

### Suggested sequence for implementation

1. **Capture current signatures and timing.** Parameterize `ChunkGenBench` first. It currently constructs an 8 / 12 / 15 world, before the DEM routes, and uses historical witnesses. Add 9 / 13 / 20, representative real ranges and canyon places, outer aprons, wet coasts, rivers and a procedural plains control. Keep 8 / 12 / 15 as a useful historical control. Report cold context creation, cold template loads, warm column sampling and full chunk stages separately. Record the seed, revision tuple, JVM, workload, samples per second, median and tail latency, heap and allocations. Use the existing `engineJfr` hook to find where to spend effort. [Chunk benchmark][bench] · [Gradle verification task][gradle]
2. **Apply output-preserving changes one at a time.** Start with redundant canyon metadata and preparation, then the no-effect apron gates and clear constructor-time recipe choices. Compare existing sampled outputs bit-for-bit where possible, and compare stable block, biome and water signatures in real chunks. Include chunk borders, load order, worker concurrency and older recipe fingerprints. Exercise separately seeded worlds to catch state leaking across contexts.
3. **Freeze catalog rebuilds and repair the butte issue under a new revision.** Make the builder choose one versioned set explicitly, validate staged assets and retain the old set checksum. Give output changes their own gameplay review. Capture a world-space butte-overlap fixture and a canyon-water seam fixture, so future nibbling at these paths stays observable.
4. **Add the inland-lake pilot.** Run its containment, outlet and border tests, then compare native chunks, height queries, shore vegetation and the distant preview sampled from the same coordinates. Check the current preset in full Minecraft as well as at engine level. Once the contract holds, test one low-relief prairie tile and one coast before scaling up the catalog.
5. **Make save support a release decision.** Verify new chunks next to existing chunks and registry loading in representative early Wilds saves, terrain 16–19 saves if offered, and the 0.8.0/0.8.1 pair. Keep unsupported combinations documented. Deleting a recipe or registry resource becomes a deliberate release change with a defined migration or support cutoff.

[vision]: <../../../Backcountry Design philosophy and vision.pdf>
[granite-brief]: <../../../Province Design_ Granite Highlands.pdf>
[original-preset]: ../../backcountry/src/main/resources/data/backcountry/worldgen/world_preset/backcountry.json
[original-dimension]: ../../backcountry/src/main/resources/data/backcountry/dimension_type/overworld.json
[original-context]: ../../backcountry/src/main/java/com/owenbard/backcountry/worldgen/WorldgenContext.java
[original-terrain]: ../../backcountry/src/main/java/com/owenbard/backcountry/terrain/engine/TerrainEngine.java
[original-generator]: ../../backcountry/src/main/java/com/owenbard/backcountry/worldgen/BackcountryChunkGenerator.java
[original-design]: ../../backcountry/docs/NATURAL_TERRAIN_DESIGN.md
[original-architecture]: ../../backcountry/docs/ARCHITECTURE.md
[original-extension]: ../../backcountry/docs/TERRAIN_EXTENSION_GUIDE.md
[wilds-readme]: ../README.md
[handoff]: ../handoff.md
[wilds-design]: WILDS_DESIGN.md
[terrain20]: TERRAIN_20_TRUE_SCALE.md
[real-ranges]: REAL_TOPOGRAPHY_RANGES.md
[real-canyons]: RED_CANYON_REAL_PLACES.md
[wilds-preset]: ../src/main/resources/data/backcountry_wilds/worldgen/world_preset/backcountry_wilds.json
[wilds-tall]: ../src/main/resources/data/backcountry_wilds/dimension_type/overworld_tall.json
[wilds-short]: ../src/main/resources/data/backcountry_wilds/dimension_type/overworld.json
[preset-tag]: ../src/main/resources/data/minecraft/tags/worldgen/world_preset/normal.json
[advanced-preset]: ../src/main/resources/data/backcountry_wilds/worldgen/world_preset/advanced_divide.json
[legacy-preset]: ../src/main/resources/data/backcountry_wilds/worldgen/world_preset/backcountry_wilds_legacy.json
[granite-preset]: ../src/main/resources/data/backcountry_wilds/worldgen/world_preset/granite_highlands.json
[ranges16]: ../src/main/resources/backcountry_wilds_topography/ranges/index.txt
[ranges19]: ../src/main/resources/backcountry_wilds_topography/ranges19/index.txt
[canyon-index]: ../src/main/resources/backcountry_wilds_topography/canyons/index.txt
[attribution]: ../src/main/resources/backcountry_wilds_topography/DATA_ATTRIBUTION.md
[gradle]: ../build.gradle
[registry]: ../src/main/java/com/owenbard/backcountry_wilds/Backcountry.java
[core]: ../src/main/java/com/owenbard/backcountry_wilds/core/BackcountryCore.java
[bounded]: ../src/main/java/com/owenbard/backcountry_wilds/core/BoundedCache.java
[context]: ../src/main/java/com/owenbard/backcountry_wilds/worldgen/WorldgenContext.java
[generator]: ../src/main/java/com/owenbard/backcountry_wilds/worldgen/BackcountryChunkGenerator.java
[biomes]: ../src/main/java/com/owenbard/backcountry_wilds/worldgen/BackcountryBiomeSource.java
[density]: ../src/main/java/com/owenbard/backcountry_wilds/worldgen/TerrainDensity.java
[stamp]: ../src/main/java/com/owenbard/backcountry_wilds/worldgen/WorldgenVersionStamp.java
[dh]: ../src/main/java/com/owenbard/backcountry_wilds/integration/DistantHorizonsIntegration.java
[province-engine]: ../src/main/java/com/owenbard/backcountry_wilds/province/engine/ProvinceEngine.java
[commands]: ../src/main/java/com/owenbard/backcountry_wilds/command/ProvinceCommands.java
[terrain]: ../src/main/java/com/owenbard/backcountry_wilds/terrain/engine/TerrainEngine.java
[landform]: ../src/main/java/com/owenbard/backcountry_wilds/terrain/detail/TerrainLandform.java
[major]: ../src/main/java/com/owenbard/backcountry_wilds/terrain/landforms/MajorRangeLandform.java
[templates]: ../src/main/java/com/owenbard/backcountry_wilds/terrain/landforms/TopoTemplates.java
[red-topo]: ../src/main/java/com/owenbard/backcountry_wilds/terrain/engine/RedCanyonTopography.java
[red-terrain]: ../src/main/java/com/owenbard/backcountry_wilds/terrain/engine/RedCanyonTerrain.java
[hydrology]: ../src/main/java/com/owenbard/backcountry_wilds/hydrology/engine/HydrologyEngine.java
[watershed]: ../src/main/java/com/owenbard/backcountry_wilds/hydrology/engine/WatershedEngine.java
[connected]: ../src/main/java/com/owenbard/backcountry_wilds/hydrology/engine/ConnectedDrainage.java
[surface]: ../src/main/java/com/owenbard/backcountry_wilds/surface/engine/SurfaceEngine.java
[vegetation]: ../src/main/java/com/owenbard/backcountry_wilds/vegetation/engine/VegetationEngine.java
[tint]: ../src/client/java/com/owenbard/backcountry_wilds/client/BackcountryClient.java
[builder]: ../src/test/java/com/owenbard/backcountry_wilds/TopoTemplateBuilder.java
[bench]: ../src/test/java/com/owenbard/backcountry_wilds/worldgen/ChunkGenBench.java
[wilds-checks]: ../src/test/java/com/owenbard/backcountry_wilds/WildsChecks.java
[locate-check]: ../src/test/java/com/owenbard/backcountry_wilds/MountainBiomeLocateChecks.java
[summit-check]: ../src/gametest/java/com/owenbard/backcountry_wilds/WildsSummitGameTest.java
[game-presets]: ../src/gametest/resources/data/minecraft/worldgen/world_preset/flat.json
[audit-locate-log]: ../build/architecture-audit/mountainbiomelocate.log
[audit-wilds-log]: ../build/architecture-audit/wilds.log
