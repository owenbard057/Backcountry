# Natural terrain overhaul — design document

Living document. Started 2026-12-05. Update it whenever the plan or the code changes.

## 1.4.2 Granite and Cascade mountain faces

Terrain 9 spreads Granite Highlands' valley transition over two overlapping slopes, with regionally variable shoulders and the original floor profile at the center. Cascade Wilderness has wider glacial shoulders and broader ridge bases. Its original narrow profiles contribute where the local rock shape supports steep towers and ribs. Both styles gain oblique recessed gullies on steep upper flanks, attenuated by water protection. This treatment applies by province weight with the existing landscape blends.

## 1.4.1 canopy, terrain and distant previews

Environment 11 gives the Tropical Archipelago three jungle layers. Low trees fill humid gaps, ordinary canopy trees carry smaller overlapping crowns and tall emergents have a long exposed taper, uneven crown lobes and buttress roots embedded in stable terrain. A seeded moisture and opening pattern controls where taller trees can occur. Palm and tiny-cay recipes retain their established spacing. Terrain 8 varies Appalachian ridge spacing and rounds their upper slopes.

The second photo pass introduces intermittent tuff stains on granite, quieter warm rock in Northern Divide, warmer High Plateau and Great Northern exposures, muted Red Canyon pale bed margins, avalanche openings in Cascade conifers, and localized hardwood pockets in Ancient Rainforest. [Photo comparisons and reference credits](photo-audit/README.md)

With the Surface Only plan selected before loading the world, Distant Horizons API 7.2 or later in the 7.x series receives optional preview columns from the Backcountry Overworld generator. These use the world's saved terrain recipe, surface materials, biomes and water elevation. Playable chunks still use the full generator for trees, structures, caves and sharp local cliff detail. The selected Distant Horizons generation method retains control in other modes and presets.

## 1.4.0 photo-led pass

The [photo audit](photo-audit/README.md) compares photographed landforms and ecology with the archived and fresh client views. Environment 10 groups slope debris into larger patches, introduces sporadic pale Red Canyon beds and reef rubble, varies the rainforest forest-floor cover, and moves conifer and broadleaf crowns toward shorter structural limbs and more foliage. Birch retains the previous geometry. Terrain 7 rounds Cascade's internal terrain joins and gives Great Northern rock islets less regular edges and crests.

The new preset keeps layout 7 and adds two explicitly listed families. **High Plateau** uses a rolling raised table divided by deeper connected gorges, broad open meadows, pale exposures and sheltered conifers. **Appalachian Highlands** uses rounded elongate ridges, wooded gaps and moist hardwood stream coves. Each provider supplies original seeded topography through the existing factory and shares the same regional catchments and province blend. All four upland biomes participate in the vanilla Overworld tag, and the two underground classifications retain vanilla stronghold eligibility and placement preference. The original PDF catalogue remains the design reference.

The per-cell province interpolation cache reuses the same sixteen Gaussian-filtered nodes and precomputes the cubic weights. Fixed-order accumulation preserves the earlier interpolation results. Biome lookups share the same result across underground or surface quart levels, and tree decoration rejects impossible candidates before requesting terrain and checks crown extrema once per horizontal column. [Performance evidence](optimization-evidence/REPORT.md)

The remaining catalogue includes Stone Spires, Atlantic Coast Highlands, Tropical Lowlands, Southern Oak Forest, Everglades Wetlands, and Emerald Jungle. The prior 1.3.0 design and its evidence follow.

## Goal

Backcountry should feel like walking through real national parks and wilderness. Three requirements drive this work:

1. **No visible math.** Mountains and volcanoes must not read as noise functions: no smooth contour "worms", stamped ellipses, concentric rings, perfect circles or straight seams.
2. **No big dull areas.** Large plains must carry meaningful variation: rolling ground, swales, low ridges, isolated knobs, regional changes in character.
3. **Excellent transitions (top priority).** Neighbouring provinces/biomes must change over several hundred blocks, with no hard cuts in height, rock, soil, vegetation or grass colour.

