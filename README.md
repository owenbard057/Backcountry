# Backcountry

**A procedural wilderness engine for Minecraft. Real elevation data, routed watersheds, true-scale mountain ranges.**

Version 0.15.0 · Minecraft 26.2 · Fabric · Java 25

![A granite cirque above a still alpine tarn](docs/images/1208_2256.jpg)

Backcountry replaces vanilla noise terrain with its own generator: a layered, deterministic pipeline that models landforms, climate, water, geology and ecology, then writes them into a world that runs from Y-64 to Y1983.

![A river climbing through a flowering valley toward jagged peaks](docs/images/1208_2251.jpg)

## The engine

```
Province → Terrain → Climate → Hydrology → Vegetation → Surface → Landscape decoration
```

- **DEM-derived landforms.** Ranges, canyons, lake districts and salt flats are shaped from reduced real-world elevation templates, blended into seeded terrain so no two worlds match.
- **True-scale mountains.** Ranges sit at 1/6 horizontal scale with matching relief: thousands of blocks long, rising through foothills or straight off the plain.
- **Routed hydrology.** Rivers follow the terrain downhill from spring-fed headwaters. Lakes fill real basins to their spill level. No water is scattered by noise.
- **Climate and ecology.** Elevation, aspect, moisture and temperature drive treelines, snow in couloirs and hollows, and species mix.
- **Deterministic and seam-free.** Seeded, chunk-order independent, thread repeatable.
- **Versioned world recipes.** Layout, environment and terrain revisions are saved with each world, so existing worlds keep generating the way they started.

![A sharp range rising across open water at golden hour](docs/images/1208_1821.jpg)

## The world

| Country | What you find |
|---|---|
| Mountains | Montane forest, subalpine, alpine, cirques, tarns |
| Red Canyon Country | Canyons, buttes, slot canyons, banded strata, salt flats ringing desert peaks |
| Great Northern Forest | Boreal forest and lake districts with islands, bays and narrows |
| Tropical Archipelago | Islands, reefs, beaches, jungle, stratovolcanoes |
| Ancient Rainforest | Old growth, mossed rock, wild coast and sea stacks |
| Meadow & Plains | Wide low country and long glacial lakes |
| High Plateau | Wooded basins and upland meadows |
| Appalachian Highlands | Hardwood ridges and stream coves |

Temperate, cold and frozen seas border the land, and whole regions of snowy country lie thousands of blocks across.

![A volcanic island chain over a warm sea](docs/images/1208_1840.jpg)

![A forest lake draining into a winding river, seen from above](docs/images/1208_0553.jpg)

![Rock walls and sea stacks on a forested shore](docs/images/1207_2049.jpg)

![Snow-streaked summit seen from a dense forest creek](docs/images/1207_1744.jpg)

## Underground

Crystal caverns: huge dry halls of amethyst, pillars and hanging light.

![A vast crystal cavern lit by amethyst clusters](docs/images/1207_2059.jpg)

## Performance

- Parallel river routing, lazy lake flooding and bounded shared caches.
- A dedicated Distant Horizons sampler draws the custom terrain out to the horizon, at full block detail up close.
- Stronghold search answered from the province map, so world loading is not blocked by biome searches.

## Install

1. Minecraft 26.2, Fabric Loader 0.19.3+, Fabric API 0.154.0+26.2, Java 25.
2. Put `backcountry-0.15.0.jar` in `mods/`. Use a fresh profile or instance.
3. Create a new world and pick **Backcountry**. On a server: `level-type=backcountry_wilds:backcountry_wilds`.

Operators can find places with `/backcountry_wilds locate <province> mountains|cirque|island|volcano`, depending on the province.

## Build

```powershell
.\gradlew.bat assemble copyModJar
```

The jar lands in `dist/`.

## Documentation

[0.15.0 release notes](docs/RELEASE_0.15.0.md) · [Architecture](docs/ARCHITECTURE.md) · [Design](docs/WILDS_DESIGN.md) · [Real-topography ranges](docs/REAL_TOPOGRAPHY_RANGES.md) · [Red Canyon places](docs/RED_CANYON_REAL_PLACES.md) · [Maps](docs/maps-0.15)

## Note on the mod id

The display name is Backcountry. The internal id stays `backcountry_wilds` so saved worlds keep loading. The earlier 1.x mod, now called Backcountry Legacy, is on the [`legacy` branch](../../tree/legacy).

## Licence and data

Copyright (c) 2026 Owen Bard. All rights reserved. Elevation templates derive from public and attribution-licensed datasets; see [data attribution](src/main/resources/backcountry_wilds_topography/DATA_ATTRIBUTION.md).
