# Backcountry Wilds design

This document describes the Backcountry Wilds 0.8.1 baseline (layout 9, environment 13, terrain 20). See [terrain 21](TERRAIN_21_REGIONAL_TOPOGRAPHY.md) for the 0.9.0 regional elevation changes, and [0.10.0](TERRAIN_22_0.10.md) for layout 10 (frequent mountains and warm regions), environment 14, terrain 22 (true-scale regional places, valley tails, no-repeat rotation), the spawn finder, the Distant Horizons fix and the shared regional caches. See [0.11.0](TERRAIN_23_0.11.md) for terrain 23, which includes reshaped real ranges and longer, smoother, meandering rivers. [0.11.1 adds Wilds previews to Turbo's horizon-first scheduler](DH_TURBO_HORIZON_0.11.1.md).

Backcountry Wilds is a Fabric world generator for Minecraft 26.2. It is a separate fork of Backcountry 1.4.2 with its own mod id (`backcountry_wilds`), world preset, biomes and registry entries, so both mods can be installed in separate profiles. Its goal is a believable wild continent: large mountain ranges laid out from real elevation data, red canyon country built from real places, green islands, lake forests, and plains, all tied together by one drainage network and one set of block palettes.

This document explains how the generator works from the top down. The [handoff](../handoff.md) covers how to build, test, render and ship it.

## 1. The world at a glance

- **Height.** The Overworld runs from Y-64 to Y1983 (`backcountry_wilds:overworld_tall` dimension type). Sea level is Y64. Lowland plains sit around Y80 to Y130. True-scale mountain summits reach about Y500 to Y850.
- **Provinces.** The map is a grid of province cells 2,240 blocks apart with jittered sites and 650-block transition bands. Each cell belongs to one province, and each province owns its terrain shape, rock, soil, climate, vegetation and biomes.
- **One recipe.** Every system reads the same seeded fields in a fixed order. A chunk, a Distant Horizons preview and a test probe always get the same answer for the same column, whatever order chunks are generated in.

### Provinces in 0.8.0

| Province | Id | What it is |
| --- | --- | --- |
| Mountains | `northern_divide` | True-scale real mountain ranges with foothills, forests on the slopes, rock ledges and snowy tops. Since layout 9 it also takes in the old Granite Highlands and Cascade Wilderness. |
| Red Canyon Country | `red_canyon_country` | Sandstone plateaus, mesas, washes and 29 real canyon, butte and desert-range places. |
| High Plateau | `high_plateau` | High grassy tablelands with broken cliff bands. |
| Great Northern Forest | `great_northern_forest` | Glacial lake country with shield hills and spruce forest. |
| Appalachian Highlands | `appalachian_highlands` | Old, rounded hardwood ridges. Paired with the Northern Forest as "Wooded Uplands". |
| Ancient Rainforest | `ancient_rainforest` | Wet coast with ravines, coves and sea stacks. |
| Tropical Archipelago | `tropical_archipelago` | Folded green islands, reefs, cays and volcanoes. |
| Meadow and Plains | `meadow_plains` | Open rolling country that separates contrasting regions. |

Granite Highlands and Cascade Wilderness still exist as code and data, because worlds made before layout 9 use them. In layout 9 worlds they never appear, and the `/backcountry_wilds provinces` list and `locate` suggestions leave them out.

## 2. Revisions and saved worlds

Every behaviour change is gated by one of three revision numbers. A world stores the revisions it was created with in its generator settings, so old worlds keep generating the same terrain after an update.

| Revision | Current | Controls |
| --- | --- | --- |
| `layout_revision` | 10 | Province placement: cell size, pairing, merging. |
| `environment_revision` | 14 | Biomes, trees, groves, ground cover and decoration. |
| `terrain_revision` | 23 | Height field, landforms, surfaces, snow and treeline. |

The maximums live in `core/WorldgenRevisions.java`. The preset `data/backcountry_wilds/worldgen/world_preset/backcountry_wilds.json` sets what new worlds get. The rule is: **never change what an existing revision does.** New behaviour goes behind `terrainRevision>=N` (or the layout or environment equivalent) with a bumped number.

The one exception in 0.8.0 is biome ids. The old mountain biomes (`divide_*`, `cascade_*`, `foothills`, `upper_montane`) were merged into four new ones, so 0.7.0 worlds lose their mountain biomes. Make new worlds for 0.8.0.

Wilds revision history:

| Terrain | Version | Change |
| --- | --- | --- |
| 13 | 0.1.0 | Wilds fork: wide foothill pedestal, offset shoulders, sharp upper crest. |
| 14–15 | 0.2.0–0.3.0 | Branching procedural ranges (`MajorRangeLandform`), super ranges, horns, domes. |
| 16 | 0.4.0 | Ranges laid out from 36 real-range elevation templates. |
| 17 | 0.5.0 | 29 real places in Red Canyon Country. |
| 18 | 0.6.0 | Play-test fixes: edge budget, calmer rock, natural beds, soft red colour ramp, rivers in canyons. |
| 19 | 0.7.0 | Detail pass: unblurred ridge networks, broad summits, snow on faces, textured rock, soil mosaic. |
| 20 | 0.8.0 | True scale (1/6), merged mountain regions, foothill apron, wooded slopes with ledges, higher treeline and snow line. |
| 21 | 0.9.0 | 62 regional landscapes in six provinces. |
| 22 | 0.10.0 | Regional places at true 1/6 scale with valley tails; no-repeat template rotation. |
| 23 | 0.11.0 | Real-shape mountain ranges with rolling skirts, longer and smoother rivers. |

## 3. The generation pipeline

`BackcountryChunkGenerator.createState` builds one `WorldgenContext` per world seed. The engines are created in this order, and each only reads the ones before it:

```
ProvinceEngine → TerrainEngine → ClimateEngine → HydrologyEngine → VegetationEngine → SurfaceEngine → LandscapeDecorator
```

1. **ProvinceEngine** decides which province owns each column and how strongly (influence weights that blend over the transition band).
2. **TerrainEngine** computes the height of each column. Each province has a landform (`terrain/landforms/*`); the engine blends their heights by influence, then adds the cross-province pieces (mountain apron, red canyon cuts, alpine basins, gullies and detail relief).
3. **ClimateEngine** gives temperature and moisture from the province baseline, elevation (lapse rate), aspect and valley shelter.
4. **HydrologyEngine** routes water downhill over the finished height field: creeks, rivers, lakes, springs and waterfalls.
5. **VegetationEngine** decides canopy and understory density from province, elevation, slope, moisture and patch noise.
6. **SurfaceEngine** picks the top block, soil depth, rock, snow and talus for every column.
7. **LandscapeDecorator** places trees, shrubs, boulders, logs, flowers and grasses. Features use global anchors with halos wide enough for the biggest crown, so neighbouring chunks rebuild the same tree.

Underground, the generator hands off to a seed-bound vanilla `NoiseBasedChunkGenerator` for caves, aquifers, ores and structures. Vanilla density blends into the mountain mass between Y24 and Y48.

## 4. Provinces and layout 9

### Cells and influence

`ProvinceEngine` divides the world into cells of 2,240 blocks (`ProvinceEngineSettings(2_240, .68, 650)`: cell size, site jitter, transition width). Each cell has a jittered site. A column's province weights come from the nearby sites, warped by large-scale noise so borders wander, and smoothed over the 650-block transition band. `influenceAt(x, z, style)` returns the summed weight of a terrain style at a column. Almost every later system blends by these weights, which is why borders fade instead of cutting.

### Which province a cell gets

`selectProvince(cellX, cellZ)`:

- **Layout 8** uses a fixed slot pattern. Neighbour pairs always sit side by side: Cascade with Ancient Rainforest ("Pacific slope"), and Great Northern Forest with Appalachian Highlands ("Wooded Uplands"). The other provinces fill the remaining slots.
- **Layout 9** adds mountain blocks on top of that pattern. The world is grouped into blocks of 3×3 cells (about 6,720 blocks square). A seeded hash makes about a quarter of the blocks (`MOUNTAIN_SHARE = 0.25`) into mountain blocks; all nine cells become the Mountains province. Outside mountain blocks, any cell the old pattern made Granite, Cascade or Divide is swapped for a seeded lowland province. Neighbouring mountain blocks join into longer mountain chains.
- **Layout 10** groups cells into 4×4 super cells. A temperate super cell holds one 3×3 mountain block at a seeded corner (72% of them), so mountain regions are usually 1.5 to 3 km apart. A broad warmth field, read for each cell, makes about a quarter of the world warm country, where Tropical Archipelago and Red Canyon Country mix and no Mountains province appears. See [0.10.0](TERRAIN_22_0.10.md).

This is why mountains are now large: one real range at 1/6 scale is about 4,000 to 6,000 blocks long, and a mountain block (6,720 blocks) is big enough to hold it with room to climb up to it.

## 5. Mountains (`MajorRangeLandform`)

The Mountains province height comes from `terrain/landforms/MajorRangeLandform.java`. Since terrain 16 it lays real mountain ranges onto the map.

### Real-range templates

Each template is a grid of 208 cells along the range's long axis, built offline from open elevation data by `TopoTemplateBuilder` (see [Real-topography ranges](REAL_TOPOGRAPHY_RANGES.md)). It stores, per cell, the relief from 0 (the range's low country) to 1 (its highest summit), and a drainage share (how much the cell is a valley bottom). `index.txt` records each template's real cell size in metres (`cellMeters`, 80–190 m) and its real relief in metres (`reliefMeters`, about 1,100 m for the Wind Rivers up to 4,450 m for Saint Elias). Terrain 19 and 20 use the `ranges19` set, which keeps real ridge and valley networks without heavy blurring.

