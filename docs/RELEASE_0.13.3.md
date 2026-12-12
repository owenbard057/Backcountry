# Backcountry 0.13.3

New worlds use layout 11, environment 16, terrain 26. Older worlds keep their own revisions and generate as before.

- **Spruce trees (environment 16).** Mountain and northern spruces used to grow as round, bushy blobs. They now grow as narrow, tiered spires (`TreeGeometry.spire`):
  - Whorls of boughs droop at the tips and stack into a cone about a third as wide as the tree is tall.
  - The trunk shows between the lower tiers.
  - The top third is a dense, narrow spike that ends in a pointed leader.
  - Big trees get short limbs inside their lowest tiers so the outer foliage stays attached.
  - Ancient rainforest giants, birch, oak, dark oak and jungle trees are unchanged, and so is the vanilla-trees mode.
- **Checks.** The tree architecture check now covers the spire model too: connected wood, supported leaves, size variation. All 14 wilds checks pass, and the terrain 23 and 25 benchmark signatures are unchanged.
- **Test server.** Spruce stands generated in a new world with no errors.
- **Tools.** `TreeGallery out FAMILY:height:giant ...` renders isometric tree models (family `SPIRE` is the new spruce). `TreeProfile height giant salt` prints a spire's width by level.

Evidence: `docs/0.13-evidence/spruce_before.png`, `spruce_after.png`.
