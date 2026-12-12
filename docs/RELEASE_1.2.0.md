# Backcountry 1.2.0

This release adds **Ancient Rainforest**, a temperate old-growth forest with a wild Pacific-style coast, and introduces reusable tree architecture across the new world's vegetation. The province complements Cascade Wilderness: rainforest supplies the coast, water, moss and huge trees; Cascade retains the inland alpine mountain identity.

The requested version is exactly **1.2.0**, without the previous alpha suffix.

## Install

Use Minecraft **26.2**, Java **25 or newer**, Fabric Loader **0.19.3 or newer**, and Fabric API **0.154.0+26.2**. Put `backcountry-1.2.0.jar` in the instance's `mods` folder and replace the previous Backcountry JAR. The separate sources JAR is for development.

Create a new world with world type **Backcountry**. A new dedicated server can use `level-type=backcountry:backcountry`. The new preset includes Granite Highlands, Northern Divide, Great Northern Forest, Red Canyon Country, Meadow & Plains, Tropical Archipelago, Cascade Wilderness and Ancient Rainforest.

New worlds save **layout 6 / environment 8 / terrain 5**. Existing generated chunks are retained. Older saved generators keep their earlier revisions and province sets, so they do not automatically gain the new province or tree models. Use a new world for the complete 1.2.0 landscape. Previously archived release JARs are retained.

## Ancient Rainforest geography

The province uses the existing advanced terrain and province pipeline with a new native coastal landform provider. It has moderate rolling uplands, low wooded ridges, ravines, river valleys, wet hollows and local escarpments. It does not introduce another major alpine range.

Placement prefers a coastal rainforest site backed by Cascade to its east. The rainforest coast faces west toward its ocean margin. Shared province weights blend the terrain and ecology; a rainforest/Cascade pair does not receive an artificial grassland division. Dry incompatible neighbors still receive the existing meadow/plains transition treatment.

Coastal anchors blend through compact smooth weights so choosing a neighboring anchor does not introduce a hard geographic switch. Large-scale warping keeps the coast organic. Province scale continues to use the current approximately 3,700-block cell system, with elongated coastal geography rather than a required square footprint.

## Cliffs, coves and offshore rock

Dark headlands alternate with lower coves, pocket shores and submerged shelves. Protected low sections can accumulate sand or gravel; exposed stretches retain rock. Forest reaches suitable cliff tops and rocky shelves rather than being separated from the ocean by a compulsory broad sand strip.

Sea stacks form groups close offshore. Their foundations continue underwater, and different candidates have different height, width, orientation and shoulder shapes. Smaller stacks, taller spires and broader vegetated islets share the same coastal field.

The final roughness pass addresses the smooth, overly regular cliffs and islets identified during review:

- Smaller broken points and narrow gullies interrupt the main coastline.
- Stack outlines use unequal warped lobes and rotated, asymmetric bases.
- Irregular shoulders and oblique clefts break up centered cone-like summits.
- Cross-joints, interrupted shelves and deeper bounded recesses roughen cliff faces.
- Protected caps, rock cores, supported ribs and fluid seals remain authoritative.

This roughening is confined to Ancient Rainforest coastal geometry and rock faces; it does not roughen every forest hill or change the other provinces' mountain recipes.

## Dark geology and shore materials

### Sandy coves, tidal pools and river mouths

Protected sections now contain broad, variable-width sandy beaches between rocky headlands. They form low intertidal sediment with irregular shallow depressions and connected-looking water pockets, rather than a continuous strip of cliffs. Shared water protection retains the low beach geometry through the later terrain-detail pass; it fills only columns below sea level.

Sea-stack candidates also extend into appropriate sandy coves, producing fractured rock formations rising through the sand. Sand and gravel deposition, driftwood and reduced beach canopy consume the same coastal context. Inland forest and exposed rocky headlands retain their own geometry.

Accepted stream courses can widen modestly over a low sandy mouth, capped at eight blocks half-width, while exposed cliff tributaries stay narrow. These mouths use the existing drainage graph and remain downhill. Tide pools use static vanilla water; this release does not simulate moving tides.

Large coherent patches use deepslate, andesite and tuff. Deepslate is more prominent than in the first preview. Exposed host-rock recoloring runs through the existing post-feature treatment so pale host stone does not dominate the dark coast. Actual ores and fluids remain present.

Moss-covered ledges, gravel, soil pockets and restrained mossy cobblestone accents tie the rock to its wet environment. Interior ground mixes moss, podzol and grass. Coast, forest, river and ocean receive separate rainforest biome identities, with deep cool greens, muted blue-gray water and a cool sky palette.

## Old-growth forest

