# Granite Highlands — alpha.3 refinement

October 1, 2026. This pass extends the working alpha.2 province; it retains the generator integration, continental/massif layout, shared terrain/climate/water graph, vanilla underground gameplay and existing granite/forest identity.

## What changed

- Broad variable valley floors, long existing corridors, side drainages and gentler basin floors between mountain systems. Mountains retain their large scale; broad valleys occur selectively.
- Regional mountain shoulders and occasional broad, steep or elongated granite masses. Lower valley walls have medium-scale weathered ribs and broken shoulders; the added relief fades away on valley floors and quiet low terrain.
- Dense mixed lower forests (oak/birch plus conifers), gradual conifer dominance and thinning with altitude, shelter-dependent treeline and nearly bare alpine terrain. Rock exposure is continuous with height, slope and fractures, with small soil/flower pockets below barren summits.
- Rare subsidiary scoured basins produce smaller irregular alpine tarns through the existing lake containment system. Larger lakes and downhill creeks/rivers remain.
- Larger uncommon embedded slabs/outcrops and terrain-responsive boulders. Each rock column meets actual ground; wet columns are excluded.
- Pine models repaired: short crown widths/start heights scale with tree height, narrowing tips stay on their trunks, giant trunks taper to a single leader within their upper crowns, branch lengths fit the foliage, and trunk tips are capped with leaves. Real short, regular and giant fixtures reproduced exposed logs before the fix.
- Scarce high-country shrubs and 3–5-block pines, including sheltered rocky ledges on mountain/valley sides. Deterministic global placement keeps at least 70 blocks between these woody outliers. The local transition is warped; highest dry terrain above Y420 remains barren.

## Acceptance evidence

The full verification command is `.\gradlew.bat build runGameTest runClientGameTest --offline`. Log: `build/alpha3-final-acceptance.log`. All engine, actual server and client checks passed. The geometry follow-ups also passed `.\gradlew.bat build -x engineTest runGameTest runClientGameTest --offline` (final log: `build/alpha3-giant-final-acceptance.log`). The complete three-seed engine acceptance is retained because only pine crown/trunk geometry changed afterward; terrain, ecology, water and high-country candidate placement are unchanged. All 13 final Minecraft views were inspected after the last rebuild.

Three seeds were surveyed over 16,384 × 16,384 blocks, plus focused areas within each seed. This is sampling, not proof of every possible location.

| Seed | Substantial valley cross-sections | Widest measured gentle floor | Minimum high shrub/pine separation |
| --- | ---: | ---: | ---: |
| 8675309 | 17 | 784 blocks | 70.71 blocks |
| -271828 | 27 | 1,328 blocks | 72.18 blocks |
| 314159265 | 25 | 656 blocks | 70.77 blocks |

Valley cross-sections require at least 320 blocks of gentle floor, at most 24 blocks of floor elevation variation, and mountain shoulders at least 100 blocks above the floor on both sides within 1,024 blocks. These are cross-sections, not counts of independent valleys.

Lower forest canopy averages about 0.72–0.73 versus about 0.25 in higher mountain forests. Lower forest conifer share is about 17%, higher forest share nearly 100%. The largest sampled one-block ecological boundary density jump is about 0.014, down from 0.28–0.34. High country is about 91–93% exposed rock in the sampled altitude range, retaining soil pockets; sampled highest dry terrain has no soil or canopy.

The original seed's comparable terrain/water atlas took 30.09 seconds versus 26.61 seconds before this pass. This indicative run is not a dedicated performance benchmark. The complete suite now does much more multi-seed work, including basin inventories and actual Minecraft block placement.

## Exploration examples

Use spectator mode for aerial teleports. Seed 8675309: a broad valley around (-6792, 3584), tarn around (-8057, 3655), mixed forest around (-8192, -8192), and dominant summit around (6144, -6144). Seed -271828: valley around (448, -2560), high tarn around (-7699, -5967). Seed 314159265: valley around (-1032, -6656), rocky alpine tarn around (-7362, 6264).

Final Minecraft images are saved under `docs/screenshots/alpha3/`; older alpha.2 images are preserved separately. Render distance 16 shows local geography; the largest valleys extend beyond those local views.

![Mixed forest and repaired giant pines, seed -271828](screenshots/alpha3/granite--271828-mixed-forest.png)

![Sparse little pine on a rocky high-country ledge, seed 8675309](screenshots/alpha3/granite-8675309-high-country-growth.png)

![Irregular alpine tarn, seed 314159265](screenshots/alpha3/granite-314159265-alpine-tarn.png)

## Delivery and practical limits

Playable JAR: `dist/backcountry-0.1.0-alpha.3.jar`, also in the parent project's `Versions/`. Alpha.2 is preserved. Use Minecraft 26.2, Fabric Loader 0.19.3+ and Fabric API 0.154.0+26.2, then create a new world with **Backcountry: Granite Highlands**.

Water remains the existing deterministic bounded headwater model. Streams follow downhill terrain and feed contained basins; many tarns are closed below their spill saddles. Individual lake outlets and unlimited continental river accumulation are not newly simulated. No player saves were opened or modified; source remains uncommitted in the existing checkout. Future province ecology may need different response curves, while bundled canopy/profile settings remain shared inputs.

