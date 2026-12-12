package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Runtime-only density. The owning generator serializes settings, never a bound world seed.
 *
 * <p>The noise router asks for this density at every block of a chunk, cycling through the 16
 * columns of a noise cell for each Y. A small per-worker table keyed by column remembers the
 * column's height and the span where cliff recesses are possible, so the terrain caches are
 * consulted once per column instead of once per block. The values are pure functions of the
 * column, so the table changes no output.
 */
final class TerrainDensity implements DensityFunction.SimpleFunction {
    private static final int SLOTS=256;
    /** One worker's remembered columns. Holds only numbers, never the world. */
    private static final class Columns {
        final long[] keys=new long[SLOTS];
        final int[] height=new int[SLOTS],recessLow=new int[SLOTS],recessHigh=new int[SLOTS];
        Columns() { java.util.Arrays.fill(keys,Long.MIN_VALUE); }
    }

    private final WorldgenContext world;
    private final boolean surfaceHeight;
    private final ThreadLocal<Columns> columns=ThreadLocal.withInitial(Columns::new);

    TerrainDensity(WorldgenContext world,boolean surfaceHeight) {
        this.world=world;
        this.surfaceHeight=surfaceHeight;
    }

    @Override public double compute(FunctionContext p) {
        world.debugMetrics.evaluation(surfaceHeight);
        int x=p.blockX(),y=p.blockY(),z=p.blockZ();
        var table=columns.get();
        int slot=(x&15)|(z&15)<<4;
        long key=((long)x<<32)^(z&0xffffffffL);
        if(table.keys[slot]!=key) {
            int height=world.terrain.elevationAt(x,z);
            int low=1,high=0;
            if(!surfaceHeight&&world.terrainRevision>=1&&height>=65) {
                long span=world.surface.cliffRecessSpan(x,z,height);
                low=(int)(span>>32);high=(int)span;
            }
            table.height[slot]=height;table.recessLow[slot]=low;table.recessHigh[slot]=high;table.keys[slot]=key;
        }
        int height=table.height[slot];
        if(surfaceHeight)return height+1;
        // cliffRecessAt is false outside [low,high], which already lies within [65,height].
        if(y>=table.recessLow[slot]&&y<=table.recessHigh[slot]&&world.surface.cliffRecessAt(x,y,z))return -1;
        return Math.clamp((height+.5-y)/8.0,-64,64);
    }
    @Override public double minValue() { return surfaceHeight ? 0 : -64; }
    @Override public double maxValue() { return surfaceHeight ? BackcountryChunkGenerator.heightFor(world.terrainRevision)+BackcountryChunkGenerator.MIN_Y : 64; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }
}
