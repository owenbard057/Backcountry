# Alpha12 environmental restoration

This pass restores small hills, rolling forest shoulders, wet hollows and local geological variation beneath the advanced mountain engine. It also expands complete drainage courses, adds environmental compositions to all five registered provinces, and softens grass/stone margins specifically on broad mountain flanks.

## Version contract

New Backcountry worlds use layout 2, environment 4 and terrain 3. Earlier serialized revisions retain their generation paths. Existing blocks are not rewritten, and merely installing alpha12 does not promote an old world's generator settings. Use a new Backcountry world to evaluate this pass consistently.

The layout cell remains 3,700 blocks, with the existing domain warp and organic boundaries. Environment 4 widens the transition parameter from 650 to 1,050 blocks. The terrain correction preserves the existing macro landforms, elevation envelopes, ridge systems, canyons, volcanoes, island outlines and measured reservoir protection.

## Forest terrain and drainage

`LowlandRelief` blends the previous local detail vocabulary back into quiet terrain using continuous slope, elevation and water-protection masks. Broad rolling shoulders and hollows vary with each province's detail profile; the correction fades out as terrain becomes steep or high. Receiving drainage corridors remain quieter than neighboring slopes. The advanced regional erosion, drainage and deposition fields remain authoritative.

The reference comparison led to a second amplitude pass: ruggedness and runoff now contribute more strongly to local hills. This is particularly noticeable in the ancient northern lowlands, where the first correction averaged less than half a block. The revised three-seed survey averages approximately 1.10–1.16 blocks of local change there, with individual samples up to 5.57 blocks. These are differences from terrain 2, not total regional relief. Temperate understory also gains coherent moist patches, with separate Granite, Divide and Northern Forest strengths; the alpine density fade still applies afterward. Jungle and desert do not receive that temperate boost.

The previous connected-water path retained only one accepted perennial course per 2,048-block source region. Environment 4 accepts up to three complete, separated sources, using twelve bounded eligible attempts. Each course still follows the existing shared drainage graph, reaches measured receiving water, receives a non-increasing water grade, and passes the existing bank/depth checks. Incomplete fragments are not re-enabled. This adds connected feeders where valid terrain allows them; it does not guarantee three courses in every region.

The existing wide shallow rocky stream classification remains a subset of suitable temperate routes. Tropical and canyon waterways keep their exclusions and existing morphology.

## Province transitions and alpine ecology

Canopy and understory contributions now use each contributing province's ecological context before blending. Initial tree species and environmental-piece materials use stable weighted province choices instead of a single dominant palette. The alpine contribution no longer switches its cutoff abruptly at 50 percent influence: the limit weakens continuously as mountain influence falls.

Pure alpine terrain retains the prior irregular upper vegetation limit and progressive thinning beneath it. Surface blending cannot place grass above that limit. Species-specific and native waterways still have their own rules; this pass does not claim to remove every perceptible environmental boundary.

## Mountain surfaces

Terrain 3 admits broad moderate rock faces into the density detail stage. Previously a six-block stencil requiring an eight-block drop rejected many ordinary mountain sides before the geological density function ran. The new twelve-block exposed shell protects its cap, soil, deep core, narrow fins and fluid seals. Fractures use actual vertical coordinates, with different joint, cross-fracture and ledge responses for granite, alpine, layered sandstone, volcanic and ancient northern geology.

The normal-material sidewall comparison exposed another limit: protected density recesses can remain hidden beneath uninterrupted surface terraces. `MountainFaceRelief` therefore incises shallow world-space joints into suitable geographic faces as well. Interrupted oblique planes create visible gullies and intact rock ribs. Maximum additional incision is four blocks for granite, nine for Divide, 5.5 for sandstone, 4.5 for volcanic terrain and 1.2 for ancient northern rock. Continuous slope, mountain-envelope, exposure and reservoir masks keep this away from gentle forest floors and fully protected water basins. Province weights blend the response; no cliff structures or repeated cliff templates are used.

Environment 4 adds grass/stone interleaving only within a broad mountain-flank mask. The mask measures inherited relief over 96 blocks and checks local slope, mountain envelope, water, talus and alpine suitability. Small clustered speckles allow stone on the grassy side and supported grass pockets on the rocky side. Small boulder compositions are placed later and retain their solid geological surfaces. Local sharp cliffs and low isolated outcrops do not receive this broad-flank effect.

## Environmental composition module

`environment/detail/` contains immutable piece metadata, a validated registry, terrain context, globally anchored candidates, transforms, geometry and a guarded Minecraft placement adapter. Bundled resources are `data/backcountry/environment_detail/library.json`, `refinements.json` and `profiles.json`.

The library contains **86 distinct compositions**: an initial 64-piece vocabulary plus 22 further province-specific recipes. Categories cover boulders, outcrops, deadwood, forest floors, understory, talus, alpine debris and riparian pieces. It supports rotation, mirroring, optional components, partial burial, different conformity modes, irregular groundcover, spacing and scale budgets. Most pieces are small or medium. Four rare larger fields represent granite erratics, Divide cliff debris, windswept alpine rocks and collapsed canyon shelves. Their bounded horizontal reach is approximately 43–45 blocks; they comprise separated, supported components rather than a solid structure footprint.

