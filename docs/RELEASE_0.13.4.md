# Backcountry 0.13.4

New worlds use layout 11, environment 17, terrain 26. Older worlds keep their own revisions and generate as before.

- **Birch trees (environment 17).** Birches used to have small, lopsided crowns on long bare stems. They now grow as real birches do (`TreeGeometry.slenderBirch`):
  - A slender stem, and about half of them lean a little.
  - A narrow, upright, oval crown over the upper half to two-thirds of the tree.
  - The crown is built from small lobes that hang off short twigs, so its edge stays light and broken.
  - Oak, dark oak, spruce spires, rainforest giants and the vanilla-trees mode are unchanged.
- **Checks.** The tree architecture check covers the new model (now 144 models). All 14 wilds checks pass, and the terrain 23 and 25 benchmark signatures are unchanged.
- **Test server.** Birch generated with no errors in Appalachian forest.

Evidence: `docs/0.13-evidence/birch_before.png`, `birch_after.png`.
