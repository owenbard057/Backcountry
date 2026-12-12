# Cascade Wilderness

Added in Backcountry 0.1.2-alpha. The seventh province is a wet mountain wilderness inspired by the North Cascades reference photographs: broad mountain patches, strong prominence, branching forest valleys, snow-covered crowns and lush green lower slopes.

## Recipe and shared engine

`CascadeWildernessProvince` binds a dedicated `CascadeLandform` through the existing `TerrainLandform.Factory`. This does not reuse Divide's long anisotropic range recipe. Seeded, rotated and variably elongated mountain masses form connected patches. A low-frequency warp and mountain envelope distort the broad footprint. Primary ridges and occasional stronger asymmetric massifs create crowns; primary and side glacial valleys cut branching routes through the mass. Smaller spurs, cirques and rock joints follow that context.

`HierarchicalLandform` is an optional extension contract for native recipes. It exposes cached regional elevation, envelope, primary/secondary ridges, valleys, cirques and meso/micro fields. TerrainEngine blends each contributor once, tells shared analysis when native meso terrain is already present, and retains its existing regional analysis, erosion, density, caves and fluid seals. This contract can support future original province recipes without putting their algorithms inside TerrainEngine.

Cascade uses the shared valley-wall relief, bedrock shoulder/slab fields and bounded 3D fracture shell, with its own amplitudes between clean Granite and broken Divide. Its core height has a smooth ceiling approaching Y495; final terrain stays within the existing Y500 limit. Province placement remains the compact organic 3,700-block cell system.

## Ecology and water

Rock uses a dedicated rain-darkened palette dominated by deepslate, with cobbled-deepslate fractures and subdued tuff/andesite regions. Small broken mossy-cobblestone sections occur on lower faces, outcrops and stream rocks under a regionally varying upper moisture limit. The pale Granite palette stays separate.

Lower forest is dense, wet and bright green. Spruce dominates, with occasional birch, irregular openings, varied mature tree heights and uncommon large conifers. The dedicated moss/forest-floor/deadwood/understory/riparian profile reuses environmentally suitable existing natural compositions. Dry canyon and tropical compositions are not the Cascade default.

Forest follows valley walls and shoulders. Environment revision 7 gives Cascade a nominal upper limit around Y380 (35 blocks higher than revision 6), shifted by regional patches, valley shelter and exposure. Growth fades over roughly 80 vertical blocks below that local limit; crowns remain underneath it. Suitable soil-covered ledges support more upper forest, lower snow retreats above Y370, and moss/bush cover increases. Divide retains its separate hard Y295 ceiling. Grass/stone interleaving remains limited to broad mountain flanks; ordinary small cliffs and loose rocks retain their own boundaries.

Runoff, drainage and glacial suitability are declared in the Cascade JSON profile. The existing revised connected-drainage system routes on final analyzed geography, with variable rocky forest runs on suitable lower gradients, steeper cascades and mountain headwaters. The shared AlpineBasins system scours contained high-country hollows before erosion/density/hydrology; actual water fills their accepted plane. Snow and sheltered full snow-block deposits use aspect/terrain context. Very high glacial lakes can freeze under the existing alpine cold-cover rules.

## Saved worlds and navigation

The production Backcountry preset uses layout 5 / environment 7 / terrain 5 and explicitly saves seven provinces. Contrasting climates meet through lowland meadow/plain corridors; compatible climates can blend directly or through optional openings. Cascade tarns may feed narrow descending creeks through a modest measured sill, while ordinary headwaters remain. Earlier saved layouts and environments retain their original settings. Existing generated chunks are untouched. A new world is recommended to see the new layout consistently.

- `/backcountry locate cascade_wilderness` finds a province interior.
- `/backcountry locate cascade_wilderness mountains` finds high dry rock terrain.
- `/backcountry locate cascade_wilderness cirque` finds an accepted glacial lake.
- `/locate biome backcountry:cascade_forest` and the subalpine/alpine/water variants expose the local biome family.

## Verification scope

The release checks cover multiple seeds, mountain footprint/relief, bounded local height variation, wet forest canopy/understory, treeline exclusion, contained tarns, native-context seed variation, old implicit province sets and downhill connected drainage. An actual-chunk test inspects a forest, tarn and summit and checks real spruce logs, moss/ferns, sealed lake floors/fills and absent upper crowns.

Actual client views compare a mountain face/context, an elevated forest view and a player-height forest floor with the supplied reference photographs. Their bounded render distance does not prove an entire 1,500-block panorama. An initial 4,800-block geometry atlas supplies complementary large-scale footprint information; it predates the final crown tuning and is an H0 study, not actual vegetation or final chunk material details.

The photographs guide morphology and ecological character. Procedural Minecraft terrain is not an exact recreation of photographed locations. Existing drainage still has a bounded analysis/contributing-area horizon; this is not a continental fluid simulation.