Cliff-base recipes can require a measured steep source upslope, sampled once at the candidate along the existing flow context. Province affinity maps restrict particular compositions, so tropical humid rock pockets and northern litter recipes cannot drift into inappropriate environments merely through a generic category. Soil and moss patch radii are capped at two blocks; broad brown or green disks are not used as forest-floor compositions.

Province pools differ deliberately:

| Province | Stronger detail emphasis |
|---|---|
| Granite Highlands | Coherent boulders, slabs, outcrops, restrained forest floor and debris |
| Northern Divide | Broken alpine geology, talus, outcrops, sparse lower forest detail |
| Great Northern Forest | Leaf-littered ground, fallen material, shrubs and riparian cover |
| Red Canyon Country | Layered outcrops, dry debris and limited sheltered/riparian vegetation |
| Tropical Archipelago | Fern-rich understory, mossy ground, jungle deadwood and island outcrops |

Candidate suitability consumes existing elevation, slope, curvature, erosion, exposure, moisture, forest density, drainage, actual water proximity and alpine growth limits. No independent watershed is calculated per decoration. Bounded caches reuse context and geometry columns. Root/leaf collars, fluids and block entities are protected; newly occupied air positions require support. Structure-start/reference chunks are conservatively excluded from the new pieces because natural stone cannot reliably distinguish structure blocks.

The module runs after existing vegetation and scatter, only for environment 4. It does not replace successful trees, the older boulder system or micro vegetation. Vanilla `leaf_litter` is used on suitable supported forest floors. Weighted material choice preserves one connected wood species per composition while allowing soil and understory palettes to mix through province transitions. Natural fields use the same downstream composition module; no building, ruin, or forced terrain flattening is introduced.

## Diagnostics and extension

### Post-package Granite refinement

**0.1.1 alpha status:** the pale Granite refinement described below is now packaged and gated by terrain revision 4, preserving alpha12's terrain-3 palette. Meadow & Plains is also now registered, with its own sixth environmental profile. Environment 5 changes loose stones and subalpine spacing; the following account records the earlier alpha12 pass.

The working source includes a further terrain-3 Granite host-rock palette, compared against the pale gray faces in the reference document. Stone and andesite form the host; narrow interrupted mineral seams replace broad deepslate regions. A bounded per-worker column cache reuses the host field. Other pure gray-rock provinces and saved revisions retain their palettes. Three-seed checks and the actual same-coordinate Granite forest/wall/player capture passed. This refinement is **not in the current verified alpha12 JAR or its sources JAR**: account usage exhausted automatic approval review before the next canyon capture and final rebuild. The pending canyon capture lives in the test-only `EnvironmentRestorationVisualTest`; no player worlds were opened.

With operator commands enabled, `/backcountry detail` prints the player's environmental context and nine nearby candidate decisions, including piece IDs and rejection reasons. This is an inspection tool, not a gallery writer.

To add a province, register its existing province/terrain recipe, then add its named detail profile and category weights. The detail registry does not restrict the number of province profiles. To add compositions, author bounded components and suitability rules in the library; no generator rewrite is needed. This initial implementation reads packaged resources at startup. Live resource reload, hundreds of compositions, and a placement gallery remain future work. Cascade Wilderness and Meadow & Plains are not registered provinces in this release.

## Verification and limits

The focused suites cover three seeds and all current province terrain profiles, retained macro geography, fully protected reservoirs, continuous mixed-alpine limits, deterministic detail candidates, negative coordinates, transforms, habitat gates, palette mixing, spacing, and equal whole-area versus chunk-partitioned geometry. A separate drainage suite compares the same terrain with old/new environmental budgets and checks downhill courses and shallow rocky depth.

A disposable headless Minecraft test checks actual Northern Divide and Great Northern Forest chunks, native litter survival, vegetation, solid surface caps, saved generator codec round trips and chunk version stamps. The final run recorded 23 litter blocks, 512 log blocks, 1,170 small/tall plants, 32 supported sampled caps and 14 actual mountain air recesses. Fixture work took about 9.1 seconds, excluding the test server's initialization of all historical dimensions. Narrow rooted fins have an explicit opposing-face regression and retain protection across their full width. These are bounded smoke measurements, not a general chunk-generation benchmark.

Controlled mountain fixtures check meaningful 3D recesses, protected anchors, rooted narrow fins and both directions of grass/stone mixing. Natural face surveys report coverage separately. Normal-material, foliage-enabled captures now cover forest, stream-bank and mountain-face views in Northern Forest, Divide and Granite, with terrain-2 comparisons at the same seed and target coordinates in Northern Forest and Granite. They prompted the stronger local relief, temperate ground-cover and visible-joint refinements described above. Additional actual-world views cover a roughly 60/40 Northern Forest/Divide forest transition at (-6000, -2808), a naturally selected northern forest composition, and the Tropical jungle interior. The mixed site retains green rolling forest, understory and rock exposure without an obvious seam within that view; the tropical view retains a distinct layered jungle with moss and ferns. Screenshots and camera logs are retained in `docs/environment-restoration-evidence/`; these are bounded close views, not exhaustive visual acceptance of every province, seed or transition. The complete historical regression suite has not been rerun for this release.
