# Backcountry 0.15.0

New worlds use layout 13, environment 19, terrain 29. Older worlds keep their own revisions and generate as before (the 0.13 and 0.14 benchmark signatures are unchanged).

- **Salt flats (terrain 29).** In open basins of Red Canyon Country, a dead-level salt flat about 1,150 by 900 blocks completely rings a group of rugged peaks. The peaks come from real elevation data: the Grayback Hills by Aragonite, Utah; Crater Island in the Great Salt Lake Desert; and Cono de Arita in the Salar de Arizaro, Argentina. The peaks stand 70 to 100 blocks over the flat.
  - The crust is calcite with drifts of white terracotta dust. Packed mud and pale sand form the edge where it meets the desert. The peaks are stone banded with andesite and tuff, with gravel scree.
  - About three or four flats appear in a 120,000-block square. They are placed only where the ground round them is fairly even, so a flat never sits in a pit among hoodoos.
  - The elevation templates are in `backcountry_wilds_topography/salt/`. `TopoTemplateBuilder -Dtopo.set=salt` rebuilds them.
- **Boundary Waters and other lake districts (terrain 29).** A lake-district real place (Boundary Waters, Voyageurs, Quetico, Algonquin, Killarney, Tiveden) used to get water only if it landed on a native northern lake. Its other copies were dry hills. Now each copy floods its own lowest ground from the elevation data, so water lies between the islands. Northern lake shores also have bays, peninsulas and narrows instead of smooth ovals.
- **Great Northern Forest outline (layout 13).** The big forest was nearly a circle on the map. It is now long and lobed, with arms running out along the lowlands, and it is always wide enough for its big lake.
- **Temperate and cold seas (terrain 29, layout 13).** About a ninth of temperate and snowy country is now open sea, in stretches ten to thirty thousand blocks across. These seas meet plains, forests and uplands, and wrap round mountain country: the shore runs along the foot of a range instead of cutting through it.
  - Low country falls to the sea over long sand beaches. In cold seas the beaches are gravel, sand and stone shingle. Mountains fall to the sea over steep slopes to a narrow beach.
  - Sea floors shelve to about 30 blocks deep 650 blocks out and about 45 blocks far out. The floor is sand with gravel and clay in temperate water, and gravel and sand in cold water.
  - New biomes: Temperate Ocean, Cold Ocean, and Frozen Ocean in snowy country. They are in the `is_ocean` tag.
  - Warm country, Red Canyon Country, the High Plateau and the Ancient Rainforest coast keep their own coasts. The sea's shore pulls back before reaching them.
- **Mountain snow (environment 19).** The snow from before 0.14 is back: it gathers in hollows, couloirs and shaded ground on the mountainsides instead of covering everything above the treeline. It stays off the lowest alpine ground (about the first 35 blocks above the treeline), and over true-scale summits it fills in over about 200 blocks of height instead of 300, so the top 40 blocks of a range are about 60% snow, 60 to 100 blocks up about 12%, and lower slopes only a few streaks. Distant Horizons is unchanged.
- **Maps.** `docs/maps-0.15/` has 40,000-block maps for three seeds.
- **Checks.** Terrain 27 benchmark signature d2cc6b36c76de153 and terrain 28 signature ec706893e6442a6d are unchanged.
- **Tools.** `SaltFind`, `SaltFlatness`, `SeaMask`, `SeaProbe`, `SnowShare`, `StyleMask`, `TopCount`.

Evidence: `docs/0.15-evidence/`.