The 36 ranges are: Wind River, Tetons, Bighorns, North Cascades, Glacier Peak, Sierra Nevada (Whitney), Yosemite, Kings Canyon, Sequoia, Denali, Ruth Gorge, Hunter and Foraker, Hayes Range, Revelation Mountains, Kichatna Spires, Arrigetch Peaks, Chugach, Saint Elias, Canadian Rockies, Glacier National Park, San Juans, Sawtooths, Eagle Cap, Bernese Oberland, Pennine Alps, Mont Blanc, Annapurna, Everest (Khumbu), Karakoram (K2), Fitz Roy, Torres del Paine, San Valentín, San Lorenzo, Cerro Castillo, Tronador and Cordillera Darwin.

### True scale (terrain 20)

Owen chose 1/6 of real size horizontally with heights close to the same ratio. In code (`wide` mode):

- `H_METRES_PER_BLOCK = 6`: one block is 6 m across. A template's block scale is `cellMeters / 6` (±5%), so a 208-cell, 130 m/cell range is about 4,500 blocks long.
- `V_METRES_PER_BLOCK = 5`: one block is 5 m up, a mild 1.2× exaggeration. The range's peak height in blocks is `reliefMeters / 5`, so the Wind Rivers rise about 240 blocks above their foothills and Everest about 760 before the summit ease.
- Super ranges are off in this mode: real relief already gives the variety.