Ancient Rainforest favors huge conifers with high, irregular crowns. Size cohorts include young trees, mature trees commonly in the 24–39-block range, and old-growth trees in the 38–52-block range. Large mature trunks can be two blocks wide and taper higher in the tree. Sparse birch adds contrast.

Coastal exposure reduces tree size and density. Trees on exposed stack tops use smaller targets, avoiding giant protected-forest specimens perched on every tiny island. Inland openings, moist hollows, stream corridors and density fields interrupt the dense stands.

The forest floor uses dense ferns and large ferns, moss, shrubs, patchy soil and terrain-aware natural compositions. From player height, the intended experience is an enclosed, shaded forest with giant trunks and lush groundcover. This is deeper and darker green than Cascade's brighter mountain forest.

## Fallen material and natural compositions

Seven initial rainforest compositions extend the existing Environmental Detail Piece System:

| Composition | Purpose |
| --- | --- |
| Nurse log | Moss-covered fallen wood with occasional supported seedlings |
| Fallen giant | Large trunk with broken branch and root elements |
| Fern hollow | Irregular moss, fern and shrub opening |
| Mossy bedrock | Buried wet rock outcrop and ledges |
| Stream deadfall | Wood and vegetation near a verified watercourse |
| Driftwood cove | Protected low coastal driftwood and gravel |
| Deadfall scene | Multiple logs with a broader moss/fern/understory footprint |

The larger deadfall composition bridges individual decoration and terrain with a footprint approaching 70 blocks across. Piece selection uses province identity, slope, curvature, moisture, canopy and hydrology context. These are natural environmental features, not buildings or ruins.

The driftwood eligibility check recognizes actual nearby ocean water. Nurse-log seedlings now use a compatible moss-placement predicate and a supported soil block, rather than an unreachable random condition.

## Connected water

Ancient Rainforest reuses the drainage graph, regional terrain analysis, water-column contract and rocky-stream morphology. It admits more separated rainfall courses and favors suitable valley heads. Courses follow measured terrain, remain downhill, and terminate in valid water or drainage sinks.

The province supports tiny creeks, ordinary forest streams, wide shallow rocky runs, lakes and larger channels. Near the coast, tributaries narrow so they can cross a headland lip without being rejected as an excessively deep, broad river cut. Short steep coastal reaches become cascades. Ocean outlets and coastal falls originate from accepted inland courses; no floating decorative sources are placed.

The shared watershed horizon remains bounded. A complete Cascade-to-rainforest-to-ocean river is not guaranteed for every paired region. Large coastal falls remain rare and depend on actual terrain and drainage.

## Tree overhaul across the world

Environment 8 replaces the ordinary and tropical tree geometry with a reusable connected-skeleton framework. It includes separate spruce, ancient conifer, oak, birch, dark oak, jungle and cherry recipes, plus varied palms.

Models vary height, lean, trunk taper, crown width, branch rotation, lower crown height, asymmetry, branch density and occasional broken/dead limbs. Broadleaf families have different proportions and fork patterns. Conifers use irregular bough tiers rather than repeated uniform foliage cones. Palms vary their frond count, rotation and spread while keeping connected curved trunks.

Ordinary forests now include smaller and larger age cohorts. Tropical jungle, cherry and palm populations also include smaller and larger models. Existing ecological suitability, tropical cherry elevation restrictions, beach palm spacing and alpine treelines remain in force.

Northern Divide keeps its **Y295** upper vegetation ceiling with thinning below it. Cascade keeps its higher nominal **Y380** limit and existing regional exposure variation. Bigger model availability does not override those province-specific limits.

Every model solves vanilla leaf-support distances on its completed skeleton. Branches are face-connected, and leaves remain naturally decaying rather than being made permanently persistent. Whole-model terrain checks reject ridge-intersecting skeletons before placement. Large crowns use a 16-block candidate margin and are independently reconstructed by neighboring chunks, including negative coordinates.

## Performance and compatibility work

- Terrain, coast anchors, stack candidates, environmental context and immutable tree models use bounded caches.
- Coastal proximity checks occur at cached detail candidates rather than for every groundcover block.
- Tree geometry and occupied-column validation are reused across neighboring chunk writes.
- Underground rainforest biome queries avoid unnecessary surface-drainage evaluation.
- Gentle surfaces now skip the expensive cliff stencil when the existing slope condition already proves no cliff can be produced.
- Revision serialization accepts layout 6 and environment 8; old stamp values remain valid.

These are measured local implementation improvements. The release does not claim maximum possible optimization or a universal FPS/chunk-speed gain. Dense old-growth terrain and cold regional builds can still cost more than an ordinary low-detail forest.

## Verification

The focused engine survey covers seeds **8675309, -271828 and 42**. It verifies forest, ocean, cliffs and stack scenes, low rainforest elevation, rainforest/Cascade placement, downhill course grades, ocean outlets, coastal cascades, cache borders, reversed parallel coastal sampling and stamp serialization.

