# Backcountry 0.13.0

New worlds use layout 11, environment 15, terrain 24. Old worlds keep their saved revisions and generate exactly as before (contig benchmark signature unchanged), except for stronghold positions, which now come from a faster search in every merged world.

## Fixes

- **Slow loading of new and existing worlds.** Minecraft recomputes 128 stronghold positions on every world load, each with a biome search on the worker pool. With Wilds biomes that search took about 19 minutes headless, and chunk loading queued behind it. Wilds now answers the search from its province map at 16-block steps: 0.23 s for all 128 rings.
- **RAM and DH stutter** (0.12.1): per-thread caches shared and bounded.
- **Volcanoes.** Natural stratovolcano cones: concave flanks, erosion gullies, an uneven summit rim. The radial ribs and horn spikes are gone.

## New

- **Snowy country.** The coldest part of the world's climate field (about 11% of land) becomes snowy versions of the temperate biomes: Snowy Montane Forest, Snowy Subalpine, Snowy Northern Forest, Snowy Plains, Snowy Ancient Rainforest, Snowy Appalachian Forest, Snowy High Plateau, Frozen Lake, Frozen River. Regions are thousands of blocks across. Warm country (desert, red rock, islands) needs the opposite end of the same field, so at least about 1.5 km of ordinary temperate land always lies between them. Ground is snowed over except steep rock faces, trees carry snow, still water freezes, and snowy villages and igloos can spawn.
- **Alpine snow.** Snow mostly near summits, sparse lower down, patches in sheltered hollows, thin snow layers that smooth the steps.
- **Squaretop** added to the Wind River crop.
- **Trees option** on the world-creation screen: Backcountry trees or vanilla trees (custom bushes remain). Greyed out for other world types.

## Province polish

- **Red Canyon.** Canyon floors were covered in bullseye rings (grit inside sand inside rock round every swell). Sand sheets, grit and slickrock now come from separate fields, so floors read as drifting sand over rock benches.
- **Meadow Plains lakes.** Large glacial lakes, 300 to 900 blocks long, with ragged shores, bays and islands, stretched along the old ice direction. They sit only well inside the plains (a few per plains region; Northern Forest already has its big lakes).
- **Ancient Rainforest.** Bare smooth deepslate slabs on hillsides are now mossed over in cushions with rock between.
- **All provinces.** Bedrock exposures on gentle ground fray into ledges and soil pockets instead of round discs.
- **Ridges.** Grass is rare on ridge sides and crests.

## Not yet checked in a client

- The Trees button and vanilla-trees mode (built and unit-tested only).
- Snowy country was checked on a dedicated server (biomes, snow, snowy grass, leaves and logs present).

## Still to do

- Realistic sea coastlines (not reworked this round).
- Lakes in more provinces; the plains lakes are few because plains cores are small.

