# Climate-aware province transitions — 0.1.3 alpha

Layout revision 5 inserts open geographic corridors into the existing continuous province field. It does not move province sites or change the seven registered province recipes. Terrain, climate, surface, hydrology and vegetation consume the resulting weights through their existing pipeline.

## Compatibility and optional openings

`ProvinceTransitionField.compatible` reads province climate profiles rather than a list of province IDs. Two hot provinces (baseline temperature at least 0.85) are compatible even when rainfall differs, allowing Tropical Archipelago to meet Red Canyon Country. A hot and a cooler province are contrasting. Other pairs require temperature difference at most 0.22 and moisture difference at most 0.50. Great Northern Forest and Northern Divide are compatible. Red Canyon and Northern Divide or Cascade are contrasting. Meadow & Plains can meet any province.

Every non-plains pair contributes a symmetric signal proportional to both weights. Contrasting signals create a smoothly growing meadow/plains buffer with an open core at a balanced border. Compatible pairs instead use a seeded, slowly varying optional-opening mask: many stretches blend directly, while others have grassland breathing room. All contributing pairs are evaluated, including three-province junctions; there is no abrupt winning-pair switch.

The corridor rescales the existing province weights and adds the displaced share to Meadow & Plains. Weights are normalized, including floating-point roundoff at fully open cores. Existing smooth terrain/profile blending creates the approach into low-relief ground. This is a geographic transition, not an extra decoration pass or a forced river strip.

## Ecology and neighboring climate

`ProvinceEngine.underlyingInfluencesAt` retains cached pre-corridor neighbors for environmental inheritance. Transitional plains inherit their weighted temperature and moisture using the actual local terrain. The original share of a standalone plains province keeps its own climate. Existing meadow/dry-plains selection therefore creates wetter green meadows toward wet forests and drier grassland toward canyon country.

`ProvinceEcology` retains mountain-native forest collars outside the open core, but attenuates their expansion into grassland. Final interpolated ecology cannot reduce the exact plains share. This prevents a coarse forest-collar lattice from filling a narrow meadow corridor with trees.

## Extending the system

A future province participates by providing its normal climate and terrain profiles and joining the saved province set. No additional adjacency ID registration is needed. Tune the shared compatibility thresholds if future climate families need different policy. A mixed preset must include a Meadow & Plains recipe for automatic buffers; a pure-province test or saved set without plains is preserved rather than silently expanded.

Layout revisions 0–4 retain their previous field. New production worlds save layout 5, environment 7, terrain 5. Existing chunks are untouched. Older saved generators keep their revisions and province set.

## Verification

`engineTest -PengineScope=adjacency` checks required examples, symmetric continuous normalized weights, both optional and direct compatible transitions, unchanged landmark positions, green/dry climate inheritance and open-core ecology across seeds 42, 8675309 and -271828. `ProvinceAdjacencyGameTest` generates real wet and dry buffer chunks and checks low relief, substantial grass surfaces, sparse trees and saved version stamps.
