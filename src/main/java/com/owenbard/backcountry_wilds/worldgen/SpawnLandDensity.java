package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Continentalness for the router, read from the generated land instead of vanilla noise. The
 * server picks the first spawn point by searching the router's continentalness for inland ground;
 * vanilla continents do not match this terrain, so players could spawn far out at sea. Dry land
 * above sea level is inland (positive); sea, lakes and rivers are ocean (negative). Biomes and
 * terrain never read this value.
 */
final class SpawnLandDensity implements DensityFunction.SimpleFunction {
    private final WorldgenContext world;
    SpawnLandDensity(WorldgenContext world) { this.world=world; }

    @Override public double compute(FunctionContext p) {
        int x=p.blockX(),z=p.blockZ();
        int height=world.terrain.elevationAt(x,z);
        if(world.hydrology.columnAt(x,z).wet())return -1;
        return Math.clamp((height-65)/24.0,-1,1);
    }
    @Override public double minValue() { return -1; }
    @Override public double maxValue() { return 1; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }
}