The independent read-only review found the short-pine crown interaction, reproduced and fixed with actual block tests. Subsequent user-requested tip/branch repairs, wall weathering and scarce ledge growth were covered by focused regressions and full acceptance. Integration decisions, their tradeoffs and review dispositions are recorded in `superpowers/plans/2026-10-01-final-granite-ledger.md`.

## Detailed engine readings

```text
seed=8675309 substantial valley cross-sections=17 max gentle floor width=784 examples=[5992,-1536 width=336 floor=106..113, -6792,3584 width=784 floor=132..145, -6528,4608 width=352 floor=141..147, -7872,5120 width=384 floor=139..146, -4784,5120 width=704 floor=137..147, 3480,5120 width=368 floor=132..137]
seed=-271828 substantial valley cross-sections=27 max gentle floor width=1328 examples=[-1624,-5632 width=432 floor=137..144, 5392,-5632 width=576 floor=144..149, -1688,-5120 width=464 floor=142..150, -3128,-3072 width=400 floor=138..147, 448,-2560 width=736 floor=145..152, 5280,-2560 width=384 floor=149..165]
seed=314159265 substantial valley cross-sections=25 max gentle floor width=656 examples=[-840,-7168 width=464 floor=120..126, -312,-7168 width=560 floor=119..128, 1840,-7168 width=448 floor=111..116, 5024,-7168 width=416 floor=143..149, -1032,-6656 width=496 floor=121..129, 6216,-6656 width=336 floor=144..152]
seed=8675309 low/upper canopy=0.7290092566970894/0.2496500081684954 conifer=0.1712752380550915/0.9998461984350401 summit trees/soil=0/0 (12) alpine rock=341/376 gentle valley samples=3439 boundary jump=0.011445806026915806 (50)
seed=8675309 small alpine tarns=153 major lakes=457 examples=[-8419,2490 Y=398 size=39x53 area=1190, -8366,2531 Y=395 size=49x61 area=1571, -7784,2788 Y=333 size=53x44 area=1748, -7876,3227 Y=401 size=59x57 area=1192, -8211,3359 Y=391 size=37x46 area=896, -7879,3483 Y=370 size=12x13 area=108, -8229,3727 Y=345 size=53x61 area=1203, -8057,3655 Y=313 size=47x56 area=1951, -6007,4736 Y=405 size=32x24 area=516, -5788,212 Y=281 size=38x28 area=629, -5613,312 Y=290 size=36x54 area=1274, -5298,3521 Y=327 size=56x46 area=1497]
seed=-271828 low/upper canopy=0.7244985917923975/0.25034271966563176 conifer=0.17102069267415093/0.999843614688479 summit trees/soil=0/0 (100) alpine rock=530/585 gentle valley samples=3426 boundary jump=0.010007168587155224 (50)
seed=-271828 small alpine tarns=290 major lakes=434 examples=[-7699,-5967 Y=427 size=55x40 area=933, -7921,-5778 Y=286 size=75x79 area=2277, -8387,7550 Y=326 size=71x46 area=1911, -7785,7630 Y=286 size=43x34 area=817, -8187,7895 Y=325 size=66x58 area=1819, -7700,7678 Y=289 size=23x24 area=299, -8325,8159 Y=340 size=28x23 area=351, -8296,8139 Y=339 size=57x60 area=1574, -8180,8162 Y=339 size=32x37 area=817, -7916,8032 Y=329 size=36x23 area=425, -7719,8023 Y=322 size=48x53 area=1531, -7949,8403 Y=362 size=42x35 area=673]
seed=314159265 low/upper canopy=0.7253365874822907/0.2500970525611847 conifer=0.17304919847607952/0.9998532952675172 summit trees/soil=0/0 (94) alpine rock=431/465 gentle valley samples=3691 boundary jump=0.013454490717604656 (66)
seed=314159265 small alpine tarns=274 major lakes=393 examples=[-7474,5883 Y=333 size=40x44 area=827, -7514,6257 Y=336 size=43x62 area=1891, -7454,6427 Y=399 size=38x46 area=1299, -7354,5762 Y=329 size=60x59 area=1709, -7226,5705 Y=328 size=23x27 area=403, -7402,6075 Y=358 size=26x21 area=300, -7362,6264 Y=387 size=69x83 area=2098, -7265,6747 Y=285 size=46x80 area=1372, -7246,6844 Y=284 size=33x87 area=1552, -6932,-6694 Y=287 size=32x32 area=711, -7187,5737 Y=337 size=41x46 area=968, -6977,6697 Y=425 size=44x88 area=2147]
High-country plants: seed=8675309 pines=99 shrubs=213 rock ledges=291 minimum spacing=70.71067811865476
High-country plants: seed=-271828 pines=126 shrubs=323 rock ledges=406 minimum spacing=72.18032973047436
High-country plants: seed=314159265 pines=140 shrubs=289 rock ledges=392 minimum spacing=70.77428911688199
```

Final release: 330,756 bytes. SHA-256: `787BB4E05B186A50829B4ABACCA242F3CF68F30DB9B57DF98CF2AA8B63048451`. The `dist/` and `Versions/` copies match; alpha.2 is unchanged.
