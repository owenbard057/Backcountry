# Ancient Rainforest — 1.2.0

Ancient Rainforest adds an original temperate coastal forest recipe to the existing province graph. It is the wet, wooded country between the Pacific-style coast and inland Cascade mountains. Its native terrain remains below the alpine scale; its main spectacles are old-growth trees, dark headlands and grouped offshore stacks.

## Placement and terrain

Layout 6 pairs rainforest regional sites with Cascade sites to their east. The coastal provider faces west toward its ocean margin. Other provincial neighbors still use the shared organic blend field and climate transition policy. Rainforest/Cascade neighbors blend directly without an inserted open grassland boundary; incompatible dry neighbors retain the meadow/plains buffer.

`AncientRainforestLandform` provides low forest ridges, rolling uplands, wooded ravines, cliffs, coves and submerged shelves. Mixed worlds use compact smooth coastal-anchor weights. Pure province development worlds use a broad seeded coast field. Both sample absolute coordinates and use bounded caches; neither inspects generated chunks to decide geography.

The coast combines three scales: broad warping and headlands, smaller broken points and coastal gullies, then local rock irregularity. Sea stacks use clustered 96-block candidate cells, elliptical rotated bases, warped outlines, unequal lobes, asymmetric shoulders and oblique summit clefts. Foundation geometry continues below sea level. Stacks retain solid roots instead of becoming decorative pillars placed over water.

Protected coves flatten into variable-width sandy tidal flats instead of continuous cliff walls. Distorted small depression fields create shallow seawater pools and broken channels inside the beach. Stack candidates extend onto suitable sand, producing rock formations that emerge through it. Sand/gravel sediment and reduced beach canopy use the same coastal mask; headlands retain their rocky cliffs.

Ancient rainforest cliff skin has a province-specific 6.5-block maximum recess budget. Cross-joints and ledges break up exposed faces while the existing density contract protects caps, internal cores, supported ribs and fluid seals. Forest hills do not receive this cliff roughening.

## Surfaces and ecology

Large geological patches use deepslate, andesite and tuff. Exposed host rock is recolored after compatible vanilla features; actual ores, fluids, live tree blocks and block entities remain intact. Protected low shores can use gravel or sand. Exposed coast and steep terrain favor rock; inland ground mixes moss, podzol and grass.

Four new biomes cover rainforest, coast, ocean and river. Their cool, deep greens contrast with Cascade's brighter foliage. Underground biome queries avoid surface drainage work. Existing caves, aquifers and underground feature generation remain delegated through the established generator contract.

Canopy and understory respond to local slope, opening fields, moisture, bank context and coastal exposure. Mature spruce cohorts are commonly 24–39 blocks high; ancient specimens can reach 38–52. Younger cohorts remain present. Exposed stack trees are capped to a smaller 7–17-block target before exposure reduction. Sparse birch breaks up the conifer forest.

## Water and detail pieces

The shared connected-drainage engine supplies real rain-fed courses, lakes, rocky streams and ocean outlets. Rainforest lowers eligible valley-source thresholds and permits more separated courses within its existing regional budget. Near the coast, tributaries narrow so channel validation can carry them over a headland lip. Measured steep coastal reaches use cascade morphology; no floating decorative water source is introduced.

Low sandy mouths use a modest widening factor on accepted courses, capped at eight blocks half-width. This preserves the downhill drainage graph while allowing a protected creek mouth to spread across tidal sediment. Rocky-run morphology is suppressed in these sandy mouths; exposed cliff tributaries keep their narrow geometry.

Rainforest is eligible for the existing wide shallow rocky stream system. Its province-specific detail profile boosts moss, fern hollows, understory, deadwood and riparian compositions. Initial JSON-authored pieces are:

| Piece | Environmental role |
| --- | --- |
| `ancient_nurse_log` | Fallen wood with moss and occasional supported seedlings |
| `ancient_fallen_giant` | Large fallen trunk, broken branch and root composition |
| `ancient_fern_hollow` | Coherent moss/fern/shrub opening |
| `ancient_mossy_bedrock` | Buried outcrop, ledge and wet groundcover |
| `ancient_stream_deadfall` | Stream-bank wood and vegetation |
| `ancient_driftwood_cove` | Protected low coastal driftwood and gravel |
| `ancient_deadfall_scene` | Larger multiple-log scene with a broad fern/moss footprint |

These extend the existing Environmental Detail Piece System rather than registering buildings or Minecraft structure templates. Candidate rules consume terrain, climate, canopy and hydrology context. Ocean proximity is checked at cached coastal candidates so driftwood does not require a freshwater creek beside every cove.

## Tree architecture

`TreeGeometry` uses one connected skeleton builder with distinct spruce, ancient conifer, oak, birch, dark oak, jungle and cherry recipes; palms use a separate curved-trunk/frond recipe. Height, lean, branch rotation, crown proportions, asymmetry and age alter each model. Leaf distances are solved on the completed skeleton and leaves remain naturally decaying.

Environment 8 adopts the new models in ordinary and tropical decoration. Older environments keep their geometry. Tree candidates extend 16 blocks beyond ordinary chunk bounds so large crowns can be reconstructed independently by neighboring chunks. Complete models are checked against analytical terrain and ecology before writing, preventing a nearby ridge from silently cutting a branch skeleton.

## Debugging and verification

- `/backcountry locate ancient_rainforest` locates the province in a new mixed world.
- `/backcountry coast` reports signed coast distance, normal, headland/cove/cliff/stack masks, exposure, province influence and canopy.
- Existing `/backcountry detail` and terrain diagnostics expose candidate decisions, drainage, accumulation, erosion and related shared context.
- `engineTest -PengineScope=ancient` covers three seeds, province pairing, submerged terrain, forest/cliffs/stacks, sandy coves/tide pools/beach stacks, downhill courses, ocean outlets, coastal cascades, stamp serialization, reversed parallel sampling and coastal cache borders.
- `engineTest -PengineScope=trees` covers 112 models, branch connectivity, leaf support, bounded volume, size diversity and chunk-clipped reconstruction.
- `runGameTest -PtestFilter=backcountry-test:ancient_rainforest_game_test_*` generates actual inland/coastal/offshore chunks and checks trees, floor cover, geology, water beds and revision stamps.
- `runClientGameTest -PvisualProvince=ancient -PvisualSeeds=42` captures actual coast, offshore, canopy and player-height views.

Evidence is retained in `docs/release-120-evidence`. These are focused tests and local performance measurements, not a claim that every possible coast or the entire historical aggregate suite was tested.

## Compatibility and limits

New production worlds use layout 6 / environment 8 / terrain 5 and all eight provinces. Chunk stamps serialize the new revision values. Older saved generators retain their province sets and revision paths; installing 1.2.0 does not retrofit rainforest into those maps or rewrite existing chunks.

The shared watershed still has a bounded contributing-area horizon. Full inland-Cascade-to-ocean rivers are possible only where a valid accepted course crosses the intervening terrain; pairing does not guarantee one across every province pair. Waterfalls depend on measured flow and drops. Large waterfall compositions and guaranteed cross-ravine fallen-log bridges remain further tuning/extension work. The current fallen-log writer conservatively rejects unsupported spans. No custom volumetric fog or water simulation was added.
