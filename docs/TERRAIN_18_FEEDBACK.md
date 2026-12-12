# Terrain 18: the 0.5.0 feedback pass

Backcountry Wilds 0.6.0 publishes terrain 18. It answers the play-test feedback on 0.5.0. Worlds made on terrain 17 and older keep their terrain, palette and biomes; only the spawn search and the Distant Horizons previews change for them.

## Spawn

The vanilla spawn search reads continentalness from the router. That field now comes from the real land (`SpawnLandDensity`): water columns read as ocean and dry land above sea level reads as land, so the first spawn lands on dry ground instead of mid-ocean.

## Mountains

- **No more towers at the edge of the Divide.** A range now knows how far its province reaches in 32 directions from its summit (`MajorRangeLandform.edgesAround`). Its height may climb at most 1.15 blocks per block back from that edge, so a range in a narrow core can no longer stand a near-vertical cone at the border. A super range without about 1,050 blocks of room on most sides is demoted to an ordinary range.
- **Calmer rock.** Meso and micro relief are halved, broken rock and fins in ranges are cut to 60% and 30%, and 3D wall recesses reach 60% as deep. This removes most of the sharp blades.
- **Soil to rock.** The grass, coarse dirt, gravel and rock ladder uses broad clumps (26 blocks) instead of per-block dither, has no cobblestone step, and leaves far fewer gravel pockets.
- **Natural beds.** The ruled stripes in the Divide, the High Plateau and the pale northern coast are replaced by beds that dip and swell with the region, have uneven thickness from two cycles, and pinch out sideways. Grey rock tone contacts wander in 3D and cobblestone speckles are rarer.

## Red Canyon Country

- **One colour ramp.** Rock takes its colour from one ordered ramp: brown terracotta, red terracotta, orange terracotta, red sandstone, terracotta, white terracotta and smooth sandstone. A bed only ever meets its neighbours on the ramp, so colours change slowly. Beds are warped and of uneven thickness, and each contact is a speckled fade one or two blocks wide. Pale beds are rare and mostly high up.
- **Rock walls.** Every slope steeper than about 24 degrees (and gentler slopes in hoodoo, badlands and canyon ground) is rock. Sand lies only on gentle ground.
- **No green grass on sand.** Grass grows only in sheltered upland woodland. Grass from springs, mountain flanks and soil ladders becomes coarse dirt or red sand, fading in over the province edge. Yellow sand is kept to open desert.
- **No grey pockets.** Red rock meets the neighbouring province along one wandering contact, and scree, washes and stream beds are red sand with only sparse gravel.
- **Rivers in real canyons.** The Grand Canyon, Zion, Canyonlands, Glen Canyon, the Goosenecks, Paria, Capitol Reef, Escalante, Marble Canyon, Dead Horse Point and Havasu now carry a river along their real floor.

## Biome colours

Every land biome edge is dithered over about 90 blocks: each 4x4 cell takes the biome of a point up to 44 blocks away. The share of each side changes gradually across the edge, and the game's biome blend turns that mix into a long colour fade. Water biomes keep their exact outline.

## Crystal caverns

Aquifers within 28 blocks of a crystal cavern stay dry. A hall spans many aquifer cells, and their different water and lava levels stood as flat walls of fluid across the open hall.

## Distant Horizons

Backcountry now registers its preview generator for every Distant Horizons generator plan. It used to register only for `SURFACE_ONLY`; the default plan is `SURFACE_THEN_CHUNKS`, and with it Distant Horizons tried to run the Backcountry generator itself and drew flat ocean. Delete the world's `DistantHorizons.sqlite` (in `dimensions/minecraft/overworld/data`) once so old flat tiles are redrawn.

## Developer tools

- `BlockLook` (args `seed terrain centerX centerZ span out.png`) renders the real surface blocks by map colour, and a vertical rock section along X.
