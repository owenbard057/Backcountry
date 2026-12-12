package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import java.lang.reflect.*;
import java.util.*;

/** Real base-column queries over controlled delegated air/water, without generating chunks. */
public final class DeepOceanBaseColumnChecks {
    private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 640);
    private static final TerrainLandform SHORE = new TerrainLandform() {
        public Sample sampleAt(int x, int z) { return new Sample(x < 0 ? 20 : 80, .1, 0, 0, 0); }
        public double minimumHeight(int seaLevel) { return 8; }
        public int waterPlaneAt(int x, int z) { return 72; }
    };
    private record Fixture(WorldgenContext world, BackcountryChunkGenerator generator,
                           NoiseBasedChunkGenerator delegate, RandomState noise) {}
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); ProvinceRegistry.bootstrap(); run();
    }
    public static void run() throws Exception {
        List<String> failures = new ArrayList<>(); int sealed = 0, delegated = 0;
        for (BlockState hole : List.of(Blocks.AIR.defaultBlockState(), Blocks.WATER.defaultBlockState())) {
            // Previous environments keep their exact below-48 query behavior.
            for (int environment : new int[]{0, 1}) {
                var fixture = fixture(environment, hole);
                var query = fixture.generator.getBaseColumn(0, -17, HEIGHT, fixture.noise);
                for (int y = 19; y < 48; y++) {
                    check(query.getBlock(y).equals(hole), "Legacy environment " + environment + " changed delegated column at Y=" + y);
                    delegated++;
                }
            }
            var fixture = fixture(2, hole);
            for (int z : new int[]{-17, 33}) {
                var world = fixture.world;
                check(world.hydrology.columnAt(-1, z).waterY() == 72 && !world.hydrology.columnAt(0, z).wet(), "Stepped ocean/dry shore fixture changed");
                var seal = world.hydrology.dryBankSealAt(0, z);
                check(seal.bottomY() == 19 && seal.topY() == 72, "Incorrect modeled deep bank seal: " + seal);
                check(seal.equals(world.hydrology.dryBankSealAt(0, z)), "Cached bank seal changed");
                check(!world.hydrology.dryBankSealAt(32, z).present(), "Far inland column has an ocean seal");
                var base = fixture.delegate.getBaseColumn(0, z, HEIGHT, fixture.noise);
                var query = fixture.generator.getBaseColumn(0, z, HEIGHT, fixture.noise);
                for (int y = 19; y < 48; y++) {
                    check(base.getBlock(y).equals(hole), "Delegate did not force the intended air/fluid hole at Y=" + y);
                    var actual = query.getBlock(y); sealed++;
                    if (!actual.isSolid() || !actual.getFluidState().isEmpty())
                        failures.add("hole=" + hole + " column=0," + z + " Y=" + y + " query=" + actual + " seal=" + seal);
                }
                // The wall does not replace delegated caves below its bottom, or farther inland.
                for (int y : new int[]{0, 8, 18}) {
                    check(query.getBlock(y).equals(base.getBlock(y)), "Deep cave below the seal was overwritten at Y=" + y);
                    delegated++;
                }
                var farBase = fixture.delegate.getBaseColumn(32, z, HEIGHT, fixture.noise);
                var farQuery = fixture.generator.getBaseColumn(32, z, HEIGHT, fixture.noise);
                for (int y : new int[]{0, 18, 19, 32, 47}) {
                    check(farQuery.getBlock(y).equals(farBase.getBlock(y)), "Far inland cave was overwritten at Y=" + y);
                    delegated++;
                }
            }
        }
        check(failures.isEmpty(), "Deep ocean dry-bank base queries disagree with modeled seals: " + failures.size() + "/" + sealed + "; first=" + (failures.isEmpty() ? "none" : failures.getFirst()));
        System.out.println("PASS deep ocean base columns: sealed=" + sealed + " delegated/legacy=" + delegated + ", air and water holes, negative edges, cached seals");
    }
    private static Fixture fixture(int environment, BlockState hole) throws Exception {
        var world = new WorldgenContext(42, "granite_highlands", null, 2, environment, 0,
            Map.of("backcountry_wilds:granite_highlands", SHORE));
        var dummy = NoiseGeneratorSettings.dummy();
        var settings = new NoiseGeneratorSettings(NoiseSettings.create(-64, 640, 1, 2),
            Blocks.STONE.defaultBlockState(), hole, dummy.noiseRouter(), dummy.surfaceRule(),
            List.of(), 63, true, false, false, false);
        HolderGetter<NormalNoise.NoiseParameters> noises = getter(new NormalNoise.NoiseParameters(-3, 1.0));
        var generator = new BackcountryChunkGenerator(getter(null), noises, Holder.direct(settings),
            "granite_highlands", List.of("granite_highlands"), 2, environment, 0);
        var noise = RandomState.create(settings, noises, 42);
        var delegate = new NoiseBasedChunkGenerator(generator.getBiomeSource(), Holder.direct(settings));
        // Runtime injection controls only the delegated column; getBaseColumn itself is production code.
        var field = BackcountryChunkGenerator.class.getDeclaredField("runtime"); field.setAccessible(true);
        var constructor = field.getType().getDeclaredConstructor(WorldgenContext.class, RandomState.class,
            NoiseBasedChunkGenerator.class, LandscapeDecorator.class); constructor.setAccessible(true);
        field.set(generator, constructor.newInstance(world, noise, delegate, new LandscapeDecorator(world)));
        return new Fixture(world, generator, delegate, noise);
    }
    private static <T> HolderGetter<T> getter(T value) {
        var owner = new HolderOwner<T>() {};
        return new HolderGetter<>() {
            public Optional<Holder.Reference<T>> get(ResourceKey<T> key) {
                var holder = Holder.Reference.createStandAlone(owner, key);
                if (value != null) try {
                    var bind = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
                    bind.setAccessible(true); bind.invoke(holder, value);
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                return Optional.of(holder);
            }
            public Optional<HolderSet.Named<T>> get(TagKey<T> tag) { return Optional.empty(); }
        };
    }
}
