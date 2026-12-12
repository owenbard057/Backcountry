package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.integration.WildsHorizonSampler;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.Locale;
import net.minecraft.world.level.block.Blocks;

/** Checks and times the first-pass terrain sampler without either optional mod on the classpath. */
final class WildsHorizonChecks {
    private static final long SEED = 7223206741742457576L;
    private static final int TILE_SIDE = 32;

    static void run() {
        var mountains = world("all");
        var alpine = WildsHorizonSampler.sample(mountains, 3610, -5706);
        if (alpine.groundY() != 581 || alpine.liquidY() > alpine.groundY())
            throw new AssertionError("The San Valentín foothill must keep its height and stay dry: " + alpine);

        var coast = world("tropical_archipelago");
        boolean foundOcean = false;
        for (int x = -2048; x <= 2048 && !foundOcean; x += 256) {
            for (int z = -2048; z <= 2048 && !foundOcean; z += 256) {
                if (coast.terrain.oceanPlaneAt(x, z) != 64) continue;
                var ocean = WildsHorizonSampler.sample(coast, x, z);
                if (ocean.groundY() >= 64 || ocean.liquidY() != 64
                    || ocean.surface() == Blocks.AIR.defaultBlockState())
                    throw new AssertionError("A wilds ocean column must retain solid seabed and water at Y64");
                foundOcean = true;
            }
        }
        if (!foundOcean) throw new AssertionError("No ocean witness in the tropical fixture");

        for (int[] center : new int[][]{{3610, -5706}, {-5379, 5974}}) {
            var exactWorld = world("all");
            var previewWorld = world("all");
            long checksum = 0;
            long start = System.nanoTime();
            for (int x = 0; x < TILE_SIDE; x++) for (int z = 0; z < TILE_SIDE; z++)
                checksum += exactWorld.surface.sampleAt(center[0] + 64*x, center[1] + 64*z).water().bedY();
            long exact = System.nanoTime() - start;
            start = System.nanoTime();
            for (int x = 0; x < TILE_SIDE; x++) for (int z = 0; z < TILE_SIDE; z++)
                checksum += WildsHorizonSampler.sample(previewWorld, center[0] + 64*x, center[1] + 64*z).groundY();
            long preview = System.nanoTime() - start;
            System.out.printf(Locale.ROOT, "HORIZON %d,%d columns=%d exactSurface=%.2fs preview=%.2fs ratio=%.2fx checksum=%d%n",
                center[0], center[1], TILE_SIDE * TILE_SIDE, exact / 1e9, preview / 1e9, (double) exact / preview, checksum);
        }
        System.out.println("Horizon terrain checks passed");
    }

    private static WorldgenContext world(String mode) {
        return new WorldgenContext(SEED, mode, null, 10, 14, 23);
    }
}
