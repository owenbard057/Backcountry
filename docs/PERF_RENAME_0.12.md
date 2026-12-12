# 0.12.0: speed pass and rename

## Rename
- Display name is now **Backcountry** (jar `backcountry-<version>.jar`). The original mod now displays as
  **Backcountry Legacy** (jar `backcountry-legacy-<version>.jar`, from 1.4.3).
- Mod ids (`backcountry_wilds`, `backcountry`), world preset ids, generator ids, biome ids and folder names
  are unchanged on purpose: worlds save those ids, so changing them would break existing worlds, and the
  two mods could not both be called `backcountry`.
- The `backcountry_wilds_legacy` preset (old recipe revisions) is now titled "Backcountry: Early Recipe
  Comparison" so it is not confused with the Legacy mod.
- `DefaultWorldTypeMixin` (client) starts a fresh Create World screen on the Backcountry world type.
  Re-creating an existing world keeps its own type.

## Speed (terrain output unchanged)
`chunkbench-contig` signature stays `99426ff3aea220a1`. Owen's PC: 0.11.1 20.7 chunks/s, first 100 chunks
20.3 s; 0.12.0 about 36 chunks/s, first 100 about 8.9 s.
- `WatershedEngine.lakeAt`: lake basins are flooded lazily, only for sinks that could hold the column asked about.
- `RegionalWork`: a small helper pool. River cells around a tile, and each cell's candidate traces, are
  computed side by side; the course loop still reads results strictly in order, so choices are identical.
  Tasks are claimed once; the caller runs unstarted ones itself, so there is no deadlock path.
- `ColumnHeights`: a world-wide 8 MB height memo for lake floods (16384 tiles ran the 2 GB test heap out).
- `BoundedCache` keeps each thread's table in a per-instance slot array before the ThreadLocal.
- `StreamSum` replaces `DoubleStream.sum()` on hot paths with the same compensated algorithm (bit-identical).
- The helper pool is capped at half the cores (2 to 6 threads) and its threads exit when idle, because each keeps its own terrain caches.
The remaining cost is the full terrain pipeline for columns of lakes that long rivers pass, far from the
chunks being generated. Cutting that further would change output.