Before terrain 20, ranges were squeezed into their province core (about 1/8 across) and exaggerated about 2.5× in height, which made them steep "monoliths" erupting from the plain. True scale keeps the real slopes: if the real mountain is a cliff, it is a cliff in game; if it is a long ridge with side valleys, so is the game version.

### Laying out a range

`rangeAt(cellX, cellZ)` builds at most one range per mountain block, on the block's middle cell, centred on the block with a little jitter. `topoLayout` then:

1. Picks a template from the seed and mirrors it half the time.
2. Finds the connected Mountains core around the centre and its long axis (`coreFootprint`), and turns the template roughly along it with wide jitter.
3. Shifts the placement so the template's highest summit lands near the middle of the block, giving every side room to climb.
4. Records the bounding box, including the foothill skirt, so columns can skip ranges that cannot reach them.

### Height of one column (`build`)

For each column the landform:

1. Starts from a rolling **foothill floor** around Y100 (±49 from broad noise).
2. Warps the sample point gently, so template edges never read as straight lines.
3. Evaluates every range in the 7×7 cells around (`rangesAround`, ring 3) with `topoRidge`. That gives the template relief plus a **pedestal**: a broad skirt 1,300 blocks past the template, at up to 30% of the range's height, so the range stands on rising foothills.
4. Joins overlapping ranges with a smooth union, so where two ranges meet the valleys round off instead of creasing.
5. **Eases the summits** above half the peak height (`tanh` knee), so peaks stay sharp-edged but do not become needles.
6. Adds **broken rock and fins**, small procedural relief that grows with height, so faces are rough rather than smooth.
7. Applies the **province blend** (`room^0.3`) and the **edge grade**: the whole relief is scaled down near the edge of the mountain region so the climb from the region edge averages a grade of about 0.42 (`WIDE_EDGE_GRADE`). Ridges and valleys keep their shape while they rise.

Valley bottoms in the template feed the drainage field, which the hydrology and gully erosion use.

### The foothill apron (terrain 20)

