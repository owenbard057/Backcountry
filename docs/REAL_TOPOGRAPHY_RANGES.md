# Real-topography mountain ranges (terrain 16)

> Terrain 23 (0.11.0) rebuilt all 36 ranges from larger crops with real linear heights, in `ranges23`. See [0.11.0](TERRAIN_23_0.11.md) for the builder, the real-versus-game audit and the new rim skirt.

Backcountry Wilds 0.4.0 publishes terrain 16. Every Northern Divide range now takes its ridge and valley layout from real elevation data of a famous range. The super ranges, horns, granite domes and procedural rock detail remain. Terrain 15 and older worlds keep their procedural ranges.

## Ranges

| Template | Real area |
| --- | --- |
| wind_river | Wind River Range, Wyoming |
| tetons | Teton Range, Wyoming |
| bighorns | Bighorn Mountains (Cloud Peak), Wyoming |
| north_cascades | North Cascades (Picket Range, Challenger, Fury), Washington |
| glacier_peak | Glacier Peak Wilderness, Washington |
| sierra_whitney | Sierra Nevada crest (Mount Whitney), California |
| yosemite | Yosemite Valley and Half Dome, California |
| kings_canyon | Kings Canyon and Monarch Divide, California |
| sequoia | Great Western Divide and Kaweah Peaks, California |
| denali | Alaska Range (Denali), Alaska |
| ruth_gorge | Ruth Gorge and the Moose's Tooth, Alaska |
| hunter_foraker | Mount Hunter and Mount Foraker, Alaska |
| hayes_range | Hayes Range, eastern Alaska Range |
| revelation | Revelation Mountains, Alaska |
| kichatna | Kichatna Spires (Cathedral Spires), Alaska |
| arrigetch | Arrigetch Peaks, Brooks Range, Alaska |
| chugach | Chugach Mountains (Marcus Baker), Alaska |
| wrangell_st_elias | Saint Elias Mountains (Saint Elias, Logan), Alaska and Yukon |
| canadian_rockies | Canadian Rockies (Lake Louise), Alberta |
| glacier_np | Lewis Range (Glacier National Park), Montana |
| san_juans | San Juan Mountains (Sneffels), Colorado |
| sawtooths | Sawtooth Range, Idaho |
| eagle_cap | Eagle Cap Wilderness (Wallowa Mountains), Oregon |
| bernese_oberland | Bernese Oberland (Jungfrau, Aletsch), Switzerland |
| pennine_alps | Pennine Alps (Matterhorn, Monte Rosa), Switzerland |
| mont_blanc | Mont Blanc massif, France and Italy |
| annapurna | Annapurna Himal, Nepal |
| everest | Khumbu Himal (Everest), Nepal |
| karakoram | Baltoro Karakoram (K2), Pakistan |
| fitz_roy | Fitz Roy and Cerro Torre, Patagonia |
| torres_del_paine | Torres del Paine, Patagonia |
| san_valentin | Cerro San Valentín and the Northern Patagonian Ice Field, Chile |
| san_lorenzo | Cerro San Lorenzo, Patagonia |
| cerro_castillo | Cerro Castillo, Chile |
| tronador | Monte Tronador, Argentina and Chile |
| cordillera_darwin | Cordillera Darwin, Tierra del Fuego |

## How templates are built

`gradlew topoTemplates` runs `TopoTemplateBuilder` in `src/test`. The builder:

1. Downloads open Terrain Tiles at zoom 11 and caches them in `build/dem-cache`.
2. Crops the core massif, about 62% of the listed extent. It turns the crop to the long axis of its high ground and resamples it to 208 cells along that axis (about 100–240 m per cell).
3. Ranks the heights, then keeps 70% of the ranked value and 30% of the linear value. A 1.2 power curve follows, and a rounded-rectangle envelope eases the rim to zero. Ranking leaves every ridge and valley in place and spreads them over the full relief.
4. Splits the result into a broad massif and the ridge-and-valley relief on top of it. The relief is reduced (gain 0.21–1.0 per range) until no more than 7% of upper cells exceed grade 2.5 at the nominal scale. A real range compressed into a few thousand blocks would otherwise be almost all cliff.
5. Writes gzip’d 16-bit grids to `src/main/resources/backcountry_wilds_topography/ranges/`, plus `index.txt`. Preview hillshades go to `build/topo-preview/`.

To add a range, append a `Spec` to the builder, rerun the task, and check the range with `topoLook`. Adding a range changes the index, which changes the template every range picks. Once players have worlds on terrain 16, make that change in a new terrain revision.

## In the world

`MajorRangeLandform` with `topographic=true` does the following:

- It fits the template to the Divide core around the site. The core is the connected patch where Divide influence is at least 0.9, within one site spacing. The template's long axis follows the core’s long axis, with ±14° of jitter, and it is mirrored half the time. Its scale is at least 15.5 blocks per cell for every 900 blocks of base height.
- It adds a broad foothill pedestal (20% of base height) that reaches 1.6 times past the template, so domes and foothills surround the range.
- Super ranges (about one in six) sit on a base half as tall as their peak. A broad uplift shaped to their core supplies the rest, so the extra height does not steepen every flank.
- It uses the template's valley bottoms for drainage and leaves out the procedural spur-gully cut. Broken rock and fins stay procedural.
- It uses a softer province blend (`room^0.6` instead of `room^2`), because the template fades on its own envelope.

## Checks

`engineTest -PengineScope=wilds` now runs the Wilds checks on the latest terrain revision. Over three seeds, all 109 ranges count as branched, 23 are super ranges, and none is small. Per seed, the steep share (grade over 2.5 on Y600+) is 0.155, 0.151 and 0.014. The near-vertical share is 0.009, 0.008 and 0.000. 34 of the 36 templates appear. The check requires at least eight.

Developer tools:

- `topoProbe -PprobeArgs="seed terrain"` lists ranges and their templates.
- `topoLook -PlookArgs="seed terrain cx cz span step out.png [steep]"` writes a contour relief map.
- `TopoSlopeProbe` reports the upper-face grade shares for each range.

![Terrain 16 ranges](topography-evidence/terrain16-ranges.png)

## Data licence

The templates are reduced derivatives of public-domain data (USGS 3DEP, SRTM and GMTED) and attribution-licensed data (EU-DEM/Copernicus, Canada CDEM under the Open Government Licence, ArcticDEM). The full attribution ships in the jar at `backcountry_wilds_topography/DATA_ATTRIBUTION.md`.

## Known limits

- Divide cores are often only 1–2 km wide, so ranges span about 1,200–2,500 blocks. Narrow cores make long, narrow ranges.
- Super ranges are dominated by their uplift, so their real ridge pattern is muted near the summit, and their flanks are the steepest ground (about 25–30% of their upper area is over grade 2.5).
- Near-vertical faces are about 1% of upper ground, below the 5% allowance.
