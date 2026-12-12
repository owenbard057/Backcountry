# Terrain 21 · Regional elevation

Backcountry Wilds 0.9.0 uses layout 9, environment 13 and terrain 21 in its new-world preset. It adds all 62 crops in the [location catalog](WILDS_TOPOGRAPHY_LOCATIONS.md) to Great Northern Forest, Tropical Archipelago, Meadow and Plains, Ancient Rainforest, Appalachian Highlands and High Plateau. Mountain and Red Canyon source grids remain byte-identical. Existing saves retain the generator revisions stored in the save. Create a fresh Wilds world to see the new crops by default.

## How the land fits together

The seed chooses a catalog entry for eligible inland and coastal terrain. Each crop follows a fitted local baseline. A smooth perimeter fade and the existing province weights blend the sampled shape back into surrounding native terrain. The procedural base, water routing, ecology and surface generation continue between crops. Signed sea elevations can form new islands or channels around eligible native coasts. Existing reef, cay, volcano and sea-stack protection comes from the native providers. Inland lakes and rivers still use Wilds’ hydrology, so a named lake crop supplies terrain relief without promising the surveyed lakebed or its exact water outline.

The builder uses the same Mapzen/Tilezen Terrarium AWS Terrain Tiles, crop orientation, grid resampling and bundled gzip BCT format used for the earlier ranges and canyons. Regional tiles preserve linear relief and sign. Seven small or coastal areas use zoom 13 from that same source to retain shoreline detail or reduce outliers. Rialto uses a shallow coastal floor to limit a deep source artifact. The imported sea floor is a coarse shape derived from Terrain Tiles. Survey-quality reef, lake and river geometry would require additional source layers.

The [catalog TSV](../src/test/resources/backcountry_wilds_topography/regional21.tsv) stores crop coordinates, orientation, source zoom and the optional depth floor. The committed grid checksums are in [SHA256SUMS](../src/main/resources/backcountry_wilds_topography/regional21/SHA256SUMS). This command builds into `build/topo-regional21` for inspection and checksum comparison before any asset update.

```powershell
.\gradlew.bat topoTemplates -PtopoSet=regional21
```

The terrain-21 canyon recipe bounds the input to the butte height curve and uses feature-owned noise for the terrain and river masks. The loader now shares canyon selection and rim metadata, skips unused canyon drainage arrays, and delays catalog initialization until a cell actually selects a real canyon place. Mountain sampling checks conservative apron bounds, skips ineligible anchors early and skips procedural gully work when a template already supplies its valley field. The initial diagnostic world now runs only with `-Dbackcountry_wilds.startupDiagnostics=true` or an explicit diagnostic accessor. Historical benchmark and terrain tests can be selected independently of the current preset.

Wilds 0.9.1 shares cold lake floods, lake tiles and stream courses across generation workers. It also shares their routing grid and skips tropical islands' satellites, cays and reef platforms outside their influence bounds. The 150-chunk parallel benchmark ran in 61.2 seconds on 0.9.1 and 79.5 seconds on 0.9.0, with the same biome, noise and surface checksum. This benchmark excludes runtime rendering, lighting and vanilla decoration.

## Distant Horizons and Turbo

Wilds advertises generation from block-size columns through chunk-size columns. Distant Horizons can ask for coarser data at distance, while Wilds continues to derive all preview terrain from the saved seed and revisions. A disposable terrain-21 client with Distant Horizons 3.4.0, Turbo 1.6.3, Iris, Sodium and Photon successfully registered the Wilds preview, returned nine LOD probes through 512 blocks and captured a frame. Turbo’s own generator explicitly delegates the Wilds Overworld. Turbo can stay installed, with Wilds generating that dimension’s LOD data. SeedGen’s generator check likewise excludes this generator type.

Starting with 0.9.1, Wilds applies a session-only 25% overdraw radius when a single-player Wilds world opens and Distant Horizons is using Automatic. Explicit Distant Horizons settings take precedence. Use `-Dbackcountry_wilds.dhNearLodOverlap=false` to retain Distant Horizons' automatic behavior. While testing an empty ring with Photon 1.4, set Distant Horizons **Overdraw Prevention** to **0.0**, turn off **Dither DH Fade**, and set **Vanilla Fade Mode** to **None**. Under **Shader Pack Settings → Mods → Distant Horizons**, set **Overdraw Distance** to **64** and **Overdraw Fade Length** to **4**. Photon also clips distant geometry against the configured render distance, so a moderate Minecraft render distance reduces how much terrain depends on incoming live chunks. [Distant Horizons graphics API](https://distant-horizons-team.gitlab.io/distant-horizons/com/seibel/distanthorizons/api/interfaces/config/client/IDhApiGraphicsConfig.html)

## Verification entry points

```powershell
.\gradlew.bat --offline '-Ploader_version=0.20.1' engineTest '-PengineScope=regionalrelease'
.\gradlew.bat --offline '-Ploader_version=0.20.1' engineTest '-PengineScope=chunkbench-areas'
.\gradlew.bat --offline '-Ploader_version=0.20.1' engineTest '-PengineScope=chunkbench-areas-legacy'
```