A real range does not start at a province line. `apronAt(x, z)` gives the land around each range a rolling rise: up to 20% of the range's height, reaching 2,300 blocks past the template, broken into swells and benches by broad noise. `TerrainEngine.withApron` adds it to the neighbouring provinces, weighted by how little Mountains influence the column has. It leaves coasts, sea floors (below Y66) and tropical islands alone. The result is plains that climb slowly over several thousand blocks into foothills, then into the range.

## 6. Other landforms

- **Red Canyon Country** (`RedCanyonTerrain`, `RedCanyonTopography`, `RedCanyonDrainage`, `SandstoneStrata`): low continental floor, plateaus with canyon cuts, mesas and buttes, washes. Since terrain 17 a 2,600-block grid places real places (canyons replace the ground, butte fields level then add, desert ranges add, all kept below Y640). Terrain 19 made washes broad swales and fades canyons toward the province edge.
- **High Plateau** (`HighPlateauLandform`): high tablelands with ragged, broken cliff bands.
- **Great Northern Forest** (`NorthernTerrain`): shield hills, glacial lakes, islets and pale lakeside headlands.
- **Appalachian Highlands** (`AppalachianHighlandsLandform`): long, worn parallel ridges.
- **Ancient Rainforest** (`AncientRainforestLandform`): rolling uplands, ravines, coves, tidal flats and rooted sea stacks.
- **Tropical Archipelago** (`TropicalIslandLandform`, `AdvancedTropicalLandform`): islands with fluted green spines, reefs, cays and volcanic bowls.
- **Meadow and Plains** (`MeadowPlainsLandform`): gentle rolling country.
- **Shared detail**: `GullyErosion` (calm mode since terrain 19), `AlpineBasins` (cirque lakes), `SpringShelves` (spring benches with waterfalls), `BedrockLandforms`, `LowlandRelief`, `MountainFaceRelief`.

## 7. Water

`HydrologyEngine` and `WatershedEngine` route water over the finished height field. Jittered 32-block nodes route toward lower ground, and a bounded upstream count separates creeks from rivers. Reaches are smooth curves with a non-increasing grade and limited incision (at most eight blocks), so rivers follow valleys instead of trenching ridges. Sinks get a spill search and an exact containment check, so lakes fill to a single level below their spill point and never clip at chunk edges. Red Canyon rivers prefer the real canyon floors. Spring shelves add small benches with an upper pool, a falling-water lip and a plunge pool.

## 8. Surfaces, rock and snow

`SurfaceEngine` makes one decision per column: top block, soil depth, rock, snow and talus. The geology helpers pick the rock:

- `GrayStoneGeology` (mountains): stone and andesite interleaved in patches tens of blocks wide, with small lenses of diorite and tuff. Beds are warped and pinch out so no face shows ruled lines.
- `RedCanyonGeology` and `SandstoneStrata`: sandstone, terracotta and red sand beds with a soft colour ramp into neighbouring country.
- `CascadeGeology`: darker volcanic rock, still used by old worlds.

Mountain columns since terrain 20:

- **Grass and forest soil hold on steep slopes.** Rock shows where the slope passes a ragged limit (about 45°, varied by two noise scales and a per-block jitter), so faces break into ledges and bands with grass between them.
- **Alpine band.** Grass thins out between about Y380 and Y520; above Y530 (±40) the ground is rock.
- **Snow line around Y480.** Aspect, basin shelter and noise move it. Higher up, snow holds on steeper rock and the field edges are frayed into small patches.
- **Soil mosaic.** Forest floor mixes grass with small clusters of podzol and coarse dirt.

## 9. Vegetation

`VegetationEngine` gives canopy and understory density. On the mountains since terrain 20, trees grow on slopes up to a grade of about 1.4, thinning toward a ragged treeline that fades out around Y490 and ends at Y500. `AlpineEcology` caps tree roots below its upper limit (Y460 for mountains at terrain 20, Y295 before) and shrinks trees near it. Meadow clearings, tree clusters and wet pockets come from separate noise fields. `LandscapeDecorator` and `TreeGeometry` build the actual trees with age cohorts and solved leaf distances.

## 10. Biomes

`BackcountryBiomeSource` maps each column to a biome from its province, elevation zone and water. Biomes affect sky, grass colour, mob spawning and `/locate biome`. The mountain biomes since 0.8.0 are:

