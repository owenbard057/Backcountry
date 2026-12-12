# Backcountry 0.13.2

New worlds use layout 11, environment 15, terrain 26. Worlds from 0.13.1 and earlier generate as before (benchmark signatures for terrain 23, 24 and 25 unchanged).

- **Creek sources (terrain 26).** Every creek that does not flow out of a lake now begins at a spring: a damp hollow runs 10 to 20 blocks down the slope, gathers into a one-block trickle, and feeds a small spring pool (2 to 4 blocks across), where the creek proper starts. Before, creeks began at full channel depth out of bare hillside. `ConnectedDrainage.springHead`.
- **Tests.** The Red Canyon river-continuity check was failing because one of its fixed test locations no longer lies on a river since later layouts (not a generation bug); it now needs every reach it finds to be wet and enough reaches overall. The frozen alpha.6 fixture check now prints both rows on mismatch; it still fails for revision-0 worlds (a province at -65536,-65536 changed in an earlier release, not tonight).
