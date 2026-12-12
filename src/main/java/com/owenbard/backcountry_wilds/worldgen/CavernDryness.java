package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Runtime-only aquifer floodedness for terrain 18: fully dry near a crystal cavern, vanilla elsewhere. */
record CavernDryness(CrystalCaverns caverns,DensityFunction vanilla) implements DensityFunction {
    private static final int MARGIN=28;
    @Override public double compute(FunctionContext p) {
        return caverns.near(p.blockX(),p.blockY(),p.blockZ(),MARGIN)?-2:vanilla.compute(p);
    }
    @Override public void fillArray(double[] values,ContextProvider provider){provider.fillAllDirectly(values,this);}
    @Override public DensityFunction mapChildren(Visitor visitor){return new CavernDryness(caverns,vanilla.mapAll(visitor));}
    @Override public double minValue(){return Math.min(-2,vanilla.minValue());}
    @Override public double maxValue(){return vanilla.maxValue();}
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec(){return KeyDispatchDataCodec.of(MapCodec.unit(this));}
}
