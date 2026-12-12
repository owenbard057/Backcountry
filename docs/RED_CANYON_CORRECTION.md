# Red Canyon Country correction — alpha.5

The correction is complete and preserved as alpha.5. Alpha.4 remains available
as the previous release. Great Northern Forest development has resumed.

The existing province scale, main canyon outlines and sizes are retained. The
latest refinement adds actual block recesses to exposed sandstone, including
monument and mesa faces. Weak layers form small ledges and vertical joints form
recesses; caps and narrow rock spines retain support. Cavities are confined to
the exposed skin, with wet banks excluded. Newly exposed host rock behind that
skin receives the same sandstone geology after neighboring feature placement
has finished. This keeps gray interior stone from showing through the faces.

Dry ground now uses mostly red sand with smaller pale-sand patches. Open desert
uses mostly pale sand. Dirt, grass and gravel remain scattered; stream banks
favor gravel and grass. Sand has matching sand below it rather than a visible
dirt layer under every step. Empty routed washes incise only 1–2 blocks in pure
Red Canyon terrain, with a gradual depth blend toward neighboring provinces.

The wider correction removes natural arches, adds branching dry tributaries,
ravines and gullies, breaks sandstone formations into fractured shelves and
talus, reduces permanent water and mountain-style pines, and uses small open
dry-country conifers. Large province transitions now average about 1.1 km,
with separate overlapping geology, soil and ecological masks.

Drainage cuts happen after rock formations are shaped. Tributary floors are
graded against that completed rock terrain, and incompatible crossings into
lower catchments are rejected with their dependent branches. Geological ledges
stay out of shallow channel centers. Permanent desert streams retain a narrow
connected thread of water; losing headwaters still taper into dry washes.

## Verification recorded so far

Seeds 8675309, -271828 and 314159265:

- Exact 243 Granite terrain, climate, vegetation, surface and water fixtures
  match alpha.3. Existing Granite server resources, pine crowns, scarce high
  plants and barren summit fixtures pass.
- All 12,675 sampled landmark cells have no natural arches.
- All 35,294 sampled actual tributary-bed comparisons pass without a reversal
  greater than 5 blocks, refilled cuts or prescribed floors above ground.
- The refreshed perennial-stream check covers 61 reaches and 915 centerline
  samples without gaps or rising grades.
- Dry ground is about 93% sand; open desert is about 87% pale sand.
  Ordinary gentle dry gravel is about 1.1%, with much smaller patches;
  gravel remains more prominent at stream banks and talus slopes.
  All 17,455 sampled dry-wash columns are at most 2 blocks deep.
- Three-seed eligible cliff checks find 438/2177, 400/2640 and 481/2457
  recessed blocks. Protected rock ribs retain footing and surface anchors.
  Six 225-by-225 block volume audits find no detached fragments or removed
  surface tops. All six actual server tests pass; 32 sampled wall columns
  contain 309 carved blocks, with no gray host rock exposed behind them.
- All 900 near-interior surface endpoint comparisons match, and 120 boundary
  normals measure transitions averaging 1095/1078/1094 blocks.

These are world-generation checks, not an FPS or minimum-memory benchmark.
The development client uses a 4 GB heap and 24-chunk render distance for its
75-view atlas, followed by 21 affected views after the final gravel and rock
support fixes. Every view and all three relief maps were inspected. The latter
21 views cover canyon floors/rims, mesa/butte/hoodoo faces, ordinary desert
and streams across all three seeds. Older atlas frames record the earlier
palette; the dated image manifest distinguishes them.

Alpha.5 activates Granite Highlands and Red Canyon Country in one normal
**Backcountry** world. Northern prototype resources are inactive in this JAR.
Use a new world to see the complete corrected generation; existing player
saves have not been changed.

Playable JAR: `../../../Versions/backcountry-0.1.0-alpha.5.jar`.
SHA256: `BE58F691B064EA695F5D1AB146BD8E9507E517CFC68909CD192A8CB8A3C9A443`.
Final full correction/build: `build/red-alpha5-final-correction-build.log`.
Actual server: all six required tests pass. Final affected visual run:
`build/red-final-affected-views.log`. Screenshots and dated manifest:
`docs/screenshots/alpha5/`. Source snapshot: `build/alpha5-production-baseline.zip`.