| Biome | Name in game | Where |
| --- | --- | --- |
| `backcountry_wilds:montane_forest` | Mountains: Montane Forest | Lower and middle mountain slopes |
| `backcountry_wilds:subalpine` | Mountains: Subalpine | Near the treeline |
| `backcountry_wilds:alpine` | Mountains: Alpine | Rock and snow above the treeline |
| `backcountry_wilds:mountain_lake` | Mountains: Mountain Lake | Lakes in the mountains |

Other provinces keep their own biomes (38 biome files in total).

Environment 13 uses the regional surface biome throughout each column. Ocean and reef biomes follow the coast, while mountain biome IDs require a mountain column. Alpine begins at the local upper vegetation limit, and Subalpine begins 75 blocks below it. The surface lookup respects that elevation band after biome-edge dithering. Environment 12 retains its saved biome generation.

## 11. Commands

- `/backcountry_wilds provinces` lists the provinces this world can generate.
- `/backcountry_wilds where` names the provinces and weights at your position.
- `/backcountry_wilds locate <province> [mountains|cirque|island|volcano]` finds the nearest province or landmark. Asking for `granite_highlands` or `cascade_wilderness` in a layout 9 world finds the mountains.
- `/locate biome backcountry_wilds:<id>` searches for surface destinations in layout 9, including existing 0.8.0 worlds. It reports no match when the closest suitable terrain is beyond the 6,400-block search range.

## 12. Distant Horizons

`integration/DistantHorizonsIntegration` samples the same world recipe for distant terrain: ground, water, biome and simplified tree crowns. Enable **Surface Only** generation. It is not revision-gated; it always matches the world's saved revisions. Since 0.10.0, previews are labelled with the final `LIGHT` step, so Distant Horizons 3.4.0 counts the nearest ring as complete and draws it.

## 13. Real terrain candidates

| Province | First terrain tile | Features to carry into Wilds |
| --- | --- | --- |
| Great Northern Forest | Lake of the Clouds and the Escarpment, Michigan | Retain the long lake, Big Carp River outlet, cliff-backed forest and small peninsulas. Use Isle Royale's parallel ridges and long islets for a second tile. [Michigan DNR](https://www.michigan.gov/dnr/places/natural-areas/porcupine-mountains) · [Isle Royale NPS](https://www.nps.gov/isro/learn/nature/geology-and-soils.htm) |
| Appalachian Highlands | Grandview at New River Gorge, West Virginia | Keep one broad, deeply incised river bend and wooded side hollows. [NPS](https://www.nps.gov/thingstodo/hike-the-grandview-rim-trail.htm) |
| High Plateau | Grand Mesa and Crag Crest, Colorado | Use the long, mostly level upper surface, chains of tarns, irregular rim and benches below it. [USGS](https://pubs.usgs.gov/of/1967/0282/report.pdf#page=29) |
| Ancient Rainforest | Rialto Beach and the Quillayute mouth, Washington | Use the rocky shore and broad river mouth, and place sea stacks as individual features where the elevation grid would erase their width. [NPS](https://www.nps.gov/olym/planyourvisit/visiting-mora-and-rialto.htm) |
| Tropical Archipelago | Kalalau Valley and the Nāpali coast, Kauaʻi | Preserve the fluted ridges and valleys ending at the sea. Keep separate shoreline and reef data. [Hawaiʻi State Parks](https://dlnr.hawaii.gov/dsp/parks/kauai/napali-coast-state-%20wilderness-park/park-info/) · [OpenTopography lidar](https://portal.opentopography.org/datasetMetadata?otCollectionID=OT.012014.26904.2) |
| Meadow and Plains | Tallgrass Prairie National Preserve, Kansas | Carry over the subdued Flint Hills ridgelines and stream draws while leaving broad open country for transitions. [NPS](https://www.nps.gov/tapr/planyourvisit/nature-trails.htm) |

Start Lake of the Clouds with a crop that includes the escarpment and the outlet. Use a USGS 3DEP bare-earth elevation model for relief and a waterbody outline for the lake. Keep the lake surface flat below the outlet sill, preserve some underwater depth with the existing hydrology, then blend the perimeter into the province. Forest, bogs and scenic details can use the Wilds ecology. [USGS elevation data](https://www.usgs.gov/faqs/what-types-elevation-datasets-are-available-what-formats-do-they-come-and-where-can-i-download) · [USGS hydrography](https://www.usgs.gov/3d-hydrography-program/access-3dhp-data-products)

## 14. Other open work

- Regional rock flavour inside the merged mountains (granite or volcanic ranges).
- A clearer view of rivers leaving the mountain valleys into the plains.