Existing worlds must not change. Everything below ships behind new revision numbers (layout 7 / terrain 6 / environment 9), following the project's existing versioning contract: saved generators keep their old revisions.

## How generation works today (summary)

Pipeline: `ProvinceEngine → TerrainEngine → ClimateEngine → HydrologyEngine → VegetationEngine → SurfaceEngine → LandscapeDecorator` (see [ARCHITECTURE.md](ARCHITECTURE.md)).

* **Province layout** (`ProvinceEngine.sampleInfluences`): one province per 3,700-block grid cell, seed jitter only 0.25 of a cell, a single weak domain warp (1,400 blocks at an 18 km wavelength). Weights are a smoothstep of the squared-distance gap to the nearest site, with a 1,050-block `transitionWidth`, which gives a blend band roughly 500 blocks either side of a border.
* **Transition corridors** (`ProvinceTransitionField`): contrasting neighbours get a Meadow & Plains buffer inserted along the border.
* **Terrain**: each province's complete height function is computed and the heights are averaged by province weight. Many detail layers are then added in `AdvancedTerrainAnalysis` (regional erosion pages, bedrock shoulders, lowland relief, face relief, valley relief).
* **Surface/biome**: categorical choices (`cascadeAt`, `rainforestAt`, `sandstoneAt`, biome source) threshold the province weight against noise.

## What the terrain looks like now (evidence)

Rendered with the new developer tool `./gradlew terrainLook` (see "Tooling" below), seed 8675309, current production revisions. Images are in `docs/natural-terrain-evidence/before/`.

| Problem | Where it shows | Cause |
|---|---|---|
| Provinces are rectangles; plains corridors are dead-straight N–S/E–W strips | `province-map-16km.png`, `relief-16km.png` | Low jitter (0.25) on a square grid, and a warp far too weak and too broad for 3.7 km cells. The corridor follows the grid bisector, so it is straight too. |
| Smooth S-shaped scarp lines ("contour worms") across Divide and plains | `divide-closeup.png`, `tropical-islands.png` (top) | `abs(noise)` valley/terrace masks. A threshold of `abs(noise)` always draws a smooth single-frequency curve. |
| Stamped knobs, teardrops and commas scattered everywhere | `granite-3km.png`, `divide-closeup.png`, `cascade-4km.png` | Repeated small radial bumps/outcrops with identical profiles, all at one size class. |
| Ridges are long, smooth, unbranched; no gullies | `cascade-4km.png`, `granite-3km.png` | Mountains are fbm/ridge envelopes plus isotropic detail. Nothing makes small valleys run downhill and branch, which is the signature of real erosion. |
| Islands are lenses on a flat sea floor; cays are perfect circles; a cay chain is identical teardrops | `tropical-islands.png` | Elliptical island masks with smooth falloff, circular cay masks. |
| Straight seam in the tropical sea floor | `tropical-islands.png` (x≈84) | A hard field edge in the tropical/ocean floor. |
| Plains are featureless | `plains-granite-border.png` (top-left), `relief-16km.png` | `MeadowPlainsLandform` has ±14 blocks of relief over ~500-block wavelengths (slopes ≈3%), so it reads as flat. |
| Biome colour lines | in game | Biomes such as Cascade and Ancient Rainforest set their own grass/foliage colours. The biome switch is a noise threshold, so the colour changes along a line, softened only by Minecraft's ≤15-block client blend. |

## Plan: what to change

Priorities follow the brief. Each item names the revision it belongs to.

### 1. Organic province shapes (layout 7) — transitions, top priority

