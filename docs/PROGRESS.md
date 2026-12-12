# Backcountry Wilds progress

## December 5, 2026 · Wilds 0.1.0

The fork ships under a separate mod ID and world preset. Its province sites are spaced 2,240 blocks apart. Northern lake forest and Appalachian hardwoods share adjacent sites, as do Cascade and Ancient Rainforest. The transition system still supplies meadow belts, and 15–16 meadow regions appeared in each seeded 121-site sample.

The three-seed engine check measured summits of Y922, Y982 and Y988, with 794–880 blocks of relief above the average elevation at four points 1,024 blocks away. The fixed tropical survey measured 221 deeper flute samples and 1,352 raised-rib samples. It preserved 25,012 sea shelf samples below Y60 at the same exact height. The first tall-range Minecraft server test loaded solid summit blocks at Y876 under the Y1087 roof. Terrain 11 broadened the original summit silhouette and cut radial gullies.

Environment 12 retains exposed island rock and selectively raises tree placement chance by up to 20% in sheltered groves. Terrain 12 adds small, grounded spring ledges with flower pockets, a short overflow chute, and a rock-lined landing pool. The lower pool is the route's endpoint. The feature spans only a small part of a slope, leaving the broad flanks open.

Terrain 13 adds a steeper upper crest above a much wider belt of foothills and intermediate shoulder ridges. Across the sampled 470–1,080-block approaches, midslope coverage grew from 72–279 samples to 452–708. The mean local grade on those foothills was 0.93–0.99 blocks per horizontal block, compared with 2.51–2.70 on high crests. The highest sampled summits in those worlds measured Y1010–1038. The distant canopy now uses a common rooted elevation for each sampled crown.

Older entries below describe the original Backcountry source history retained with the copy.

## December 5, 2026 · Backcountry 1.4.2

Fresh Backcountry worlds use layout 7, environment 11 and terrain 9. In three seeded comparisons, the mean grade among sample points that were steep before the change fell by about 23–24% in Granite Highlands and 28% in Cascade Wilderness. The exact base elevations of all 5,900 sampled valley-core points matched. Across those scans, peak heights changed by at most three blocks in Granite and stayed the same in Cascade. Both samples still contain steep rock faces. The changed topography is in the height pipeline and also reaches the Distant Horizons surface previews.

## December 5, 2026 · Backcountry 1.4.1

