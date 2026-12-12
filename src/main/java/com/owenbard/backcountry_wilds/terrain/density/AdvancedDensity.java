package com.owenbard.backcountry_wilds.terrain.density;

import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

/** Original exposed-rock density component. Fluid seals and supported cores remain authoritative. */
public final class AdvancedDensity {
    private final DensityField fractures,ribs,ledges;
    public AdvancedDensity(long seed) {
        var joints=FieldOps.noise(seed,0x41445633444a4f49L,34);
        var mass=FieldOps.noise(seed,0x41445633444d4153L,88);
        // Oblique planes sample actual y as well as x/z, producing layered alcoves,
        // buttresses and interrupted ledges rather than extruding a 2D texture.
        fractures=(x,y,z,c)->joints.sample(x+y*.37,z-y*.29,c);
        ribs=(x,y,z,c)->mass.sample(x-y*.21,z+y*.18,c);
        ledges=(x,y,z,c)->Math.sin((y+mass.sample(x,z,c)*21)/9.7)*.5+.5;
    }
    public double skinDepth(int x,int y,int z,double slope,double cliffStrength,double erosion,double resistance) {
        double face=smooth((slope-.09)/.4)*Math.clamp(cliffStrength,0,1);
        if(face==0)return 0;
        var c=FieldContext.BASE;
        double joint=1-smooth(Math.abs(fractures.sample(x,y,z,c))/.27);
        double buttress=Math.clamp(.5+ribs.sample(x,y,z,c),0,1);
        double shelf=ledges.sample(x,y,z,c);
        double erodibility=1-Math.clamp(resistance,0,1)*.45;
        // Depth is measured in horizontal blocks from the exposed face. Combining
        // cliff, resistance and buttress masks otherwise reduced nearly every
        // joint below one block, leaving no actual recesses after cap protection.
        return Math.clamp(3.2*face*(.5+joint*2.7+shelf*1.4+erosion*.018)*erodibility*(1-buttress*.5),0,5.5);
    }
    /** Revision-three skin: joints remove a bounded face shell, leaving intervening
     * ribs and interrupted shelves. The caller protects caps, cores and fluids.
     * Each province samples its own spectrum before weights are blended. */
    public double mountainSkinDepth(int x,int y,int z,double slope,double cliffStrength,double erosion,
                                    double resistance,TerrainStyle style) {
        double strength=Math.clamp(cliffStrength,0,1);
        // Linear strength plus resistance attenuation left even the center of a
        // granite joint below three blocks, and northern joints below one. Keep
        // zero strength exact, but let an active joint cross voxel thresholds.
        double face=smooth((slope-.22)/.4)*Math.sqrt(strength);
        if(face==0)return 0;
        var c=FieldContext.BASE;
        double j=fractures.sample(x,y,z,c),rib=ribs.sample(x,y,z,c);
        double joint=1-smooth(Math.abs(j)/(.12+strength*.07));
        double cross=1-smooth(Math.abs(fractures.sample(z+137,y+37,x-211,c))/(.075+strength*.025));
        double layer=ledges.sample(x,y,z,c);
        double shelf=smooth((layer-.68)/.26)*smooth((rib+.12)/.3);
        double pattern,budget;
        switch(style) {
            case GRANITE_MOUNTAINS -> {pattern=joint*4.6+cross*.65+shelf*.75;budget=3.4;}
            case CASCADE_MOUNTAINS -> {pattern=joint*5.1+cross*1.3+shelf*1.5;budget=4.3;}
            case NORTHERN_DIVIDE -> {pattern=joint*5.8+cross*2.2+shelf*2.6;budget=5.5;}
            case SANDSTONE_PLATEAUS -> {pattern=joint*1.5+cross*.6+shelf*4.8;budget=4.5;}
            case TROPICAL_ARCHIPELAGO -> {pattern=joint*3.7+cross*1.8+shelf*1.7;budget=4.0;}
            case MEADOW_PLAINS -> {return 0;}
            case ANCIENT_RAINFOREST -> {pattern=joint*6.8+cross*2.9+shelf*3.0;budget=6.5;}
            case NORTHERN_FOREST -> {pattern=joint*2.5+cross*.25+shelf*.55;budget=1.8;}
            case HIGH_PLATEAU -> {pattern=joint*2.8+cross*.70+shelf*2.8;budget=3.4;}
            case APPALACHIAN_HIGHLANDS -> {pattern=joint*1.8+cross*.4+shelf*.65;budget=1.4;}
            default -> throw new IllegalStateException("Unknown geology "+style);
        }
        double weathering=1-Math.clamp(resistance,0,1)*.08+Math.clamp(erosion/40,0,1)*.08;
        return Math.clamp(pattern*face*weathering,0,budget);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
