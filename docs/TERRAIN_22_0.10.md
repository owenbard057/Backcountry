# Backcountry Wilds 0.10.0: spawn, Distant Horizons, scale and layout

0.10.0 answers Owen's 0.9.1 play test. New worlds use **layout 10, environment 14, terrain 22**. Worlds made with 0.9.1 or earlier keep their old layout, biomes and terrain, but they also get the spawn, Distant Horizons, `/locate` and speed fixes below.

## Fixes that reach every world

### Spawn on land, no two-minute freeze

Minecraft 26.2 picks the world spawn in `MinecraftServer.setInitialSpawn`. It asks the server's climate sampler where land is, which a custom generator cannot answer, and then fully generates up to 121 chunks while it looks. In Owen's log this took 79 seconds ("Selecting global world spawn…") and still put the player at (8, 100, 8) in the ocean. Codex's land check sat in a different code path that spawn never read.

`mixin/InitialSpawnMixin` replaces that step for Wilds worlds. `worldgen/LandSpawnFinder` reads the terrain, water and slope from the world recipe without generating chunks. It searches outward from the origin on a 48-block grid, up to 12,000 blocks. It takes the first dry spot between Y66 and Y230 with a gentle slope and dry, level ground around it. After 3,000 blocks it also accepts dry but rough ground. The bonus chest still works.

On eight test seeds it found land in 2 to 8 seconds, cold, including first-use setup. Other generators keep the vanilla spawn search. The spawn is chosen only when a world is created, so this changes only worlds made with 0.10.0.

### Distant Horizons gap next to loaded chunks

Distant Horizons 3.4.0 (`SURFACE_THEN_CHUNKS`) needs the nearest LOD sections to reach the FEATURES step. Wilds labelled its previews SURFACE, so Distant Horizons kept requesting those sections again and never drew them, which left the ring next to the loaded chunks empty. Previews are now labelled `LIGHT`, the last step (`DistantHorizonsIntegration.COMPLETE_STEP`). The near-overlap overdraw override now defaults to off. Owen's settings (overdraw prevention 0, no dithered fade, vanilla fade NONE) are fine.

### `/locate biome`

- The search skips columns whose province cannot hold the biome. Mountain searches skip columns whose treeline band (Montane, Subalpine or Alpine) cannot match.
- A result must agree on water: a land biome is never reported in water, and a water biome is never reported on land. That stops results like "alpine at the bottom of a tropical ocean".
- On Owen's seed, `/locate biome backcountry_wilds:alpine` now finds Alpine 5.5k blocks away on a Northern Divide summit in 3 seconds. Subalpine dropped from 88 seconds to 12 seconds. Biomes with no suitable province within the vanilla 6,400-block range return "not found" in under half a second.

### Faster chunk generation

- Regional data (red canyon drainage, the 64-block drainage lattice, province sites and smoothing nodes, place and range layouts) now lives in a world-wide `core/RegionalCache`. A cache on each worker answers repeats, and its misses go to one shared map, so eight chunk workers build each regional value once instead of eight times.
- `core/BoundedCache` is now a two-way set-associative table instead of a linked LRU map. Lookups touch at most two slots and eviction never shifts keys.
- Output is identical: the chunk benchmark signature is unchanged, and the parallel check still matches the serial run.
- Benchmark: 576 contiguous chunks around spawn on 8 workers (`engineTest -PengineScope=chunkbench-contig`). Before: 21.8 s, 26 chunks/s, first 100 chunks in 15.7 s. After: 13.8 s, 42 chunks/s, first 100 chunks in 8.1 s.

## New-world changes

### Organic sand and grass edges (environment 14)

The sand and grass ecotone used a dither keyed to 4×4 block cells, which painted grass squares into sand. Environment 14 uses a field of two noise octaves (about 9 and 23 blocks) with a light per-block jitter, so patches have rounded, irregular outlines.

### Mountains more often, plus warm regions (layout 10)

Cells are grouped into 4×4 super cells, about 9,000 blocks across.

- **Temperate country.** In 72% of temperate super cells, a 3×3 cell mountain block (about 6,700 blocks) sits at a seeded corner, and each block holds one real range. Mountain regions are usually separated by 1.5 to 3 km of lowland. Nearest range summits are 6 to 10 km apart, and some blocks touch to form longer chains.
- **Warm country.** A broad warmth field (calibrated to about 24% of the world) turns whole clusters of cells into warm country, often 15 to 25 km across. Its outline follows each cell, with a small ripple, so the edges are ragged instead of square. Inside, a second field mixes Tropical Archipelago and Red Canyon Country in stretches several thousand blocks long. The only mountains there are Red Canyon's desert ranges.
- On Owen's seed, a 64 × 64 km map is 35% mountains, 8% tropical and 7% red canyon.

### Topographic maps at 1/6 scale (terrain 22)

- All 62 regional templates load and decode (`TemplateProbe`). At 1/6 across and 1/5 up, places are 1,000 to 3,500 blocks long and up to 290 blocks of relief. Each place uses a 3,300-block cell.
- Inland crops fade toward the shore and toward their own sea level. They no longer switch off, which used to leave a step.
- **Valley tails.** Each place's outlet valley, and its deepest inlet notch at least 60° from the outlet, continue past the crop as a meandering trench. The trench falls gently downstream for up to 1,700 blocks before easing out, so rivers carry on into the seeded terrain.

### No repeats nearby

`core/TemplateRotation` assigns templates on the place lattice through a seeded permutation and a stride chosen to push repeats as far apart as possible. With 10 or 11 templates per province, the same map comes back no closer than about 3.2 cells: 10,400 blocks for regional places. The same rotation is used for real mountain ranges and for Red Canyon places.

## World maps

`src/test/java/.../WorldMapLook.java` renders a top-down map: hill-shaded province colours, a coordinate grid, real ranges (triangles), Red Canyon places (diamonds), other real places (dots), the spawn, and dashed lines from each range to its nearest neighbour. Each line is labelled with the summit distance and the lowland gap between the two ranges.

```powershell
java -cp (Get-Content build/test-classpath.txt) com.owenbard.backcountry_wilds.WorldMapLook <seed> 10 14 22 <centerX> <centerZ> <span> <blocksPerPixel> out.png [on|ranges]
```

The 0.10.0 maps are in `docs/maps-0.10/`.

## Checks run

- `chunkbench-run`: signature `91d5320c395e083b` is unchanged, and the parallel check passes. `chunkbench-contig`: signature unchanged.
- `cachelifetime` passes. It was updated for the new cache's capacity bound.
- `legacyfixtures`: the Granite and Red Canyon fixtures pass. The alpha.6 Northern fixture already failed on the untouched 0.9.1 source before this work, and it fails the same way now. It is not caused by 0.10.0.
- Spawn probe on 8 seeds at the old and new revisions: every spawn is on dry land.
- `regionalrelease` (regional topography, red canyon, mountain-biome locate and Wilds checks).