Fresh Backcountry worlds use layout 7, environment 11 and terrain 8. Thirty deterministic jungle models passed tests for foliage support, crown width, buttresses and chunk reach. The [second photo audit](photo-audit/README.md#second-photo-pass) records the differences between the archived landscapes and their real references. The optional renderer integration uses the official Distant Horizons API to publish seed- and revision-aware terrain and water columns from the Backcountry engines.

All four focused server GameTests passed. The current upland engine check sampled both new provinces over seeds `42`, `8675309` and `-271828`, including the current chunk stamp. The [4K showcase instructions](showcase/README.md) list the Iris, Sodium, Distant Horizons and shader combinations.

## December 5, 2026 · Backcountry 1.4.0

The latest source adds **High Plateau** and **Appalachian Highlands** and expands the opt-in preset to ten provinces. New worlds save layout 7, environment 10 and terrain 7. The [photo audit](photo-audit/README.md) records specific changes across the older provinces and connects the new uplands to their Bighorn and Smokies references.

The engine checks cover both new terrain recipes over three seeds, version stamp serialization and earlier implicit province sets. Tree checks compare 112 revised models against the previous spruce, old growth, broadleaf, tropical and birch recipes. Legacy regression retained the Granite, Red Canyon and Great Northern fixtures. The matched tree gallery is linked in the photo audit. See the [performance report](optimization-evidence/REPORT.md) for the saved-layout sampling probe.

The earlier 1.3.0 server baseline exposed a Tiny Cay root assertion and an advanced reservoir that drained after ticks. The successful focus checks and client screenshots cover a narrower scope than that server batch.

Earlier entries are release history.

## 0.1.3 alpha delivered

Cascade environment 7 raises its nominal thinning limit to Y380, retreats lower snow, brightens foliage, increases moss/bushes and adds valid high-lake-fed creeks. Layout 5 creates required meadow/plains cores between contrasting climates and optional openings between compatible climates. New buffers inherit neighboring climate. Profile-guided cache/sampling optimizations preserve the sampled terrain signatures.

Playable JAR and detailed notes are in workspace `Versions/backcountry-0.1.3-alpha.jar` and `Versions/Backcountry-0.1.3-alpha-update.md`. New production settings are layout 5/environment 7/terrain 5. Prior archives and player saves are preserved. Focused model, concurrency, actual Cascade/transition chunks and client checks passed. The broad 34-fixture server batch exceeded its 4 GiB heap and did not pass; release notes record this limitation and the prior stale tropical test repair. Packaging and ZIP/version/fixture-exclusion audit succeeded. Do not describe the broad batch as passing.

See [province transitions](PROVINCE_TRANSITIONS.md), [performance evidence](optimization-evidence/REPORT.md) and `docs/release-013-evidence` for the current work. Earlier entries below are historical.

## Alpha.8 shared terrain upgrade

Current work upgrades the shared geological engine across all four provinces. See [terrain verification](terrain-upgrade-evidence/VERIFICATION.md), [extension guide](TERRAIN_EXTENSION_GUIDE.md), and [the execution ledger](superpowers/plans/shared-terrain-progress.md). The earlier entries below retain the previous releases' historical status.

The final default engine suite and all 14 server GameTests passed. Final targeted tests also preserved the old fixtures and checked all 2,675 accepted Granite course points across three seeds. Most provinces now measure 3–5km, with rare larger inland-sea regions. Red Canyon uses neighboring warm terracotta shades. Normal ecology remains enabled; uniform-stone views deliberately disable it. Final camera/package evidence is recorded in the verification report.

## Alpha.7 complete and delivered

Northern Divide, smaller province footprints, locate commands, connected water and terracotta-rich Red geology are complete. The final user-requested Divide pass adds steeper fractured upper cliffs and sheltered full snow-block deposits. Granite mountain shaping is preserved.

Playable JAR: `../../../Versions/backcountry-0.1.0-alpha.7.jar`. Release notes: `../../../Versions/Backcountry-alpha7-update.md`. SHA256: `49877B1E1C3244FBCC71D73BC40DD62233106E1A33F4984ABFC268AB6B274D55`.

Full model/build and all ten server tests passed; seven completed final client screenshots across three seeds were inspected; the last camera was interrupted by client exit. Evidence: `build/alpha7-final-acceptance-build.log`, `build/alpha7-final-focused-views.log`, `docs/screenshots/alpha7/manifest.json`. Source snapshot: `build/alpha7-production-baseline.zip`. Earlier JARs and immutable fixtures are preserved. No player saves, installed mods, commits or pushes were modified.

The user will provide the next province specification after this delivery. Do not invent the next province or restart completed work. Current implementation notes: `NORTHERN_DIVIDE.md`; decisions: `superpowers/plans/2026-10-02-northern-divide-ledger.md`.

## Earlier release history (superseded)

## Great Northern Forest complete; next: Northern Divide

Alpha.6 is verified and preserved in Versions with the update document and twelve inspected final views across three seeds. Cliff shoulders blend into the shore while retaining steep weathered gray faces. Large lakes have rooted rock islets. Fuller pine/birch foliage, ferns, tall grass, modest bushes and rocks remain. Shared gray gradients and additional scarce Granite rock shrubs are included.

Full build and all eight actual Minecraft server tests passed; the three-seed client run passed. Red's 867 exact fixtures match. Granite's terrain, climate, ecology, soil depth and water match its original fixtures; exposed gray-rock recoloring is the authorized exception. Earlier releases are unchanged. Source snapshot: build/alpha6-production-baseline.zip. JAR: Versions/backcountry-0.1.0-alpha.6.jar, SHA256 944A0AFBFAD5DD3935D11CE09B55348146E04A6C6F71EFD5131B30A4FB86F86D.

Next work follows superpowers/plans/2026-10-02-northern-divide-implementation.md. Preserve the accepted three-province generation before adding a broad fourth province to the same Backcountry preset. No player saves, installed mods, commits or pushes have been touched.

## Resume here: alpha.3



The final Granite Highlands refinement and subsequent pine/valley/ledge-growth fixes are complete. Preserve this working province and existing engine architecture. Current playable artifact: `../../../Versions/backcountry-0.1.0-alpha.3.jar` (the root project's Versions directory), also `dist/backcountry-0.1.0-alpha.3.jar`.



Broad selective valleys, varied mountain shoulders/domes, weathered valley walls, continuous elevation ecology, smaller alpine tarns and larger embedded rocks extend alpha.2. Short pines have height-scaled crowns; giant trunks taper within their upper crowns, tips have foliage, and branch lengths fit their crowns. Scarce high-country shrubs and 3â€“5-block pines use globally deterministic placement with at least 70 blocks between plants, including sheltered rocky ledges. Dry terrain above Y420 remains barren.



Full verification: `.\gradlew.bat build runGameTest runClientGameTest --offline`, `build/alpha3-final-acceptance.log`. Final pine-geometry-only follow-up: `.\gradlew.bat build -x engineTest runGameTest runClientGameTest --offline`, `build/alpha3-giant-final-acceptance.log`. Both passed. Complete engine acceptance covers three seeds and several areas per seed; actual Minecraft tests include short/regular/giant crown fixtures, six high-country plants, summit exclusion and survival resources. All 13 final client views were inspected and preserved in `screenshots/alpha3/`.



See [refinement notes](GRANITE_REFINEMENT.md) for readings, examples, screenshots and practical limits. The current plan and decision ledger are `superpowers/plans/2026-10-01-final-granite-refinement.md` and `superpowers/plans/2026-10-01-final-granite-ledger.md`. Alpha.2 remains available. Use a new world with World Type **Backcountry: Granite Highlands** to see the complete refinement. Player saves were not opened; the dirty source checkout remains uncommitted.



---



# Earlier alpha.2 recovery and implementation history



## Alpha.2 resume point (superseded by alpha.3 above)



The Granite Highlands implementation and naturalness pass are complete in this checkout. **Do not rebuild the engine integration from scratch.** The final acceptance command passed on October 1 at 12:33 CDT:



`.\gradlew.bat build runGameTest runClientGameTest --offline`



Current log: `build/acceptance-verification.log`. Current plan: `superpowers/plans/2026-10-01-natural-granite-highlands.md`.



The original saved project had classification/sampling engines but no real chunk-generation integration. The resumed implementation added an opt-in preset, seed-owned runtime graph, extended-height Overworld, exact surfaces, watershed water and ecology. Vanilla default world generation had never consumed the earlier engine output, explaining why the expected landscape did not generate.



## Completed implementation



- Custom chunk-generator/biome-source codecs, six ecological biomes, dimension type and selectable Granite Highlands preset.

- Connected massifs, U-shaped valleys, domain-warped domes/basins and several scales of weathered relief.

- Organic rock exposure, soil pockets, talus and moist banks instead of a crisp dome mask.

- Fully jittered, clustered trees with varied heights, branched crowns and irregular conifer boughs; giant spruce groves, shrubs and mixed-height ground plants.

- Varied, embedded boulders and supported fallen logs. Ground plants follow heavy details so tall plants cannot lose one half.

- Downhill drainage, curved/tapered headwaters, shared monotone water grades, bounded incision and ridge-avoiding bends.

- Contained block-resolution lake masks, highest-contained precedence for overlapping basins, compact flood storage and efficient caches.

- Vanilla deep caves, aquifers, ore veins, ordinary ore/underground features, biome-eligible structures and creature spawning.

- Engine regression, fresh server GameTest and client screenshots. Production/test resources are separate.



## Bugs reproduced and corrected



| Symptom | Reproduction | Correction/evidence |

| --- | --- | --- |

| Smooth dome with a sharp barren rim | Relief RMS 0.696; soil on 0/251 sheltered dome columns | Relief RMS 2.035; soil on 108/254 columns |

| Grid-like streams | 73 headings across 1,032 flowing samples | Curved reaches; latest focused run 420 headings/424 samples |

| Uphill water over small ridges | Two rising reaches, including (-170,178)â†’(-172,179), Y259â†’261 | Reach-owned monotone grades; zero rising reaches |

| Steps within connected lakes | 87 adjacent water-level steps in the valley fixture | Highest-contained basin wins; zero steps |

| Dry gaps caused by depth limiting | 14 dry centerline samples near spawn, then 3 in the alpine-lake region | Terrain-checked bend/tangent search; zero dry samples across 4,050 stations in four regions |

| Reused old test chunks | Fresh engine model disagreed with earlier test-world water | New headless test directory every run |

| Very slow regional survey | Approximately 250 seconds | Mixed cache keys, compact floods, height reuse and tile-local traversal; 26 seconds before the last route refinement |



The final complete run passed in 2m 5s. The engine survey took 26.61 seconds, reached elevations 73â€“468, and covered all five zones. The server inspected 6,400 columns: 389 wet columns, 407 log blocks, 25,571 ore blocks and 13,493 deep cave-air blocks. Separate resource counts were coal 14,526, iron 10,429 and diamond 616; tall grass 258 and large ferns 164. Both required server tests and the client visual run passed. The release ZIP/JSON check also passed and confirmed that no GameTest resources entered the JAR.



## Visual acceptance



Client views use seed 8675309, ordinary Minecraft blocks/rendering, clear noon weather and render distance 8. All four aerial views plus the forest-floor view have been inspected. Compared with the rejected images, they show irregular rock faces, broken soil edges, clustered varied trees, dense ferns/grasses/shrubs, mixed-size boulders and natural basin shorelines. Final screenshots are in `docs/screenshots/`.



![Foothill forest and lake](screenshots/granite-foothills.png)



![Forest ground cover and boulders](screenshots/granite-forest-floor.png)



The playable release is `dist/backcountry-0.1.0-alpha.2.jar`, also copied to the parent project's `Versions/` folder. Follow `README.md`: Minecraft 26.2, Fabric Loader 0.19.3+, Fabric API 0.154.0+26.2, new world, World Type **Backcountry: Granite Highlands**.



Visual naturalness remains a judgment, not something the numeric regression proves by itself. Minecraft's block contours remain visible on large granite faces.



## Deliberate alpha boundaries



Water models bounded local headwaters, not unlimited continental rivers. Many tarns are closed below their measured spill saddles; full lake outlet/ecosystem simulation and climate-dependent runoff are future extensions. Province profiles load bundled tuning JSON at startup rather than live datapack profiles. Granite Highlands is the only province; other vanilla ecosystems and their exclusive resources are not all represented within it.



Ruling: preserve the existing dirty checkout and the user's earlier engine work. No commit, push, installation into a player instance or opening a player save is part of delivery. Local source, a playable JAR, documentation and verified images are the deliverable.



Task 1: complete.

Task 2: complete, including review fixes and water continuity regressions.

Task 3: complete â€” full verification, five inspected screenshots, refreshed documentation and release JAR delivered. Source changes remain uncommitted so the user's original working state is preserved.

