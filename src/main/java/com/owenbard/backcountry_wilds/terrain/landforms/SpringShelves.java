package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import java.util.function.IntBinaryOperator;
import java.util.function.BiPredicate;

/** Grounded midslope benches with a spring, an overflow lip and a contained plunge pool. */
public final class SpringShelves {
    private static final int CELL = 112;
    private static final int SPILL = 18;
    private static final Shelf ABSENT = new Shelf(0, 0, 0, 0, 0, 0);
    private static final int[][] DOWNHILL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public record Sample(double height, double blend, int waterY, boolean falling, double meadow) {
        public static final Sample NONE = new Sample(0, 0, -1, false, 0);
    }

    @FunctionalInterface
    public interface Landform {
        TerrainSample at(int x, int z);
    }

    private record Shelf(int x, int z, int dx, int dz, int plane, int landing) {}

    private final long seed;
    private final GradientNoise texture;
    private final IntBinaryOperator height;
    private final Landform landform;
    private final BiPredicate<Integer,Integer> volcanic;
    private final RegionalCache<Shelf> shelves = new RegionalCache<>(512);

    public SpringShelves(long seed, IntBinaryOperator height, Landform landform, BiPredicate<Integer,Integer> volcanic) {
        this.seed = seed;
        this.height = height;
        this.landform = landform;
        this.volcanic = volcanic;
        texture = new GradientNoise(seed ^ 0x535052494e475348L);
    }

    public Sample sampleAt(int x, int z) {
        int gx = Math.floorDiv(x, CELL), gz = Math.floorDiv(z, CELL);
        int localX = Math.floorMod(x, CELL), localZ = Math.floorMod(z, CELL);
        if (localX < 10 || localX > 102 || localZ < 10 || localZ > 102) return Sample.NONE;
        var shelf = shelves.get(gx, gz, key -> find(gx, gz));
        if (shelf == ABSENT) return Sample.NONE;
        int dx = x - shelf.x, dz = z - shelf.z;
        int along = dx * shelf.dx + dz * shelf.dz;
        int across = dz * shelf.dx - dx * shelf.dz;
        if (along < -27 || along > 34 || Math.abs(across) > 26) return Sample.NONE;

        double grain = texture.sample(x / 9.0, z / 9.0);
        double upper = Math.hypot((along + 3) / 7.5, across / (4.2 + grain));
        double lower = Math.hypot((along - 22) / 5.6, across / (3.4 + grain * .6));
        int landing = shelf.landing;
        if (along == SPILL && across == 0)
            return new Sample(landing - 2, 1, shelf.plane, true, 0);
        if (along >= SPILL && lower < 1)
            return new Sample(landing - (lower < .52 ? 3 : 2), 1, landing, false, 0);
        if (lower < 1.42 && along >= SPILL)
            return new Sample(landing + 1 + grain, 1, -1, false, 0);
        if (upper < 1 || along >= 1 && along < SPILL && Math.abs(across) <= (along < 8 ? 1 : 0))
            return new Sample(shelf.plane - (upper < .52 ? 3 : 1), 1, shelf.plane, false, 0);

        double edge = Math.hypot((along + 3) / (along < -3 ? 19.0 : 24.0), across / 21.0) + grain * .12;
        double bench = 1 - smooth((edge - .58) / .42);
        if (bench <= 0) return Sample.NONE;
        double top = shelf.plane + 1.55 + grain * 2.8 + Math.max(0, -along - 8) * .21;
        double meadow = along < 14 && edge < .76
            ? smooth((.77 - edge) / .37) * Math.clamp(.66 + grain, 0, 1) : 0;
        return new Sample(top, bench, -1, false, meadow);
    }

    private Shelf find(int gx, int gz) {
        long hash = Hash64.mix(seed ^ gx * 0x9e3779b97f4a7c15L ^ gz * 0xc2b2ae3d27d4eb4fL ^ 0x535052494e47L);
        if ((hash & 7) >= 5) return ABSENT;
        int x = gx * CELL + 47 + (int)((hash >>> 8) & 15);
        int z = gz * CELL + 47 + (int)((hash >>> 12) & 15);
        var site = landform.at(x, z);
        var style = site.primaryProvince().terrain().style();
        boolean coast = style == TerrainStyle.TROPICAL_ARCHIPELAGO;
        if (!coast && style != TerrainStyle.NORTHERN_DIVIDE || site.primaryInfluence() < .84)
            return ABSENT;
        if (coast && volcanic.test(x,z)) return ABSENT;
        int plane = height.applyAsInt(x, z);
        if (coast ? plane < 135 || plane > 240 : plane < 223 || plane > 355)
            return ABSENT;

        Shelf chosen = ABSENT;
        int best = 0;
        for (var direction : DOWNHILL) {
            int dx = direction[0], dz = direction[1];
            int uphill = height.applyAsInt(x - 23 * dx, z - 23 * dz);
            int lip = height.applyAsInt(x + 18 * dx, z + 18 * dz);
            int foot = height.applyAsInt(x + 25 * dx, z + 25 * dz);
            int apron = height.applyAsInt(x + 34 * dx, z + 34 * dz);
            int drop = plane - foot;
            if (uphill < plane + 8 || lip > plane - 5 || drop < 13 || drop > 31 || Math.abs(apron - foot) > 16)
                continue;
            int score = uphill - apron - Math.abs(drop - 22);
            if (score > best) {
                best = score;
                chosen = new Shelf(x, z, dx, dz, plane, foot + 1);
            }
        }
        return chosen;
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
