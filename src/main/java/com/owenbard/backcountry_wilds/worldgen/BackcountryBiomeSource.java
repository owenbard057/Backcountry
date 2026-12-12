package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.datafixers.util.Pair;
import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.*;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

public final class BackcountryBiomeSource extends BiomeSource {
    public static final MapCodec<BackcountryBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i ->
        i.group(RegistryOps.<Biome, BackcountryBiomeSource>retrieveGetter(Registries.BIOME)).apply(i, BackcountryBiomeSource::new));
    private static final List<String> NAMES = List.of("montane_forest", "montane_forest", "subalpine", "subalpine", "alpine", "river",
        "desert_scrub","canyon_floor","plateau_woodland","red_badlands","red_river","northern_mixed_forest","northern_conifer_forest","northern_rocky_uplands","northern_wetland","northern_lake","red_transition_0","red_transition_1","red_transition_2","red_transition_3","red_transition_4","red_transition_5","montane_forest","subalpine","alpine","mountain_lake","tropical_ocean","tropical_reef","tropical_beach","tropical_jungle","tropical_volcano","tropical_coast","green_meadow","dry_plains","meadow_river","montane_forest","subalpine","alpine","mountain_lake","ancient_forest","ancient_coast","ancient_ocean","ancient_river","temperate_ocean","cold_ocean");
    private final List<Holder<Biome>> biomes;
    private final Set<Holder<Biome>> mountainBiomes;
    private static final List<String> UPLAND_BIOMES=List.of("high_plateau_woods","high_plateau_meadow","appalachian_forest","appalachian_cove");
    private final List<Holder<Biome>> uplands;
    private volatile WorldgenContext world;
    private com.owenbard.backcountry_wilds.core.noise.GradientNoise ecotone;
    private BoundedCache<Holder<Biome>> surfaceBiomes = new BoundedCache<>(1024);
    private BoundedCache<Holder<Biome>> deepBiomes = new BoundedCache<>(1024);
    public BackcountryBiomeSource(HolderGetter<Biome> registry) {
        this(registry,false,false);
    }
    BackcountryBiomeSource(HolderGetter<Biome> registry,boolean hasHighPlateau,boolean hasAppalachians) {
        biomes = NAMES.stream().map(n -> (Holder<Biome>)registry.getOrThrow(ResourceKey.create(Registries.BIOME, Backcountry.id(n)))).toList();
        mountainBiomes = Set.copyOf(biomes.subList(22, 26));
        uplands = UPLAND_BIOMES.stream().map(n -> (Holder<Biome>)registry.getOrThrow(ResourceKey.create(Registries.BIOME, Backcountry.id(n)))).toList();
        possibleUplands=java.util.stream.IntStream.range(0,uplands.size())
            .filter(i->i<2?hasHighPlateau:hasAppalachians).mapToObj(uplands::get).toList();
        SNOWY_NAMES.forEach((from,to)->snowy.put(registry.getOrThrow(ResourceKey.create(Registries.BIOME,Backcountry.id(from))),
            registry.getOrThrow(ResourceKey.create(Registries.BIOME,Backcountry.id(to)))));
    }
    private final List<Holder<Biome>> possibleUplands;
    /** Layout 11: each temperate biome and its version in snowy country. */
    private static final java.util.Map<String,String> SNOWY_NAMES=java.util.Map.ofEntries(
        java.util.Map.entry("montane_forest","snowy_montane_forest"),java.util.Map.entry("subalpine","snowy_subalpine"),
        java.util.Map.entry("mountain_lake","frozen_lake"),java.util.Map.entry("northern_lake","frozen_lake"),
        java.util.Map.entry("northern_mixed_forest","snowy_northern_forest"),java.util.Map.entry("northern_conifer_forest","snowy_northern_forest"),
        java.util.Map.entry("northern_rocky_uplands","snowy_northern_forest"),java.util.Map.entry("northern_wetland","snowy_northern_forest"),
        java.util.Map.entry("green_meadow","snowy_plains"),java.util.Map.entry("dry_plains","snowy_plains"),
        java.util.Map.entry("cold_ocean","frozen_ocean"),
        java.util.Map.entry("river","frozen_river"),java.util.Map.entry("meadow_river","frozen_river"),java.util.Map.entry("ancient_river","frozen_river"),
        java.util.Map.entry("ancient_forest","snowy_ancient_forest"),java.util.Map.entry("ancient_coast","snowy_ancient_forest"),
        java.util.Map.entry("appalachian_forest","snowy_appalachian_forest"),java.util.Map.entry("appalachian_cove","snowy_appalachian_forest"),
        java.util.Map.entry("high_plateau_woods","snowy_high_plateau"),java.util.Map.entry("high_plateau_meadow","snowy_high_plateau"));
    private final java.util.Map<Holder<Biome>,Holder<Biome>> snowy=new java.util.HashMap<>();
    public void bind(WorldgenContext context) {
        ecotone=new com.owenbard.backcountry_wilds.core.noise.GradientNoise(context.seed^0x45434f544f4e45L);
        surfaceBiomes=new BoundedCache<>(1024);
        deepBiomes=new BoundedCache<>(1024);
        world=context;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.concat(Stream.concat(biomes.stream(),possibleUplands.stream()),snowy.values().stream()).distinct(); }
    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        WorldgenContext context = world;
        if (context == null) return biomes.getFirst(); // Registry/UI inspection, before a world seed exists.
        boolean deep=!mergedSurfaceBiomes(context)&&y<QuartPos.fromBlock(48);
        if(deep||context.terrainRevision<18)
            return (deep?deepBiomes:surfaceBiomes).get(x,z,key->snowyVersion(context,x,z,sampleBiome(context,QuartPos.toBlock(x),QuartPos.toBlock(z),deep)));
        return surfaceBiomes.get(x,z,key->snowyVersion(context,x,z,ditheredBiome(context,x,z)));
    }
    /** Layout 11: the snowy version of a biome in snowy country, with a dithered edge like the other biome borders. */
    private Holder<Biome> snowyVersion(WorldgenContext context,int qx,int qz,Holder<Biome> biome) {
        if(context.layoutRevision<11)return biome;
        var cold=snowy.get(biome);if(cold==null)return biome;
        int bx=QuartPos.toBlock(qx),bz=QuartPos.toBlock(qz);
        return context.provinces.snowinessAt(bx,bz)+ecotone.sample(bx/37.0-4.1,bz/37.0+9.3)*.012>0?cold:biome;
    }

    /**
     * The merged preset has regional biomes. Search at the actual surface so a
     * legacy underground assignment cannot return a destination under the sea.
     */
    @Override public Pair<BlockPos, Holder<Biome>> findClosestBiome3d(BlockPos origin, int radius,
            int horizontalStep, int verticalStep, Predicate<Holder<Biome>> predicate,
            Climate.Sampler sampler, LevelReader level) {
        var context = world;
        if (context == null || context.layoutRevision < 9)
            return super.findClosestBiome3d(origin, radius, horizontalStep, verticalStep, predicate, sampler, level);

        var targets = possibleBiomes().stream().filter(predicate).toList();
        if (targets.isEmpty()) return null;
        boolean mountainsOnly = mountainBiomes.containsAll(targets);
        boolean alpineOnly = targets.size() == 1 && targets.contains(biomes.get(24));
        // Layout 11: snowy biomes exist only in snowy country, which is cheap to test.
        boolean snowyOnly = context.layoutRevision >= 11 && snowy.values().containsAll(targets);
        // Mountain land biomes follow the treeline band at each column, which is far cheaper to
        // test than the full surface biome. Skip columns whose band cannot match any target.
        var landBands = new java.util.HashSet<Integer>();
        if (mountainsOnly && mergedSurfaceBiomes(context) && !targets.contains(biomes.get(25)))
            for (int band = 22; band <= 24; band++) if (targets.contains(biomes.get(band))) landBands.add(band);
        var biomeAtBlock = new BiomeManager((x, y, z) -> getNoiseBiome(x, y, z, sampler),
            BiomeManager.obfuscateSeed(context.seed));
        var mountainLake = biomes.get(25);
        // Only scan where a province that can hold the biome has any influence.
        // Sampling the full surface at every 32-block step took minutes for rare biomes.
        var needed = neededStyles(targets);
        for (var offset : BlockPos.spiralAround(BlockPos.ZERO, radius / horizontalStep, Direction.EAST, Direction.SOUTH)) {
            int x = origin.getX() + offset.getX() * horizontalStep;
            int z = origin.getZ() + offset.getZ() * horizontalStep;
            if (snowyOnly && context.provinces.snowinessAt(x, z) < -.02) continue;
            if (needed != null && !anyInfluence(context, needed, x, z)) continue;
            if (mountainsOnly && !context.surface.divideAt(x, z)) continue;
            if (alpineOnly && mountainLandBiome(context, x, z, context.terrain.elevationAt(x, z)) != 24) continue;
            if (!landBands.isEmpty() && !landBands.contains(mountainLandBiome(context, x, z, context.terrain.elevationAt(x, z)))) continue;
            var sampled = getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z), sampler);
            if (!targets.contains(sampled)) continue;

            var water = context.hydrology.columnAt(x, z);
            var pos = new BlockPos(x, Math.clamp(Math.max(water.bedY(), water.waterY()) + 1,
                level.getMinY() + 1, level.getMaxY()), z);
            var biome = biomeAtBlock.getBiome(pos);
            if (!targets.contains(biome)) continue;
            if (water(biome) != (water.wet() || water.type() == WaterFeatureType.OCEAN)) continue;
            if (mountainBiomes.contains(biome)) {
                if (!context.surface.divideAt(x, z) || water.type() == WaterFeatureType.OCEAN) continue;
                var expected = water.wet() ? mountainLake : biomes.get(mountainLandBiome(context, x, z, water.bedY()));
                if (!biome.equals(expected)) continue;
            }
            return Pair.of(pos, biome);
        }
        return null;
    }

    /**
     * The game places strongholds by running 128 of these searches (radius 112, every 4 blocks)
     * on the worker pool each time a world loads, out to 24,000 blocks away. Every sample was a
     * full surface biome (rivers included), so the searches held all workers for many minutes and
     * chunk loading queued behind them. When every wanted biome belongs to particular provinces,
     * the scan instead tests province cover every 16 blocks (the same square, order and random
     * draws as the game's loop) and computes one real biome, at the cell it picks.
     */
    @Override public Pair<BlockPos, Holder<Biome>> findBiomeHorizontal(int x, int y, int z, int radius, int interval,
            Predicate<Holder<Biome>> allowed, net.minecraft.util.RandomSource random, boolean findClosest, Climate.Sampler sampler) {
        var context = world;
        if (context == null || !mergedSurfaceBiomes(context))
            return super.findBiomeHorizontal(x, y, z, radius, interval, allowed, random, findClosest, sampler);
        var filter = SearchFilter.of(possibleBiomes().stream().filter(allowed).toList());
        if (filter == null) return super.findBiomeHorizontal(x, y, z, radius, interval, allowed, random, findClosest, sampler);
        if (filter.impossible()) return null;
        int qx = QuartPos.fromBlock(x), qz = QuartPos.fromBlock(z), qr = QuartPos.fromBlock(radius), qy = QuartPos.fromBlock(y);
        int step = Math.max(interval, 1) * COARSE_SEARCH;
        int bestX = 0, bestZ = 0, matches = 0;
        for (int r = findClosest ? 0 : qr; r <= qr; r += step) {
            for (int dz = -r; dz <= r; dz += step) {
                boolean edgeZ = Math.abs(dz) == r;
                for (int dx = -r; dx <= r; dx += step) {
                    if (findClosest && Math.abs(dx) != r && !edgeZ) continue;
                    int sx = qx + dx, sz = qz + dz;
                    if (!filter.produces(context, QuartPos.toBlock(sx), QuartPos.toBlock(sz))) continue;
                    if (matches == 0 || random.nextInt(matches + 1) == 0) { bestX = sx; bestZ = sz; }
                    matches++;
                    if (findClosest) break;
                }
                if (findClosest && matches > 0) break;
            }
            if (findClosest && matches > 0) break;
        }
        if (matches == 0) return null;
        return Pair.of(new BlockPos(QuartPos.toBlock(bestX), y, QuartPos.toBlock(bestZ)), filter.representative(context, QuartPos.toBlock(bestX), QuartPos.toBlock(bestZ), possibleBiomes().stream().filter(allowed).toList()));
    }
    /** Province cover is tested every 4 cells (16 blocks); it changes over hundreds of blocks. */
    private static final int COARSE_SEARCH = 4;

    /** Which provinces can produce the wanted biomes; null when one of them is not tied to a province. */
    private record SearchFilter(boolean impossible, boolean mountains, boolean northern, boolean plateau, boolean appalachian) {
        static SearchFilter of(List<Holder<Biome>> targets) {
            if (targets.isEmpty()) return new SearchFilter(true, false, false, false, false);
            boolean mountains = false, northern = false, plateau = false, appalachian = false;
            for (var target : targets) {
                var key = target.unwrapKey();
                if (key.isEmpty() || !key.get().identifier().getNamespace().equals(Backcountry.MOD_ID)) return null;
                String name = key.get().identifier().getPath();
                switch (name) {
                    case "montane_forest", "subalpine", "alpine", "mountain_lake", "snowy_montane_forest", "snowy_subalpine" -> mountains = true;
                    case "northern_mixed_forest", "northern_conifer_forest", "northern_rocky_uplands", "northern_wetland", "northern_lake", "snowy_northern_forest" -> northern = true;
                    case "high_plateau_woods", "high_plateau_meadow", "snowy_high_plateau" -> plateau = true;
                    case "appalachian_forest", "appalachian_cove", "snowy_appalachian_forest" -> appalachian = true;
                    default -> { return null; }
                }
            }
            return new SearchFilter(false, mountains, northern, plateau, appalachian);
        }
        /**
         * A wanted biome of the province family found at this column. A full surface biome at a
         * cold spot 20,000 blocks out costs seconds (its whole river network), and the game only
         * uses the position.
         */
        Holder<Biome> representative(WorldgenContext context, int x, int z, List<Holder<Biome>> targets) {
            for (var target : targets) {
                String name = target.unwrapKey().orElseThrow().identifier().getPath();
                boolean family = switch (name) {
                    case "montane_forest", "subalpine", "alpine", "mountain_lake", "snowy_montane_forest", "snowy_subalpine" -> mountains
                        && (context.vegetation.ecology().influenceAt(x, z, TerrainStyle.NORTHERN_DIVIDE) >= .5
                        || context.vegetation.ecology().influenceAt(x, z, TerrainStyle.CASCADE_MOUNTAINS) >= .5);
                    case "high_plateau_woods", "high_plateau_meadow", "snowy_high_plateau" -> plateau && context.provinces.influenceAt(x, z, TerrainStyle.HIGH_PLATEAU) >= .5;
                    case "appalachian_forest", "appalachian_cove", "snowy_appalachian_forest" -> appalachian && context.provinces.influenceAt(x, z, TerrainStyle.APPALACHIAN_HIGHLANDS) >= .5;
                    default -> northern && context.surface.northernInfluence(x, z) >= .5;
                };
                if (family) return target;
            }
            return targets.getFirst();
        }
        /** Whether this column lies mostly inside a province that grows the wanted biomes. */
        boolean produces(WorldgenContext context, int x, int z) {
            if (mountains && (context.vegetation.ecology().influenceAt(x, z, TerrainStyle.NORTHERN_DIVIDE) >= .5
                || context.vegetation.ecology().influenceAt(x, z, TerrainStyle.CASCADE_MOUNTAINS) >= .5)) return true;
            if (northern && context.surface.northernInfluence(x, z) >= .5) return true;
            if (plateau && context.provinces.influenceAt(x, z, TerrainStyle.HIGH_PLATEAU) >= .5) return true;
            return appalachian && context.provinces.influenceAt(x, z, TerrainStyle.APPALACHIAN_HIGHLANDS) >= .5;
        }
    }

    /** Province styles that can produce every target, or null when one of them can appear anywhere. */
    private java.util.EnumSet<TerrainStyle> neededStyles(List<Holder<Biome>> targets) {
        var styles = java.util.EnumSet.noneOf(TerrainStyle.class);
        for (var target : targets) {
            int upland = uplands.indexOf(target);
            if (upland >= 0) { styles.add(upland < 2 ? TerrainStyle.HIGH_PLATEAU : TerrainStyle.APPALACHIAN_HIGHLANDS); continue; }
            int i = biomes.indexOf(target);
            if (i <= 4 || i >= 22 && i <= 25 || i >= 35 && i <= 38) {
                styles.add(TerrainStyle.NORTHERN_DIVIDE); styles.add(TerrainStyle.CASCADE_MOUNTAINS); styles.add(TerrainStyle.GRANITE_MOUNTAINS);
            } else if (i >= 6 && i <= 10 || i >= 16 && i <= 21) styles.add(TerrainStyle.SANDSTONE_PLATEAUS);
            else if (i >= 11 && i <= 15) styles.add(TerrainStyle.NORTHERN_FOREST);
            else if (i >= 26 && i <= 31) styles.add(TerrainStyle.TROPICAL_ARCHIPELAGO);
            else if (i >= 39 && i <= 42) styles.add(TerrainStyle.ANCIENT_RAINFOREST);
            else return null;
        }
        return styles;
    }
    private static boolean anyInfluence(WorldgenContext context, java.util.EnumSet<TerrainStyle> styles, int x, int z) {
        for (var influence : context.provinces.weightedInfluencesAt(x, z))
            if (styles.contains(influence.province().terrain().style())) return true;
        return false;
    }

    private static boolean mergedSurfaceBiomes(WorldgenContext context) {
        return context.layoutRevision >= 9 && context.terrainRevision >= 20
            && context.environmentRevision >= WorldgenRevisions.MERGED_SURFACE_BIOMES;
    }
    private static final int DITHER=44;
    /**
     * Terrain 18: every land biome edge is dithered over about 90 blocks. Each 4x4 cell takes
     * the biome of a point up to 44 blocks away, so the share of each side changes gradually
     * across the edge and the game's biome blend turns that mix into a long, even colour fade.
     * Water biomes keep their exact outline.
     */
    private Holder<Biome> ditheredBiome(WorldgenContext context,int qx,int qz) {
        int bx=QuartPos.toBlock(qx),bz=QuartPos.toBlock(qz);
        var own=sampleBiome(context,bx,bz,false);
        if(water(own))return own;
        long h=com.owenbard.backcountry_wilds.core.noise.Hash64.mix(context.seed^qx*0x9E3779B97F4A7C15L^qz*0xC2B2AE3D27D4EB4FL^0x424c454e44L);
        double angle=(h>>>11)*0x1.0p-53*Math.PI*2,radius=Math.sqrt((Hash(h)>>>11)*0x1.0p-53)*DITHER;
        int ox=bx+(int)Math.round(Math.cos(angle)*radius),oz=bz+(int)Math.round(Math.sin(angle)*radius);
        var other=sampleBiome(context,ox,oz,false);
        if (mergedSurfaceBiomes(context) && mountainBiomes.contains(other) && !mountainBiomes.contains(own))
            return own;
        return water(other)?own:other;
    }
    private static long Hash(long h){return com.owenbard.backcountry_wilds.core.noise.Hash64.mix(h+0x632BE59BD9B4E019L);}
    private boolean water(Holder<Biome> biome) {
        if(biome.is(ResourceKey.create(Registries.BIOME,Backcountry.id("frozen_lake")))||biome.is(ResourceKey.create(Registries.BIOME,Backcountry.id("frozen_river")))||biome.is(ResourceKey.create(Registries.BIOME,Backcountry.id("frozen_ocean"))))return true;
        int i=biomes.indexOf(biome);
        return i==5||i==10||i==15||i==25||i==26||i==27||i==34||i==38||i==41||i==42||i==43||i==44||uplands.indexOf(biome)==3;
    }
    private Holder<Biome> sampleBiome(WorldgenContext context,int tropicalX,int tropicalZ,boolean deep) {
        boolean merged = mergedSurfaceBiomes(context);
        if (merged && context.terrain.oceanPlaneAt(tropicalX, tropicalZ) >= 0) {
            double tropical = context.terrain.tropicalInfluenceAt(tropicalX, tropicalZ);
            if (tropical >= context.surface.rainforestInfluence(tropicalX, tropicalZ))
                return biomes.get(tropicalBiome(context, tropicalX, tropicalZ, tropical));
            // Terrain 29: the temperate and cold seas.
            var sea=context.terrain.seaAt(tropicalX,tropicalZ);
            if(sea.sea())return biomes.get(sea.cold()?44:43);
            return biomes.get(41);
        }
        if(context.surface.uplandAt(tropicalX,tropicalZ,TerrainStyle.HIGH_PLATEAU))
            return uplands.get(deep||context.vegetation.sampleAt(tropicalX,tropicalZ).canopyDensity()>.22?0:1);
        if(context.surface.uplandAt(tropicalX,tropicalZ,TerrainStyle.APPALACHIAN_HIGHLANDS))
            return uplands.get(!deep&&context.hydrology.columnAt(tropicalX,tropicalZ).wet()?3:2);
        if(context.surface.rainforestAt(tropicalX,tropicalZ)){
            if(deep)return biomes.get(39);
            var water=context.hydrology.columnAt(tropicalX,tropicalZ);var coast=context.terrain.rainforest().coastAt(tropicalX,tropicalZ);
            return biomes.get(water.wet()?(water.waterY()==64?41:42):Math.abs(coast.distance())<180||coast.beach()>.25?40:39);
        }
        double cascade=context.vegetation.ecology().influenceAt(tropicalX,tropicalZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);
        if(cascade>0&&context.surface.cascadeAt(tropicalX,tropicalZ)){
            if(!deep&&context.hydrology.columnAt(tropicalX,tropicalZ).wet())return biomes.get(38);
            double height=context.terrain.elevationAt(tropicalX,tropicalZ),limit=context.vegetation.alpineEcology().upperLimitAt(tropicalX,tropicalZ);
            return biomes.get(height>=limit?37:height>limit-75?36:35);
        }
        double plains=context.provinces.influenceAt(tropicalX,tropicalZ,com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS);
        if(plains>0&&context.surface.ecotoneThreshold(tropicalX,tropicalZ,ecotone.sample(tropicalX/115.0+5,tropicalZ/115.0-8),.48)<plains) {
            if(!deep&&context.hydrology.columnAt(tropicalX,tropicalZ).wet())return biomes.get(34);
            return biomes.get(context.climate.sampleAt(tropicalX,tropicalZ).moisture()+ecotone.sample(tropicalX/450.0,tropicalZ/450.0)*.16>.58?32:33);
        }
        double tropical=context.terrain.tropicalInfluenceAt(tropicalX,tropicalZ);
        if(tropical>0&&context.surface.tropicalAt(tropicalX,tropicalZ))return biomes.get(tropicalBiome(context,tropicalX,tropicalZ,tropical));
        // Underground biome/stronghold searches need the regional land biome,
        // not an expensive surface river trace at every distant candidate.
        // Keep legacy worlds' original classification exactly reproducible.
        int bx=tropicalX,bz=tropicalZ;
        if(context.environmentRevision>=1&&deep) {
            int height=context.terrain.elevationAt(bx,bz);
            if(context.surface.divideAt(bx,bz))return biomes.get(divideLandBiome(height));
            if(context.surface.northernAt(bx,bz))return biomes.get(context.vegetation.northernConiferShare(bx,bz)>.65?12:11);
            if(context.surface.sandstoneAt(bx,bz)) {
                var f=context.terrain.redCanyon().sampleAt(bx,bz);
                return biomes.get(f.hoodoo()>.3||f.badlands()>.5?9:f.woodland()>.4?8:6);
            }
            var band=context.climate.sampleAt(bx,bz).band().name();
            return biomes.get(band.equals("ALPINE")?4:band.equals("SUBALPINE")?3:height<138?0:height<221?1:2);
        }
            if(context.surface.divideAt(bx,bz)) {
                var column = context.hydrology.columnAt(bx, bz);
                if(column.wet())return biomes.get(25);
                if (merged) return biomes.get(mountainLandBiome(context, bx, bz, column.bedY()));
                // Locate searches at the player's Y. Bare valley cliffs and
                // forest clearings must not masquerade as high alpine terrain.
                if(context.environmentRevision>=1)return biomes.get(divideLandBiome(context.terrain.elevationAt(bx,bz)));
                double canopy=context.vegetation.sampleAt(bx,bz).canopyDensity();
                return biomes.get(canopy>.25?22:canopy>.005?23:24);
            }
            if(context.surface.northernAt(bx,bz)) {
                var water=context.hydrology.columnAt(bx,bz);var land=context.terrain.northern().sampleAt(bx,bz);
                if(water.wet())return biomes.get(15);
                if(water.bankMoisture()>.25&&context.terrain.slopeAt(bx,bz)<.14)return biomes.get(14);
                if(context.surface.sampleAt(bx,bz).soilDepth()==0)return biomes.get(13);
                return biomes.get(context.vegetation.northernConiferShare(bx,bz)>.65?12:11);
            }
            double red=context.surface.redInfluence(bx,bz);
            if(red>.04&&red<.96&&!context.hydrology.columnAt(bx,bz).wet()) {
                double jitter=ecotone.sample(bx/65.0+3.1,bz/65.0-8.4)*.12;
                int band=Math.clamp((int)Math.floor((red+jitter)*6),0,5);return biomes.get(16+band);
            }
            if(context.surface.sandstoneAt(bx,bz)) {
                var water=context.hydrology.columnAt(bx,bz);
                if(water.wet())return biomes.get(10);
                if(water.bankMoisture()>.2)return biomes.get(7);
                var f=context.terrain.redCanyon().sampleAt(bx,bz);
                if(f.hoodoo()>.3||f.badlands()>.5)return biomes.get(9);
                if(context.vegetation.sampleAt(bx,bz).canopyDensity()>.20)return biomes.get(8);
                return biomes.get(6);
            }
            if (context.hydrology.columnAt(bx, bz).wet()) return biomes.get(5);
            if (merged) return biomes.get(context.climate.sampleAt(bx, bz).moisture() > .58 ? 32 : 33);
            return biomes.get(context.vegetation.sampleAt(bx, bz).zone().ordinal());
    }
    private static int tropicalBiome(WorldgenContext w,int x,int z,double influence) {
        int h=w.terrain.elevationAt(x,z);var g=w.terrain.tropical().geographyAt(x,z);
        if(h<64)return h>=43&&h<=60&&g.reef()>.20?27:26;
        if(g.crater()>.02||g.volcanic()>.30&&h>g.peak()*.63)return 30;
        if(h<74&&w.terrain.slopeAt(x,z)<.55)return 28;
        return influence<.85?31:29;
    }
    private static int divideLandBiome(int height) {return height<285?22:height<365?23:24;}

    private static int mountainLandBiome(WorldgenContext context, int x, int z, int height) {
        if (!mergedSurfaceBiomes(context)) return divideLandBiome(height);
        double treeline = context.vegetation.alpineEcology().upperLimitAt(x, z);
        return height >= treeline ? 24 : height >= treeline - 75 ? 23 : 22;
    }
}
