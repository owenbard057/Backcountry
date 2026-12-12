# Terrain 19: the detail pass

Backcountry Wilds 0.7.0 publishes terrain 19. It answers the play-test feedback on 0.6.0: domed mountains, odd summits, jagged cuts, and palettes that read as straight lines or big blotches. Worlds made on terrain 18 and older keep their terrain and palette.

## Mountains

- **Real ridge networks.** Ranges use a new template set (`backcountry_wilds_topography/ranges19`, built by `TopoTemplateBuilder -Dtopo.v2=true`). The old set was rank-equalised and blurred six times, which left smooth domes. The new set keeps the real elevation (cropped, lightly blurred, 1.15 hypsometry), so ranges show branching ridges, side valleys and several summits.
- **No horns, no cone.** The faceted horn is gone on these ranges, and the edge budget now lowers the whole relief near the province edge instead of planing it into a cone.
- **Broad-shouldered summits.** The top of a range is eased over (`tanh` above half its peak), so summits no longer rise into needles. Tall ranges stand about 20% lower.
- **Calm gullies.** Gully erosion keeps two octaves, fades in only on real slopes, and cuts more than it adds, which removed the spike columns and slot cuts it used to make on foothills.

## Rock and snow

- **Snow on high faces.** Above the snow line, snow clings to steeper rock the higher it is, with frayed edges, so tall summits are white instead of bare grey.
- **Textured grey rock.** Stone and andesite interleave in patches tens of blocks wide at every height, and small lenses of diorite and tuff break up the faces.
- **Wavy beds.** Natural beds (Divide, High Plateau, pale coast) also bend over tens of blocks, wobble in 3D and pinch out as lenses, so no hillside shows ruled lines.
- **Broken outcrops.** High Plateau cliff bands break into ledges and grassy gaps along their run.

## Ground

- **Soil mosaic.** Forest floor is grass with small clustered podzol patches and scuffs of coarse and rooted dirt; open ground has small worn coarse-dirt patches. Their density drifts slowly, so some woods are clean grass and others well littered.
- **Red country edge.** Dry soil in the transition mixes coarse dirt, red sand and a little rooted dirt and gravel in small patches; outcrops there are small and ragged; red-sand and grass contacts are speckled.
- **Sand sheets.** Red sand sheets carry small grit patches, and red and yellow sand mix where they meet. Flat slickrock carries small drifts of sand.

## Red Canyon cuts

- Washes are broad shallow swales instead of narrow trenches.
- Canyons shallow out toward the province edge instead of ending as a half-depth stepped trench in the neighbouring country.
- Slot canyons only cut the high interior of the province, and joint notches in canyon walls are shallower.

## Developer tools

- `PerspectiveLook` (args `seed terrain camX camZ camY yawDeg pitchDeg out.png [width height distance]`) draws an in-game-like perspective view from the real blocks: top blocks on the ground, rock on faces, with sun shading and haze.
