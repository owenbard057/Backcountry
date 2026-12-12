# Backcountry Wilds topography locations

This catalog lists the **62 terrain-21 crops** across six provinces, including the original 60-place shortlist plus the Hoh River interior and St. John. Olympic National Park appears twice because Rialto and the Hoh represent different terrain. The [catalog TSV](../src/test/resources/backcountry_wilds_topography/regional21.tsv) records the actual crop centers, extents, orientation and source zoom. See the [0.9.0 release notes](TERRAIN_21_REGIONAL_TOPOGRAPHY.md) for the data and blending rules.

## Design brief · Generate the land between imported places

**Keep a continuous, seeded procedural landscape under every template.** The province map should continue to generate hills, valleys, plains and shorelines across the entire world. A real elevation template should supply the strongest local shape in its core. As its influence fades toward the edge, native terrain should gradually take over, leaving room for original landscapes between recognizable sites. Keep the imported footprint separate from the biome boundary. The normal province weights should still guide changes in soils, rock, climate and vegetation.

Fit each crop to its surroundings before blending. Match elevations and grades across a broad, irregular overlap so a plateau reaches its foothills and a valley continues into the next province. Protect defining features such as a lake shore, a coastal headland or the main valley floor from edge smoothing. Keep gentle places gentle. A prairie draw should carry through to the neighboring terrain at its original scale.

Blend land elevations before routing water. Preserve authored lake levels, outlets and shoreline masks where the data supports them, then use the shared hydrology to carry rivers across the joins and into the generated country. Review a full approach from one terrain core to the next, including crossings at rivers, shores and chunk edges. A good transition should feel like one continuous landscape when walked at ground level. [Wilds design](WILDS_DESIGN.md) · [Architecture audit](WILDS_ARCHITECTURE_AUDIT.md)

## Great Northern Forest · 10 crops

1. **Porcupine Mountains Wilderness State Park, Michigan** — Lake of the Clouds, its escarpment and the Big Carp River outlet.
2. **Voyageurs National Park, Minnesota** — Kabetogama–Namakan narrows, rocky islands and peninsulas.
3. **Boundary Waters Canoe Area Wilderness, Minnesota** — Lake Four to Lake Insula, including the lake chain and narrows.
4. **Isle Royale National Park, Michigan** — Rock Harbor and Tobin Harbor, with the parallel ridges and offshore islets.
5. **Quetico Provincial Park, Ontario** — Saganagons Lake and the Falls Chain, including the connections and drops between lakes.
6. **Killarney Provincial Park, Ontario** — George Lake to The Crack, including the quartzite ridges and enclosed basins.
7. **Georgian Bay Islands National Park, Ontario** — north Beausoleil Island, with bare rock shelves and freshwater coves.
8. **Algonquin Provincial Park, Ontario** — Canoe Lake to Joe Lake, including the narrow connection and wooded hills.
9. **Linnansaari National Park, Finland** — Linnansaari and the surrounding Haukivesi islands.
10. **Tiveden National Park, Sweden** — Stora Trehörningen and its eastern shore, with rocky forest hills and small bays.

## Tropical Archipelago and jungle · 11 crops

