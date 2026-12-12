# Backcountry Wilds 0.11.1 and DH Turbo

Wilds supplies its own terrain to Distant Horizons. With DH Turbo 1.6.3 in singleplayer, Wilds can now join Turbo's horizon-first scheduling and provide a cheaper view of unexplored terrain while detailed LODs catch up. The tested stack uses Minecraft 26.2, Fabric, Distant Horizons 3.4.0, and the stock Turbo jar.

## Why Wilds needs its own sampler

Turbo's native generator reads vanilla noise settings. A Wilds overworld has province-specific elevation, water and surface engines that vanilla noise settings cannot express. In 0.11.0, Wilds already supplied the right terrain to Distant Horizons, but Turbo skipped horizon scheduling for the overworld. A large radius could spend minutes filling in fine terrain near the player while the far horizon remained empty.

## How the passes work

1. `DistantHorizonsIntegration` registers the Wilds generator as before. `DistantHorizonsQueueGate` keeps the queue from picking a generator before registration.
2. After Turbo finishes its dimension check, `DhTurboBridge` registers the singleplayer world with Turbo's horizon scheduler. The bridge checks Turbo's enabled state and exclusion list. It requires a Distant Horizons plan that generates surfaces.
3. Turbo requests coarser sections first in ungenerated terrain. For its provisional sections, `WildsHorizonSampler` uses the saved Wilds terrain recipe for ground elevation. It keeps oceans and terrain-defined lakes and lava, uses province colors and a simple canopy, and skips exact river routing, near-surface geology and individual tree crowns.
4. Provisional columns use Distant Horizons' `NOISE` stage, which Turbo itself uses for its first pass. The bridge isolates rough data sources so provisional columns cannot be copied into finer tiles. The regular Wilds sampler fills detailed requests up to 16 blocks per column and labels them `LIGHT`. Large final-distance sections still use the coarse palette.

The queue and executor still belong to Distant Horizons, and the vanilla Nether and End can still use Turbo's own generator. The fast path applies to local singleplayer worlds. Dedicated servers and sessions without compatible hooks use the normal Wilds preview generator. Reopen the world after changing the generator plan or Turbo's enabled and exclusion settings. Turbo may skip its initial pass when it finds previously generated terrain near its horizon probes.

## Saved terrain and testing

The playable world uses the same seed and terrain revisions as 0.11.0. Approximate terrain goes only into Distant Horizons' database.

Run `gradlew.bat engineTest -PengineScope=dhhorizon` to check the high ground and ocean fixtures, then compare the rough and detailed surface samplers on 1,024 columns each around San Valentín and Kichatna. This isolates sampling cost from tile assembly, rendering and disk writes.

| Terrain-23 fixture | Detailed surface | Horizon sampler |
| --- | ---: | ---: |
| San Valentín | 30.99 s | 0.53 s |
| Kichatna | 24.27 s | 0.40 s |

Run `gradlew.bat engineTest -PengineScope=chunkbench-contig` to time 576 contiguous playable chunks on eight workers and compare block signatures. This benchmark covers noise fill and surface paint. A live snapshot also includes streaming, light, structures, decoration and competing background work.

The 0.11.0 run produced 23.15 chunks/s and took 17.94 s for the first 100 chunks. A separate cache experiment produced 19.75 chunks/s and took 21.43 s for the first 100, with the same block signature `99426ff3aea220a1`. The shipped patch drops that experiment and keeps the original playable-chunk code.

For runtime verification, use a disposable copy of a terrain-23 save and start with an empty Distant Horizons database. Use `SURFACE_THEN_CHUNKS` and enable Turbo. Check the log for both `Generated Wilds Turbo horizon preview` and `Generated Wilds detailed LOD`. The first confirms that Turbo requested provisional terrain and the second confirms that detailed Wilds requests still run.
