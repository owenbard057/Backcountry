# Terrain 20: true-scale mountains

Backcountry Wilds 0.8.0 publishes terrain 20 and layout 9. It answers Owen's 0.7.0 play test: mountains erupted straight out of flat plains, were too vertical and horizontally compressed, and read as rounded stone monoliths. He chose 1/6 of real size horizontally with heights close to the same ratio, and asked to merge every province that could be merged. Worlds made before 0.8.0 keep their terrain, but their mountain biome ids no longer exist, so make new worlds.

## What was wrong

Measured on terrain 19: real-range templates were fitted into their province core, about 1,000 blocks across, which put them at roughly 1/8 of real size horizontally. Their height was set separately (820–950 blocks for an ordinary range), about 1/2.5 of real relief. That 3× vertical exaggeration on a squeezed footprint made every range a steep block rising from the plain.

## What changed

| | Terrain 19 | Terrain 20 |
| --- | --- | --- |
| Horizontal scale | fitted to the province core (~1/8) | 6 m per block (1/6), ±5% |
| Vertical scale | fixed 820–1,650 blocks | real relief ÷ 5 m (1/5) |
| Range length | ~1,500–2,500 blocks | ~3,000–6,000 blocks |
| Mountain region | one 2,240-block cell | a 3×3 cell block (~6,700 blocks) |
| Foothills | pedestal 1.6× the template, 20% | 1,300-block skirt at 30%, plus a 2,300-block apron into neighbours, plus a 0.42 edge grade |
| Super ranges | ~1 in 6 | none (real relief gives the variety) |
| Treeline | Y295 | Y460 to Y500 |
| Bare rock | above Y440, slopes over ~33° | above ~Y530, slopes over ~45° with ragged ledges |
| Snow line | Y365 | Y480 |

### Layout 9

- About a quarter of the 3×3 cell blocks are mountain blocks. All nine cells belong to the Mountains province (`northern_divide`), and one real range is laid on the block.
- Granite Highlands and Cascade Wilderness are merged into the Mountains. Outside mountain blocks, cells that used to be mountains become seeded lowland provinces.
- `/backcountry_wilds provinces` and `locate` suggestions list only provinces the world can generate. Asking for a merged name finds the mountains.

### Biomes

The mountain biomes were merged and renamed: `montane_forest`, `subalpine`, `alpine` and `mountain_lake`, shown as "Mountains: Montane Forest" and so on. The Divide and Cascade biome files, `foothills` and `upper_montane` were removed, and tags and language entries were remapped. `/locate biome` now lists each mountain biome once.

## Code

- `MajorRangeLandform`: `wide` mode (`H_METRES_PER_BLOCK`, `V_METRES_PER_BLOCK`, `WIDE_SKIRT`, `WIDE_PEDESTAL`, `WIDE_EDGE_GRADE`, `apronAt`), one range per mountain block centred on its summit, ring of 3 cells.
- `TerrainEngine.withApron`: lifts neighbouring provinces toward the ranges.
- `ProvinceEngine.selectProvince`, `mountainBlock`, `inUse`: layout 9 blocks and merge.
- `SurfaceEngine`, `VegetationEngine`, `AlpineEcology`: wooded slopes, ledges, treeline and snow line.
- `BackcountryBiomeSource`, biome JSON, tags and `en_us.json`: merged biomes.
- `ProvinceCommands`: filtered province names.

## Checks

`engineTest -PengineScope=wilds` runs `WildsChecks.runTrueScale` on seed 8675309 (one seed, as Owen allowed for this release): no merged provinces appear, mountain cells only in mountain blocks, every range within 6.4 m per block of true scale with its real relief, five ranges that stand at least 150 blocks over their plains with an outer climb no steeper than 0.45 on average, plus the crystal cavern, Red Canyon place and spring fixtures.
