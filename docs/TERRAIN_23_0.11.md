# Backcountry Wilds 0.11.0: defined mountains, longer rivers, DH Turbo

0.11.0 answers three asks from Owen: mountains that still read as domes, river shapes and length, and support for DH Turbo. New worlds use **layout 10, environment 14, terrain 23**. Worlds made with 0.10.0 or earlier keep their terrain 22 ranges and rivers. The Distant Horizons and DH Turbo fixes reach every world.

## Why the ranges still looked like domes

An audit compared each in-game range with the real elevation data it is built from, on the same grid (`RangeAudit` in game, `tools/topo/audit.py` for the real data). It measured the median slope of the upper half of the range, the share of upper ground steeper than 45°, and the share of the footprint in the top third of the height range ("high ground"). On terrain 22 the domes came from generation, not from the real mountains.

| Range | Upper median slope, real / terrain 22 | Steeper than 45°, real / terrain 22 | High ground, real / terrain 22 |
| --- | --- | --- | --- |
| Tetons | 36° / 18° | 25% / 0.5% | 13% / 37% |
| Kichatna | 42° / 20° | 42% / 3% | 18% / 40% |
| Wind River | 24° / 11° | 13% / 0.1% | 18% / 37% |
| Fitz Roy | 34° / 24° | 27% / 3% | 16% / 38% |

Every audited range had about twice too much high ground and half the real slope. Terrain 19 to 22 compressed the top of the relief ("knee"), blurred and damped the templates, and lowered the whole range toward the province edge. The result was broad rounded massifs.

Some real ranges are gentle. The audit shows which ones, and terrain 23 keeps them gentle:

- **Gentle because the real ground is:** Yosemite (17° upper median slope in the real data), San Valentín (21°, an ice field), Bighorns (19°, a broad upland), Tronador (21°), Sierra Nevada at Whitney (22°), Cordillera Darwin (23°), Sequoia (24°), Wind River (24°). Their high plateaus and icefields are real.
- **Steep because the real ground is:** Karakoram (45°), Hayes Range (44°), Revelation (43°), Everest (42°), Kichatna (42°), Annapurna (40°). Sheer faces stay sheer.

## Terrain 23 ranges

- **New templates** (`backcountry_wilds_topography/ranges23`, built by `tools/topo/build_ranges23.py`):
  - Real linear heights on about 75 m cells. There is no blur, no relief damping and no summit compression.
  - Each crop is fitted around the range's key summits (`tools/topo/keypeaks.py`). Crops are 30 to 60% larger than before and reach up to 42 × 26 km (7,000 × 4,300 blocks). Wrangell–St. Elias reaches 50 km.
  - Single-cell spikes in the elevation data are removed.
  - Template format version 2 stores signed row deltas in quarter metres, which compresses several times better.
- **No knee and no edge grade.** The landform carries the template's real heights. Near a province edge, the neighbouring province carries the range's own relief (`outsideLift`), fading over 2,500 blocks, so a range wider than its block is not planed into a cone.
- **Skirt instead of a plinth.**
  - The first terrain 23 build faded the template to zero at its rim. That left each range on a raised oval plinth with a sharp edge, which is the "monolith out of flat plains" look Owen does not want.
  - Templates are no longer faded. Past the rim, the range's own ground carries on as a blurred copy of its surroundings (about 2.5 km of real ground). The real ridges and valleys are mirrored across the rim on top of that, and both ease out over a skirt 1,500 to 2,900 blocks wide, varied by noise.
  - The land meets the rim at its real height, so ranges rise through dissected foothills.
- **Coast clash.** A range lifted toward water used to be cut off sharply where the ground fell to the coast band. The shore band widened from 24 to 70 blocks for terrain 23.

### Audit, terrain 23 against the real data (all 36 ranges)

Upper median slope is within 3° of the real value on all 36 ranges, and the share steeper than 45° follows it. High-ground share is within 0.05 on 28 of 35. Torres del Paine is left out because its real data is too spiky to measure. The seven misses all have *less* high ground in game than in reality: Kings Canyon (22% against 48%), San Juans (42% against 59%), North Cascades, Pennine Alps, Yosemite, Eagle Cap and Bernese Oberland. None of them is domed. The full table is in `metrics.tsv` from `audit.py`. Examples:

| Range | Slope, real / game | Steeper than 45°, real / game | High ground, real / game |
| --- | --- | --- | --- |
| Tetons | 36° / 36° | 25% / 25% | 13% / 12% |
| Everest | 42° / 42° | 40% / 40% | 9% / 9% |
| Kichatna | 42° / 39° | 42% / 36% | 18% / 19% |
| Wind River | 24° / 26° | 13% / 13% | 18% / 15% |
| Bighorns | 19° / 21° | 9% / 9% | 17% / 17% |
| Karakoram | 45° / 46° | 49% / 54% | 10% / 11% |

Near-vertical faces, measured on an 8-block grid: at most 3% of any range is steeper than 60°, and at most 0.5% is steeper than 70°. That is inside the 5% allowance.

## Rivers (terrain 23)

### Why rivers were short

