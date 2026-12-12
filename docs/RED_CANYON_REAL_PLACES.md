# Real places in Red Canyon Country (terrain 17)

Backcountry Wilds 0.5.0 publishes terrain 17. Red Canyon Country now holds real places of the Colorado Plateau and the Basin and Range. Each takes its layout from real elevation data. Ledges, hoodoos, spires and the procedural canyons between places remain. Worlds on terrain 16 and older keep their Red Canyon Country unchanged.

## Places

| Template | Kind | Real area |
| --- | --- | --- |
| canyon_grand_canyon | canyon | Grand Canyon (Bright Angel and the Kaibab), Arizona |
| canyon_zion | canyon | Zion Canyon and the Kolob Terrace, Utah |
| canyon_canyonlands | canyon | Canyonlands (Island in the Sky and the Confluence), Utah |
| canyon_glen_canyon | canyon | Glen Canyon and Horseshoe Bend, Arizona |
| canyon_goosenecks | canyon | Goosenecks of the San Juan, Utah |
| canyon_bryce | canyon | Bryce Canyon amphitheatres, Utah |
| canyon_de_chelly | canyon | Canyon de Chelly, Arizona |
| canyon_paria | canyon | Paria Canyon and Buckskin Gulch, Utah and Arizona |
| canyon_capitol_reef | canyon | Capitol Reef and the Waterpocket Fold, Utah |
| canyon_escalante | canyon | Escalante canyons, Utah |
| canyon_marble | canyon | Marble Canyon, Arizona |
| canyon_cedar_breaks | canyon | Cedar Breaks, Utah |
| canyon_arches | canyon | Arches and the Salt Valley, Utah |
| canyon_dead_horse | canyon | Dead Horse Point and the Colorado gooseneck, Utah |
| canyon_havasu | canyon | Havasu Canyon, Arizona |
| butte_monument_valley | butte field | Monument Valley, Arizona and Utah |
| butte_valley_of_fire | butte field | Valley of Fire, Nevada |
| butte_sedona | butte field | Sedona red rocks, Arizona |
| butte_red_rock_nv | butte field | Red Rock Canyon, Nevada |
| butte_valley_of_the_gods | butte field | Valley of the Gods, Utah |
| butte_castle_valley | butte field | Castle Valley and the Fisher Towers, Utah |
| desert_spring_mountains | desert range | Spring Mountains (Mount Charleston), Nevada |
| desert_henry_mountains | desert range | Henry Mountains, Utah |
| desert_navajo_mountain | desert range | Navajo Mountain, Utah |
| desert_la_sal | desert range | La Sal Mountains, Utah |
| desert_san_francisco_peaks | desert range | San Francisco Peaks, Arizona |
| desert_superstition | desert range | Superstition Mountains, Arizona |
| desert_chiricahua | desert range | Chiricahua Mountains, Arizona |
| desert_snake_range | desert range | Snake Range (Wheeler Peak), Nevada |

The Grand Canyon, Zion and Monument Valley come up twice as often as the others.

## How templates are built

`gradlew topoTemplates` now writes two sets. Ranges go to `ranges/`, unchanged and byte-identical to 0.4.0. Red Canyon Country goes to `canyons/`. The builder reads the whole listed extent (no core crop) and resamples it to 208 cells along its long axis (about 60–190 m per cell).

- **Canyons and butte fields** keep their real heights. They are not ranked, because ranking would tilt a flat rim. Canyons run from the 1st to the 99.5th height percentile. Butte fields start at the 15th percentile, so the valley floor is zero, and fade out on a wide envelope.
- **Desert ranges** use the mountain-range pipeline (ranking, envelope, massif and detail split), with the grade limit judged at 260 blocks of relief and 10 blocks per cell.

## In the world

`RedCanyonTerrain` with a province gate (terrain 17) asks `RedCanyonTopography` for the places around each column.

- Places sit on a 2,600-block grid. About 62% of cells hold one, and only where the cell's chosen centre is at least 80% inside Red Canyon Country. Each place gets a random turn and mirror and a scale of 9.4–11.2 blocks per cell, so most are about 2,000–2,300 blocks long.
- **Canyons** replace the ground inside a rounded window. The rim sits at the regional plateau height, or is raised so a canyon is at least 110–210 blocks deep, depending on the real depth. Ground above the rim keeps half of its real tilt. The walls get the sandstone ledge bands, and the floor counts as a dry wash.
- **Butte fields** level the ground to a plain near the regional height. The buttes then rise 110–165 blocks, on a curve that stands their sides up as cliffs.
- **Desert ranges** are added on top of the ground, 150–260 blocks high. Their summits stay under Y 640, well below the 820–1,650 of the Northern Divide ranges. Red Canyon Country's height ceiling rises to 640 on terrain 17 for them. Their high ground counts as upland woodland.
- The procedural main canyon and its river keep their course through any place. No place sets the canyon field above 0.8, so the main river is never placed under template rock.

## Checks

`engineTest -PengineScope=wilds` adds a Red Canyon place check on terrain 17. For each seed it looks at the places within eight cells of the origin. It requires the following:

- canyons at least 70 blocks deep (no more than a third may fall short);
- desert summits below Y 640;
- no water course cut more than six blocks into a place (outside the procedural main canyon, which keeps its own river);
- over all seeds, at least 14 distinct places, including the Grand Canyon.

Developer tools:

- `RedPlaceProbe` (args `seed terrain [cells]`) lists the places of a seed, with their low and high ground.
- `TopoLook` accepts `-Dlook.top=450 -Dlook.contour=20` to colour low country.

![Places in the world](topography-evidence/terrain17-red-places.png)

![Templates](topography-evidence/terrain17-red-templates.png)

## Data licence

All places are in the United States. Their data is USGS 3DEP and SRTM, which are public domain. See `backcountry_wilds_topography/DATA_ATTRIBUTION.md` in the jar.

## Known limits

- Canyon floors are dry. Only the procedural main canyon carries a river. The Colorado in the Grand Canyon template is a dry floor.
- A place near the province edge is blended out with the neighbouring province.
- Places can overlap their neighbours a little. The stronger canyon window wins, and butte and desert heights add up.