The roughened terrain survey remained approximately **Y14–203**, retaining the non-alpine identity. In a 17-by-17 regional-site survey, each seed contained 22 paired rainforest/Cascade sites. Connected accepted courses in the sampled areas reached roughly **806–1,161 blocks**. Final coastal drainage counts are retained in the evidence logs. Three-seed coastal checks separately require sandy flats, inland tide pools and stacks emerging from beaches in each seed.

The final sampled drainage survey verified **five ocean outlets and ten coastal cascade reaches**. The 32-block coastal survey found 201/211/205 low dry-beach samples, 23/16/26 inland pool samples and 8/6/2 beach-stack samples across the three seeds. These are sampled columns, not counts of distinct entire beaches or pools.

The tree check covers **112 deterministic family/height/seed combinations**, connected log skeletons, leaf-support distances, bounded volume, small/large variation and chunk-clipped reconstruction. The final model sample generated 51,656 voxels in roughly 106 ms; this is a geometry microbenchmark, not full world-generation time.

Actual Minecraft GameTests separately generate inland forest, coast, offshore and sandy beach chunks. They check generated sand and tide-pool water blocks as well as forest cover, dark rock, solid water beds and saved revisions. Client tests render coast, stacks, canopy, player-height forest and sandy cove views. Screenshots were compared to the provided Pacific coastal reference photos, then the cliff/islet roughness and tidal beach relief were refined further in response to feedback.

The final actual-chunk run requested 36 FULL chunks across four scenes. It counted 7,276 log blocks, 13,204 leaf blocks, 2,151 moss blocks/carpets and 1,813 fern blocks in the forest scene, with a tallest measured log 52 blocks above its local bed. The beach scene contained 1,744 sand-bed columns and 369 inland tidal-water columns. All sampled water beds were solid. Direct chunk-request timing was approximately 78.5 ms median and 6.27 seconds summed; this includes neighboring pre-generation and is not an isolated per-chunk throughput benchmark or the entire server startup cost.

Legacy checks passed a 24-case fixed-input terrain matrix, negative/page borders, warm-cache and four-worker sampling, 243 retained Granite fixtures, and 1,323 retained Northern terrain/ecology/water/surface/saved-set rows. Independent review caught tree reach and terrain-intersection problems, which were fixed and rechecked.

The complete historical aggregate GameTest suite was not rerun as one batch; focused runs avoid the known combined-fixture heap pressure. Verification is bounded by these sampled worlds and sites. Screenshots do not prove every coast or every possible tree intersection is visually ideal.

## Debugging and exploration

Use `/backcountry locate ancient_rainforest` in a new Backcountry world to obtain province coordinates. `/backcountry where` reports the local province context. `/backcountry coast` exposes the coastal fields and canopy. Existing `/backcountry detail` and terrain diagnostics retain access to detail candidates and shared terrain/drainage fields.

The development captures use a pure-province fixture and are not production-world teleport coordinates. Release evidence is retained in the project's `docs/release-120-evidence` directory; `docs/ANCIENT_RAINFOREST.md` explains implementation contracts and focused test commands.

## Remaining limits

Waterfall placement remains tied to valid drainage and is not a guaranteed landmark in each coast section. The existing conservative fallen-log writer supports grounded fallen material and rejects unsupported spans; guaranteed giant log bridges across ravines or streams remain an extension. No custom volumetric fog, wave simulation or full continental hydraulic simulation was introduced.

The new tree framework and province are extensible through the existing recipes and detail JSON. Future tuning can add more distinctive coastal compositions without replacing the functioning province, terrain, surface or hydrology systems.

## Delivered artifacts

- Playable mod: `backcountry-1.2.0.jar` — 862,692 bytes.
- Source archive: `backcountry-1.2.0-sources.jar` — 503,593 bytes.
- Matching `.sha256` sidecars are beside each artifact in `Versions` and project `dist`.
- Package audit confirms version 1.2.0, Minecraft 26.2 compatibility, eight provinces, revisions 6/8/5, valid JSON and absence of GameTest fixtures in the playable JAR.
- Prior 0.1.1, 0.1.2 and 0.1.3 playable archives and the 0.1.3 source archive retain their recorded hashes.

Playable JAR SHA256: `535ee70e512489e933a62b2abc8e166ea76f3c0fd4ea060d401b1a6fc8788dee`.

Source JAR SHA256: `78838deb6e57075f6192b7e57a19c7fc35aa4439f146fbfd309b3d998659e61e`.

The final beach capture is retained at `Mod Files/backcountry/docs/release-120-evidence/beach.png`; other coastal, offshore and player-level forest captures are in the same folder. Final engine, actual-chunk, visual/build and package audit records accompany them.
