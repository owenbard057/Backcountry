# Red Canyon Country — alpha.4 development notes

**Historical alpha.4 notes below.** The current alpha.5 correction removes all arches,
replaces the dry-ground palette with predominantly red/pale sand, limits dry wash
incision to1–2blocks, and adds actual block recesses to sandstone faces. Its final
multi-seed visual acceptance is still in progress; see the correction ledger.

The new normal world type is **Backcountry**. Granite Highlands and Red Canyon Country share a continuous Overworld, with seeded 24,000-block province placement, organic boundaries and broad blended transitions. Existing generator saves without a province field continue using Granite Highlands.

Red Canyon Country retains much lower regional floors than the granite mountains. Coherent plateau uplifts, nested major canyons, narrow tributary slots, selective steep Zion-like walls, mesas/buttes, regional eroded badlands and uncommon hoodoo amphitheaters extend the existing shared engine graph. Rare sandstone fins have actual finite openings. Most terrain remains ordinary wilderness between formations.

Broad vanilla sandstone/terracotta layers change palette at regional scale, with cream, red, orange, brown, pale gray and pink formations. Surface soils respond to slope, rock, routed washes and available moisture. Dry areas have sparse small trees, dry grass, scrub/dead bushes and uncommon cactus; higher sheltered plateaus and permanent river banks support substantial woodland. Giant granite groves and alpine outliers are excluded from red interiors.

The existing downhill routing supplies permanent creeks/rivers only where contributing catchments are strong enough. Smaller seasonal tributaries remain dry washes. Contained lakes are scarcer than in Granite Highlands. These are bounded headwater systems, not unlimited continental drainage; some major canyon floors have dry stretches and not every lake has an explicit outlet.

## Evidence

Three seeds: **8675309**, **-271828**, **314159265**. Exact 243 recorded Granite Highlands terrain, climate, ecology, surface and water fixtures remain identical to alpha.3. Red survey mean elevations are about Y131/Y129/Y127, versus the corresponding granite Y164/Y178/Y179. Regional inventories include all seven requested sandstone landform families and varied layered palettes; arch candidates remain uncommon.

Actual Minecraft server integration checks mixed generator serialization/reload, both province interiors, solid terrain and heightmaps, an actual supported arch, bedrock, caves and coal/iron/diamond ores. Existing Granite Highlands pine/summit/ledge-growth tests also run. Numerical ecology surveys verify dry washes, reliable water, sparse desert, substantial woodland and greener riparian corridors on every seed.

Rendered acceptance used 16 sampled locations per seed, 48 frames in all, generated through the normal Backcountry world creation preset. After corrections, 24 affected landscape/transition views were generated again; every final sampled view was inspected. The atlas is `build/reports/worldgen/province-locations.json`; the final 48-location set is preserved in `docs/screenshots/alpha4/`.

All six issues found during visual/independent review passed reproductions after correction: arches pierce the tapered fin flanks; their sidewalls retain sandstone geology; permanent channels win over dry tributaries; losing reaches taper into washes; sheltered woodland retains plantable soil; giant grove eligibility blends continuously. The complete engine suite and final client run passed (`build/red-final-acceptance.log`, 13m23s), along with all three required actual Minecraft server tests (`build/review-cavity-green.log`). The initial full client atlas passed in25m27s; the final development client used4GB to reduce accumulated memory pressure. These are world-generation acceptance runs, not a minimum-memory or FPS guarantee.

Candidate production JAR verification: 359,860 bytes, 36 valid JSON files, exactly two province tuning resources, normal preset **Backcountry**, no test classes/dimensions/resources. SHA256 `CA28C12F876F9489990D805AD5FC83CA04EF61E55F74B42449C0842AE4371739`. Alpha.3's preserved hash remains unchanged.