On Owen's seed, a 12 × 12 km survey (`RiverSurvey`) found a median course of 810 blocks. Rivers often stopped in the middle of a plain. There were three causes:

- **Ponds never overflowed.** Pond levels are capped at the lake depth limit, so most ponds sat about nine blocks below their outlet sill. A course only crossed a sill up to three blocks high, so every river that met a pond ended there. This was the main cause.
- **Courses were kept within 1,800 blocks of their cell centre.**
- **Sources only started below Y270**, or Y380 in glacial country.

### What terrain 23 changes

- Ponds overflow through sills up to 18 blocks high, as a short cut outlet. The search for the outlet reaches 12 nodes, about 770 blocks.
- Courses may run 2,880 blocks from their cell centre and take up to 320 steps. That is the farthest reach that still lets every 128-block tile read only the 3 × 3 cells around it. A 3,700-block reach, which needs 5 × 5 cells, was tried and cost too much generation time.
- Sources start up to Y320, or Y760 in glacial country.
- Complete courses must be at least 512 blocks long, or 256 for snowmelt creeks, so short stubs give way to longer streams.
- **Smoothing.** Two passes pull each node of the 64-block routing grid toward its neighbours. A pass is kept only where the new spot is no higher, so the channel stays on the valley floor. This removes the zig-zag of diagonal and straight grid steps.
- **Meanders.**
  - On nearly flat valley floors (grade under about 1.2%, fading out by 4.7%), courses swing sideways. Bends are about 26 channel widths apart, traced by smooth random noise rather than a sine, so loops differ in size and spacing.
  - A swing is cut back wherever it would climb more than three blocks onto a bank or reach a lake.
  - Meanders fade in and out over 240 blocks at both ends.
  - If meandering makes a course fail its bank checks, the course keeps its plain line.

Survey of the same 12 × 12 km area:

| | Terrain 22 | Terrain 23 |
| --- | --- | --- |
| Median course | 1,026 blocks | 1,383 blocks |
| 90th percentile course | 1,919 blocks | 3,086 blocks |
| Longest course | 2,620 blocks | 3,885 blocks |
| Total length of courses | 53 km | 63 km |

Rivers also no longer stop at the first pond. Before, many courses ended in a pond with no outlet, in the middle of a plain.

### Cost

The cost of sampling water and surface was measured over six adjacent 1,024-block squares, run in order (`HydroBench`, 4 threads):

- **Steady state** (squares 2 to 6): about 14% slower than terrain 22.
- **First square:** about twice as slow (61 s against 29 s), because longer courses build lakes and courses in more of the cells around a fresh area.

Most of the extra time is spent building lake basins along the longer courses. Full chunk generation also places features, trees and caves, so its share of the increase is smaller. The in-game chunk benchmark is in the handoff.

## Distant Horizons and DH Turbo

DH Turbo (mod id `dhturbo`) replaces Distant Horizons' distant generator with one that reads a level's vanilla noise settings. Before it draws a level, it checks that the level uses a vanilla noise generator. Backcountry has its own chunk generator, so Turbo leaves Wilds overworlds to Distant Horizons, where Backcountry's preview generator draws them. Turbo still draws the Nether and End. It cannot draw Wilds terrain itself, and nothing a terrain mod can register changes that.

Two fixes make the combination work:

- **Queue race (`mixin/DistantHorizonsQueueMixin`, `integration/DistantHorizonsQueueGate`).**
  - Distant Horizons picks a level's generator once, on its own thread, when it creates the level's queue. It does not wait for level-load listeners.
  - Turbo holds that thread until it has made its own choice. That can release Distant Horizons just before Backcountry's listener registers the previews. Distant Horizons then uses its own generator for the whole session and draws Wilds as flat ocean.
  - The mixin holds the queue, for Backcountry levels only and for at most 10 seconds, until the previews are registered.
  - The mixin is `@Pseudo` and `require=0`, so it does nothing without Distant Horizons.
- **Notice (`integration/DhTurboBridge`).**
  - Turbo tells the host on join, and shows on F3, that it "can't read the terrain" of the overworld. That reads as if the distant terrain were wrong.
  - After Turbo decides, Backcountry marks its levels as drawn, so the notice is not shown. This uses reflection only.

Turbo's horizon-first fill (coarse tiles first) applies only to levels Turbo generates. Backcountry previews still come in at 16-block columns and coarser levels are merged from them. Coarser previews would need a water-free sampling path, because every coarse column would build rivers and lakes over a huge area.

## Tools

- `tools/topo/`:
  - `dem.py`: Terrarium tile cache and crop sampler.
  - `build_ranges23.py`: builds the templates.
  - `keypeaks.py`: key summit coordinates.
  - `topo_sheet.py`: the six contact sheets of all 36 ranges.
  - `audit.py`: real-versus-game metrics and side-by-side images.
  - `specs.json`: range specs.
- `RangeAudit` (test source): dumps final and landform heights on each template's grid for the nearest instance of every range.
- `RiverSurvey` (test source): course count, length, sinuosity and turning, with a hillshade and river map.
