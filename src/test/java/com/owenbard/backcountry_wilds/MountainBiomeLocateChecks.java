package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.worldgen.BackcountryBiomeSource;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Climate;

/** Covers the reported 0.8.0 destinations and surface searches on both saved revisions. */
final class MountainBiomeLocateChecks {
    private static final long SEED = 3333614060131037588L;
    private static final BlockPos OLD_ALPINE_RESULT = new BlockPos(-1328, 30, 1805);
    private static final BlockPos OLD_MONTANE_RESULT = new BlockPos(910, 29, 6808);

    static void run() {
        var sampler = Climate.empty();
        var defaults = new BiomeKeys();
        // The locator only queries the level's build limits. All samples use the bound generator.
        var level = (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[] {LevelReader.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getMinY" -> -64;
                case "getMaxY" -> 1983;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        for (int revision : new int[] {12, WorldgenRevisions.MERGED_SURFACE_BIOMES}) {
            var world = new WorldgenContext(SEED, "all", null, 9, revision, 20);
            var source = new BackcountryBiomeSource(defaults);
            source.bind(world);
            var oldAlpine = sample(source, sampler, OLD_ALPINE_RESULT);
            var oldMontane = sample(source, sampler, OLD_MONTANE_RESULT);
            if (revision == 12) {
                check(oldAlpine.is(Backcountry.id("alpine")) && oldMontane.is(Backcountry.id("montane_forest")),
                    "The saved revision no longer reproduces the original underground biome assignments");
            } else {
                check(!oldAlpine.is(Backcountry.id("alpine")) && !oldMontane.is(Backcountry.id("montane_forest")),
                    "New worlds still assign mountain labels at the reported coordinates");
                // This seed's true alpine terrain is farther away than the vanilla search permits.
                check(source.findClosestBiome3d(OLD_ALPINE_RESULT, 6400, 32, 64,
                    biome -> biome.is(Backcountry.id("alpine")), sampler, level) == null,
                    "Alpine returned a destination even though no alpine terrain is within range");
            }
            checkSurface(source, world, sampler, level, new BlockPos(-3905, 30, 9810), "alpine");
            checkSurface(source, world, sampler, level, OLD_MONTANE_RESULT, "montane_forest");
        }
    }

    private static Holder<Biome> sample(BackcountryBiomeSource source, Climate.Sampler sampler, BlockPos pos) {
        return source.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()),
            QuartPos.fromBlock(pos.getZ()), sampler);
    }

    private static void checkSurface(BackcountryBiomeSource source, WorldgenContext world, Climate.Sampler sampler,
            LevelReader level, BlockPos origin, String name) {
        var id = Backcountry.id(name);
        var result = source.findClosestBiome3d(origin, 6400, 32, 64, biome -> biome.is(id), sampler, level);
        check(result != null, "No nearby surface destination for " + name);
        var pos = result.getFirst();
        var water = world.hydrology.columnAt(pos.getX(), pos.getZ());
        check(!water.wet() && water.type() != WaterFeatureType.OCEAN
                && pos.getY() == water.bedY() + 1 && world.surface.divideAt(pos.getX(), pos.getZ()),
            "Located " + name + " off the dry mountain surface at " + pos);
        if (name.equals("alpine"))
            check(pos.getY() > (world.environmentRevision == 12 ? 365
                : world.vegetation.alpineEcology().upperLimitAt(pos.getX(), pos.getZ())), "Alpine destination below its elevation band");
        var biomes = new BiomeManager((x, y, z) -> source.getNoiseBiome(x, y, z, sampler),
            BiomeManager.obfuscateSeed(world.seed));
        check(biomes.getBiome(pos).is(id), "The reported block does not have biome " + name);
        System.out.printf("BIOME LOCATE environment=%d %s -> %s%n", world.environmentRevision, name, pos.toShortString());
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class BiomeKeys implements HolderGetter<Biome> {
        private final HolderOwner<Biome> owner = new HolderOwner<>() {};
        private final Map<ResourceKey<Biome>, Holder.Reference<Biome>> biomes = new HashMap<>();

        @Override public Optional<Holder.Reference<Biome>> get(ResourceKey<Biome> key) {
            return Optional.of(biomes.computeIfAbsent(key, id -> Holder.Reference.createStandAlone(owner, id)));
        }

        @Override public Optional<HolderSet.Named<Biome>> get(TagKey<Biome> tag) {
            return Optional.empty();
        }
    }
}