1. **Raja Ampat UNESCO Global Geopark, Indonesia** — Wayag’s central lagoon and the King’s Crown, with clustered limestone islets.
2. **Zhangjiajie National Forest Park, China** — Yuanjiajie and Golden Whip Stream, with sandstone towers above a wooded valley.
3. **Hạ Long Bay–Cát Bà World Heritage Site, Vietnam** — Lan Hạ Bay off Cát Bà National Park, including steep islands and tight channels.
4. **Nāpali Coast State Wilderness Park, Kauaʻi** — Kalalau Valley and the fluted ridges on both sides, down to the coast.
5. **El Yunque National Forest, Puerto Rico** — upper Río Mameyes and the Bisley tributaries, with branching jungle valleys and steep streams.
6. **Rock Islands Southern Lagoon, Palau** — the small limestone islands and sheltered passages south of Ngeruktabel.
7. **Mu Ko Ang Thong Marine National Park, Thailand** — Ko Mae Ko and Ko Wua Talap, including the enclosed lagoon on Ko Mae Ko.
8. **Hundred Islands National Park, Philippines** — Governor Island and the small islands toward Quezon Island.
9. **Guadeloupe National Park, Guadeloupe** — La Soufrière and the wet slopes toward the Galion.
10. **Dry Tortugas National Park, Florida** — Bush Key and the shallows around Garden Key, including sand cays, shoals and reef shelves.
11. **St. John, U.S. Virgin Islands** — shallow seabed around the island for reef shelves and the shape of submerged coastal terrain. [NOAA bathymetry](https://www.fisheries.noaa.gov/inport/item/38942)

## Meadow and Plains · 10 crops

1. **Tallgrass Prairie National Preserve, Kansas** — Fox Creek and the surrounding Flint Hills uplands, from the creek bottom to the grassland crests.
2. **Grasslands National Park, Saskatchewan** — Frenchman River Valley in the West Block, with open grassland, coulees and a broad valley floor.
3. **Valentine National Wildlife Refuge, Nebraska** — the dunes and shallow lake basins around Dewey Lake.
4. **Wind Cave National Park, South Dakota** — Highland Creek and its prairie slopes, where open grassland breaks into wooded draws.
5. **Pawnee National Grassland, Colorado** — shortgrass uplands and shallow drainages along the Pawnee Buttes Trail, centered on the prairie.
6. **Sheyenne National Grassland, North Dakota** — Hankinson Hills, with low sand ridges and sheltered hollows.
7. **Kankakee Sands Nature Preserve, Indiana** — Conrad Station Savanna and neighboring prairie, with low dunes and wet flats.
8. **South Downs National Park, England** — Fulking Escarpment and Devil’s Dyke, with smooth chalk shoulders and a dry valley.
9. **Hortobágy National Park, Hungary** — the near-level Pentezug steppe and its shallow depressions.
10. **Cabañeros National Park, Spain** — Raña de Santiago, where a gently sloping plain meets low wooded hills.

## Ancient Rainforest and temperate coast · 11 crops

1. **Olympic National Park, Washington** — Rialto Beach and the Quillayute River mouth, including rocky headlands and offshore stacks.
2. **Prairie Creek Redwoods State Park, California** — Fern Canyon and Gold Bluffs Beach, where a forest ravine opens onto the coast.
3. **Pacific Rim National Park Reserve, British Columbia** — Broken Group Islands in Barkley Sound, with low forested islands and protected channels.
4. **Gwaii Haanas National Park Reserve and Haida Heritage Site, British Columbia** — Burnaby Narrows and the approach from Skincuttle Inlet.
5. **Catlins coastal area, New Zealand** — Tautuku Bay and Tautuku Estuary, with a forested headland and a sweeping beach.
6. **Paparoa National Park, New Zealand** — lower Pororari River near Punakaiki, with a wooded limestone gorge approaching the coast.
7. **Great Otway National Park, Australia** — Aire Crossing and the upper Aire River, with a narrow inland forest valley.
8. **Savage River National Park, Tasmania** — the Savage River corridor inside the park, with steep-sided forest drainages.
9. **Alerce Costero National Park, Chile** — the hills and sheltered valleys around the Alerce Milenario trail.
10. **Cape Perpetua Scenic Area, Oregon** — Cape Cove Creek and the headland, with a wooded drainage and exposed tidal rock shelves.
11. **Olympic National Park, Washington** — the Hoh River near Taft Creek, with river flats and forested valley slopes for an inland old-growth crop.

## Appalachian Highlands · 10 crops

1. **George Washington National Forest, Virginia** — Massanutten Mountain across Fort Valley and Passage Creek, including both parallel ridges. Elizabeth Furnace marks the northern Passage Creek area.
2. **New River Gorge National Park and Preserve, West Virginia** — Grandview and the New River bend below it, including its smaller wooded hollows.
3. **Shenandoah National Park, Virginia** — Big Meadows to Rose River, from the open crest to the stream hollow.
4. **Great Smoky Mountains National Park, Tennessee** — Cades Cove and upper Abrams Creek, including rounded slopes and the valley outlet.
5. **Red River Gorge Geological Area, Kentucky** — Auxier Ridge and its neighboring hollows, with sandstone cliff rims and wooded valleys.
6. **Rothrock State Forest, Pennsylvania** — Bear Meadows Natural Area and the wooded ridges around its upland bog.
7. **Hocking Hills State Park, Ohio** — Old Man’s Cave to Cedar Falls, with creek benches, short drops and small sandstone gorges.
8. **Cumberland Gap National Historical Park, Kentucky–Tennessee–Virginia** — Cumberland Gap and the Pinnacle, including the saddle and the adjoining ridge shoulders.
9. **Allegany State Park, New York** — Quaker Run and Quaker Lake, with gentler wooded hills and branching valleys.
10. **Mount Greylock State Reservation, Massachusetts** — the Hopper and the ridge above it, including the forested bowl.

## High Plateau · 10 crops

1. **Grand Mesa National Forest, Colorado** — Crag Crest, Island Lake and the adjoining mesa rim.
2. **Flat Tops Wilderness, Colorado** — Trappers Lake and the surrounding high rim.
3. **Dolly Sods Wilderness, West Virginia** — Bear Rocks across the upper Red Creek basin, including open upland and boggy headwaters.
4. **Dixie National Forest, Utah** — Boulder Mountain’s plateau rim above Blind Lake.
5. **Hardangervidda National Park, Norway** — Sandhaug and Nordmannslågen, including the broad high plain around the lake.
6. **Hauts-Plateaux du Vercors Nature Reserve, France** — Plateau de Beure toward Pré Peyret, with open limestone upland and shallow hollows.
7. **Cairngorms National Park, Scotland** — Moine Mhòr above Glen Feshie, including the transition from open plateau into the glen.
8. **Table Mountain National Park, South Africa** — the Back Table around Woodhead Reservoir and its western rim.
9. **Serra da Canastra National Park, Brazil** — the Chapadão above Casca d’Anta Falls, including the drainage and escarpment edge.
10. **Kosciuszko National Park, Australia** — Long Plain around Coolamine, with broad grassy ground and shallow drainages.

## Starting data catalogs

Use bare-earth elevation where available, especially for wooded terrain and subtle plains. Lake outlines and fine shoreline data help preserve narrow passages and small islands. Use seabed data where the underwater shape is part of the place. [USGS 3DEP](https://www.usgs.gov/the-national-map-data-delivery/gis-data-download) · [USGS hydrography](https://www.usgs.gov/3d-hydrography-program/access-3dhp-data-products) · [Canada HRDEM](https://open.canada.ca/data/en/dataset/957782bf-847c-4644-a757-e383c0057995) · [Copernicus DEM](https://dataspace.copernicus.eu/explore-data/data-collections/copernicus-contributing-missions/collections-description/COP-DEM) · [Indonesia DEMNAS](https://www.big.go.id/en/content/product/demnas) · [OpenTopography](https://opentopography.org/) · [NOAA coastal data](https://coast.noaa.gov/digitalcoast/tools/dav.html)
