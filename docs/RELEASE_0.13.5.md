# Backcountry 0.13.5

New worlds use layout 11, environment 17, terrain 27. Older worlds keep their own revisions and generate as before.

- **Lake shores (terrain 27).** Ordinary basin lakes, the ones that fill a hollow to its rim (common in the Appalachian Highlands, High Plateau and forest country), used to have smooth oval shores that followed one contour line. Their shallow margin, up to four blocks deep, now breaks into low points, small headlands and islets flush with the water, so shorelines are irregular like real lakes (`WatershedEngine.raggedShore`).
  - Unchanged: alpine lakes above Y280, plains glacial lakes, Northern Forest and Divide lakes (they already had shaped shores), and rivers that cross a lake margin.
- **Province review.** I rendered the Appalachian Highlands, High Plateau and Great Northern Forest. River banks in flat forest country are already gentle (one-block steps), and the plateau rock outcrops are intended caprock, so I left both alone.
- **Checks.** All 14 wilds checks pass, and the terrain 23 and 25 benchmark signatures are unchanged. Lake chunks generated with no errors on a test server.
- **Tools.** `BasinFind seed x z r` finds basin lakes. `BankProbe seed terrain x0 z0 x1 z1` prints a cross-section.

Evidence: `docs/0.13-evidence/lake_shore_before.png`, `lake_shore_after.png`.
