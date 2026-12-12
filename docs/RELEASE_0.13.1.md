# Backcountry 0.13.1

New worlds use layout 11, environment 15, terrain 25. 0.13.0 worlds (terrain 24) and older generate exactly as before.

- **Coastlines (terrain 25).** Where the open sea meets another province (Red Canyon, plains, forest), the shore used to follow the province border as one smooth arc for kilometres. Now it breaks into bays up to a kilometre or two across, headlands, small points and the odd islet. Headlands rise less than bays sink, so no line of coastal hills appears. Island coasts inside the archipelago and the Ancient Rainforest's sea-stack coast are unchanged.
- **/locate biome for snowy biomes** checks only snowy country, so a far-away snowy biome no longer stalls the server (a 60-second search crashed a test server in 0.13.0).
- **Tests.** The granite check no longer fails on a removed lake-listing method. One older Red Canyon river-continuity check (revision 0 worlds) still fails and predates this release.

Before/after: `docs/0.13-evidence/coast_before.png`, `coast_after.png`.
