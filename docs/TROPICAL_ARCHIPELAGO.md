# Tropical Archipelago — alpha.9

Tropical Archipelago is the fifth province in new Backcountry worlds. Its identity is ocean travel between lush islands: deep crossings, reef shelves, pale beaches, irregular mountain spines and occasional smaller volcanoes. Province placement retains the 3,700-block organic layout and 650-block blending envelope.

## Geography and materials

`TropicalIslandLandform` binds through the existing province definition factory. Its 2,400-block descriptor lattice organizes elongated major islands and three bent-chain satellites, while coherent coast warping shapes bays and shelves. Most of the pure interior is ocean. Ordinary mountains use connected spines, seeded summits and saddles; the interior refinement fades before the coast and preserves the existing normal-island shoreline.

Fairly common additional chains contain three to seven little sandy cays on shared submerged reef platforms. A three-seed descriptor survey found chains in 178 of 243 groups, with measured dry island diameters of roughly 30–95 blocks and center spacing of 90–138 blocks. Clear water gaps separate the sampled islands. Their vegetation uses independent deterministic small populations—usually one to three palms, sometimes bare—with open sand and sparse grass rather than jungle canopy or bamboo. Larger islands and the earlier medium satellites remain available.

Volcano descriptors occur in about 14% of island groups, subject to the actual province boundary. Their radii are 430–550 blocks and peaks 215–245, versus ordinary island radii of 660–820. They form smaller island landmarks rather than competing with the continental ranges. Dark coastal patches, lush lower slopes and blackstone/basalt upper flanks lead to a proportionally scaled crater. The lava plane fills the measured enclosed sub-plane floor; it is separate from water and rejected by structure suitability.

Sea level is 64. Seabeds have an explicit lower bound of 8, with deep ocean and irregular coral shelves. The shared terrain detail engine protects accepted shelves and crater geometry. The generator reconciles seabed columns below the former Y48 land floor and restores ocean bottoms and dry side walls after vanilla carvers. Delegated underground caves and ore features remain available.

Native Minecraft coral trees, claws and mushrooms are reused through `minecraft:warm_ocean_vegetation`. A Backcountry placed feature distributes them in the measured tropical reef biome; deep water remains open. Sand, sandstone, gravel, grass, moss, blackstone and basalt supply the coastal and volcanic palette.

## Ecology and the beach setback

Global, chunk-clipped jungle and palm features provide dense inland canopy, smaller trees, vines, ferns, azalea, moss and localized bamboo. Tree shapes use connected logs and naturally supported leaves rather than permanent leaf blocks.

Most palms grow behind the beach. A bounded, cached ocean-distance query checks eight directions every four blocks out to 48. Saltwater is identified by the accepted sea-plane contract, so freshwater streams do not suppress nearby palms. Palm acceptance is 2.5% within 16 blocks of ocean, 8% at 16–24, and 24% farther back on sand. Candidate selection, rooted terrain suitability and deterministic spacing further reduce actual tree counts. Inland palm/jungle density is retained. The distance query approximates an irregular shoreline rather than computing an exhaustive Euclidean distance field.

The little cay chains intentionally use their own sparse palm populations: their entire land area is close to water. The beach-setback survey applies to the larger islands; the cay survey separately checks small total populations and open ground.

Shared watersheds accept complete island courses at least 200 blocks long in environment revision 2 and only for pure Tropical sources. Four-block descending reaches can become cascades. Continental course length and waterfall thresholds retain the previous behavior. These are compact island creeks; large perennial rivers are not required on every island.

## Finding destinations

With commands enabled:

```text
/backcountry locate tropical_archipelago island
/backcountry locate tropical_archipelago volcano
/backcountry locate northern_divide mountains
/backcountry locate northern_divide cirque
```

Island searches choose measured dry shores. Volcano searches choose a lava-free rock rim. Mountains require actual alpine elevation and nearby prominence, while cirques require an actual contained high lake. A missing landmark produces an honest failure rather than substituting forest or an unfilled basin. `backcountry:alpine` remains the Granite Highlands biome.

## Revisions and extension points

The new preset saves layout revision 2, environment revision 2, terrain revision 1 and all five province IDs. Existing worlds retain their saved sets/revisions. Compact Divide basins are enabled only for the new environment and compact layout; older Divide descriptors remain unchanged. Environment 1's Divide biome labels receive the requested elevation-aware classification correction.

Future ocean families can override `TerrainLandform.minimumHeight` and `waterPlaneAt` without changing shared erosion equations. Generic accepted oceans receive drainage surfaces, shore protection, seabed materials and deeper side-wall sealing. A custom Tropical provider without island descriptors can still sample normally; island/volcano searches return absent. Biomes, ecology, lava descriptors and structure rules still need their own explicit definitions and tests. See [the extension guide](TERRAIN_EXTENSION_GUIDE.md).

## Verification

Model scopes include `tropical` and `provincecommands`; the full build includes them. Disposable server GameTests cover actual coral, resources, roots, leaf support, negative generation orders, fluid ticks, crater edges and source-to-sea streams. Client visual tests capture normal worlds with foliage, including shoreline, palms, jungle interior, reefs, open crossings, mountains, smaller volcanoes and Divide destinations. Release-specific counts and cold generation timings belong in the final verification report; model checks are not FPS measurements.
