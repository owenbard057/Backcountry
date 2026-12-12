# Backcountry 0.14.0

New worlds use layout 12, environment 18, terrain 28. Older worlds keep their own revisions and generate as before (the terrain 27 benchmark signature is unchanged).

- **Snow on mountains (environment 18).** True-scale summits stand only about 120 blocks above the treeline, but the snow ramp was sized for peaks 300 above it, so summits were almost bare (10 of 1,335 sampled high columns had snow). Snow now starts about 20 blocks below the treeline's upper edge and covers most ground 75 blocks above it (about 600 of 1,335).
- **Small spruces (environment 18).** Short spruces had bare trunk between tiers. Every spire spruce now has a leaf collar at each tier start and leaves around its top log.
- **Distant Horizons.**
  - Far mountains no longer look green: the coarse sampler paints rock above the treeline and on steep faces, snow on high gentle ground, and snow in snowy country.
  - Nearby LODs now gain detail. The sampler took one column every 4 blocks even at full detail, so the closest LODs were capped at 4-block resolution. It now samples every block at detail 0 (`-Dbackcountry.dhSampleBlocks=N` restores coarser sampling if needed).
- **Open plains (layout 12).** Lowland cells next to mountain blocks become Meadow and Plains much more often (72% with three or more mountain neighbours, 42% with one, 22% otherwise), so a common view is a wide low plain with ranges round it.
- **Abrupt ranges (terrain 28).** About 45% of ranges, picked per range, rise straight from the plain: foothill skirt cut to about a third, no pedestal, outside lift fades in a third of the distance. The rest keep their long build-up.
- **Red Canyon colour (environment 18).** Loose ground is no longer bright red everywhere. A field a few thousand blocks across turns stretches into sagebrush steppe (dry grass, dirt, grit) or buff country (pale sand, tan terracotta crusts), and keeps the rest red. Cliffs, benches, washes and streams keep their rock.
- **Monuments (terrain 28).** Slot canyons are shallower (26 blocks instead of 42) and fill in toward the foot of mesas and buttes. Clefts in monument sides are about half as deep. Real butte places (Monument Valley and others) ease in from the plain, so small dips at their feet are no longer stood up into trenches, and the drainage under them is flattened.
- **Red Canyon borders (terrain 28).** Near the province edge the red beds now thin over the grey basement along a wavy, dipping contact (about 30 blocks of swing). A canyon wall shows red over grey instead of a straight seam where one column is all terracotta and the next all stone.
- **Maps.** `docs/maps-0.14/` has 40,000-block layout maps for three seeds, with snowy country whitened.
- **Checks.** All 14 wilds checks pass. Terrain 27 benchmark signature d2cc6b36c76de153 unchanged; new recipe 12/18/28 signature ec706893e6442a6d.
- **Tools.** `Where seed x z ...`, `ReliefLook seed terrain cx cz span step out`, `ButteSlots`, `SlotFind`, `BorderCanyon`, `SnowBox`, `SlotMonument`.

Evidence: `docs/0.14-evidence/`.