* Raise seed jitter from 0.25 to 0.75 of a cell. The 5×5 neighbour search already covers jitter ≤1.
* Replace the single weak warp with two octaves of domain warp scaled to the cell: ~900 blocks at a ~5.5 km wavelength plus ~320 blocks at ~1.6 km. Borders then meander like real ecoregion boundaries, and corridors follow them.
* **Interfingered borders.** After computing weights, perturb each province's weight with its own low-frequency noise (`w_i' ∝ w_i · exp(β·n_i)`, renormalised). A pure interior (w=1) stays exactly 1, and everything stays continuous. Near a border, one province's ridges reach into the other as spurs, and the other's valleys reach back as embayments. Real ecotones interfinger like this rather than forming a uniform gradient. Because it happens in `ProvinceEngine`, terrain, climate, vegetation, surface and biomes all follow the same fingers.
* Vary the blend width along the border (about 600–1,300 blocks across), so some borders are long gradual ramps and others are tighter.

### 2. Erosion-style mountain detail (terrain 6) — no visible functions

Add a slope-aware **gully filter**, in the spirit of Rune Skovbo Johansen's "fast erosion filter" technique. For each octave, take the local downhill direction of the already-built terrain and add stripes oriented *along* that direction, blended over a jittered cell grid. Gullies then run downhill, converge and branch, and ridges get sharp spurs between them. Each octave uses the slope that includes the previous octaves, which gives a dendritic hierarchy.

* It needs only the local gradient (finite differences of the cached base height), so it is a column-local function: deterministic and chunk-border safe.
* Strength scales with local relief and slope. Flat valley floors, lakes and protected water get none, so hydrology contracts stay intact.
* The same filter makes radial barrancos on volcanoes automatically.

Also reduce the stamped look:

* Damp the `abs(noise)` scarp/terrace lines in new terrain by domain-warping their inputs with a second octave, so a scarp wanders and breaks up instead of tracing one smooth curve.
* Vary knob/outcrop sizes and profiles (log-normal size, random squash/rotation, partial burial).

### 3. Living plains (terrain 6)

Give `MeadowPlainsLandform` a regional "character" field so a plain changes over a few kilometres between:

* **open prairie**: gentle long swells,
* **rolling hills**: 15–35 block hills at 250–600 block wavelengths,
* **hummocky / drumlin ground**: elongated low mounds aligned to a regional ice-flow direction,
* **dissected terrace edges**: low escarpments where a broad upland steps down to a lower plain, cut by the gully filter.

Add occasional isolated knobs/buttes with varied sizes. Make swales feed the existing drainage, since no independent water noise is allowed.

### 4. Volcanoes and islands (terrain 6, follow-up)

* Domain-warp island outlines with 2–3 octaves so coasts have headlands and bays.
* Break cay circles with warped, asymmetric outlines and spits.
* Remove the straight sea-floor seam.
* Volcano cones get radial gullies from the erosion filter, plus a slightly asymmetric, breached crater rim.

### 5. Biome and colour transitions (environment 9)

* Replace the coarse 115-block threshold dithering at province edges with **two-scale dithering**: the same interfingering field as item 1 for broad fingers, plus fine per-quart blue-noise dithering inside the transition band. Minecraft's client biome blend then averages the fine dither into a gradient instead of a line.
* Add intermediate transition biomes with interpolated grass/foliage colours for the pairs that have custom colours (Cascade, Ancient Rainforest), like the existing `red_transition_*` set.

## Order of work

1. Tooling (done): top-down renderer.
2. Layout 7: organic, interfingered province shapes.
3. Terrain 6: gully filter for mountains, volcanoes and plains edges.
4. Terrain 6: plains character field.
5. Islands/volcano outline fixes.
6. Environment 9: biome dithering and transition colours.
7. Build the JAR, run engine and game tests, and do in-game visual checks.

## Tooling

`TerrainLook` (src/test) renders a hillshade, a material map and a province-weight map:

```
./gradlew terrainLook -PlookArgs="<seed> <terrainRevision> <centerX> <centerZ> <span> <step> <outDir> [surface=true|false] [layout] [environment]"
```

Example: `./gradlew terrainLook -PlookArgs="8675309 5 0 0 16384 32 build/look false"` renders 16 km in about 30 s.

## Status log

* 2026-12-05: Explored the code, built the renderer, captured "before" evidence, wrote this plan.
* 2026-12-05: Implemented items 1, 2, 3, 4 (coastlines) and 5, plus richer slope material gradients. Details below.

## What was implemented (layout 7 / environment 9 / terrain 6)

New worlds from the `backcountry` preset use the new revisions. Saved worlds keep their stamped revisions and generate exactly as before.

| Area | Change | Code |
|---|---|---|
| Province borders | Three-octave long-wavelength domain warp, variable transition width, per-province interfingering faded by `4w(1-w)`, then a Gaussian low-pass of the weights on a 64-block lattice read back with a cubic B-spline. Cell jitter .75, base width 1300. Gentler corridor buffer and optional-opening masks. | `ProvinceEngine`, `ProvinceTransitionField` |
| Mountain detail | Slope-aligned gully erosion filter (3 octaves, 150/72/34 block cells, each octave steered by the previous one's slope). Depth follows the province's gully depth and fades near water. Stamped knob relief, worm ravines and crack lines toned down. Dome unions use a smooth max. | `GullyErosion`, `TerrainEngine`, `AdvancedTerrainAnalysis`, `AdvancedGeologicalRecipe`, `MountainValleyRelief` |
| Plains | Regional character field mixing rolling hills, open prairie, drumlin fields aligned to an ice-flow direction, low escarpments, and isolated knobs. | `MeadowPlainsLandform` |
| Islands | Coastline domain warp (720/230/75 block octaves) on island shapes, satellites, cay platforms and cays, faded near volcano summits. | `TropicalIslandLandform` |
| Slope materials | Soil-side ladder grass → coarse dirt/tuff → gravel/rooted dirt → cobble/mossy cobble/cobbled deepslate/blackstone → host rock, ranked by slope exposure with clumped dithering. Gravel scree chutes in gullies, gravel pockets and sparse rock accents on rock faces. Red canyon rock left alone. | `SurfaceEngine.enrichSlopeGradient` |
| Biome colour | Ecotone thresholds dithered at 4-block resolution across the whole blend band, so the client biome blend renders a gradient instead of a line. | `SurfaceEngine.ecotoneThreshold`, `BackcountryBiomeSource` |

### Measured results (seed 8675309, 16 km window)

| Metric | Layout 6 | Layout 7 |
|---|---|---|
| Transition width p5 (10%→90%) | 122 blocks | 389 blocks |
| Share of transitions under 250 blocks | 12.3% | 0% |
| Median transition width | ~700 | ~967 |
| Near-flat share of land | 16.1% | 11.2% |

Evidence images: `docs/natural-terrain-evidence/before/` and `docs/natural-terrain-evidence/after/`.

### Known remaining issues

* A sharp crescent crease in Cascade terrain near (518, 968) on seed 8675309. It comes from the Cascade landform, not the province blend.
* Plains are livelier but still gentle when seen from far away. A stronger escarpment and knob share is easy to tune.
* Cascade and Rainforest could get transition biomes with interpolated grass colours for an even smoother colour change.

### Testing

* `./gradlew engineTest` regression suite.
* `./gradlew terrainLook -PlookArgs="..."` top-down renders.
* `./gradlew runClientGameTest -PvisualProvince=natural [-PvisualSites=a,b]` takes in-game screenshots of the new terrain from the real preset (`NaturalTerrainVisualTest`).

### In-game check (2026-12-05)

The client game test created a fresh world from the real `backcountry` preset and confirmed it stamps layout 7, environment 9 and terrain 6. Screenshots are in `docs/natural-terrain-evidence/in-game/`. The mountainsides show the new grass → coarse dirt → gravel → cobble → rock ladder and gully fluting. The ladder dither reads slightly speckled up close on long uniform slopes; a coarser clump scale would be an easy follow-up. Built JAR: `dist/backcountry-1.3.0.jar`.
