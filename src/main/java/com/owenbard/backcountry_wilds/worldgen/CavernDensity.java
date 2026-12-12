package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Runtime-only density for terrain 15 crystal caverns, combined with the terrain by min(). */
record CavernDensity(CrystalCaverns caverns) implements DensityFunction.SimpleFunction {
    @Override public double compute(FunctionContext p) { return caverns.densityAt(p.blockX(),p.blockY(),p.blockZ()); }
    @Override public double minValue() { return -64; }
    @Override public double maxValue() { return 64; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }
}
