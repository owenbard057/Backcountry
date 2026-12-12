package com.owenbard.backcountry_wilds.hydrology.engine;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;

/** A morphology of accepted temperate drainage, never a separate water-placement system. */
public final class RockyStreamMorphology {
    private final TerrainEngine terrain;
    private final GradientNoise spread;
    public RockyStreamMorphology(TerrainEngine terrain){this.terrain=terrain;spread=new GradientNoise(terrain.seed()^0x524f434b5952554eL);}
    public boolean suitableAt(int x,int z,double moisture,double gradient,double accumulation) {
        if(moisture<.4||gradient<0||gradient>.16||accumulation<4||terrain.elevationAt(x,z)>260)return false;
        var provinces=terrain.provinceEngine();
        if(provinces.influenceAt(x,z,TerrainStyle.TROPICAL_ARCHIPELAGO)>.12||provinces.influenceAt(x,z,TerrainStyle.SANDSTONE_PLATEAUS)>.12)return false;
        double forest=provinces.influenceAt(x,z,TerrainStyle.NORTHERN_FOREST)+provinces.influenceAt(x,z,TerrainStyle.GRANITE_MOUNTAINS)+provinces.influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE)+provinces.influenceAt(x,z,TerrainStyle.CASCADE_MOUNTAINS)+provinces.influenceAt(x,z,TerrainStyle.ANCIENT_RAINFOREST);
        return forest>.7;
    }
    public double halfWidthAt(int x,int z,double ordinaryWidth) {
        return Math.clamp(ordinaryWidth*1.45+2+spread.fbm(x/190.0,z/190.0,2,2,.4)*4,5.5,16);
    }
    public int depthAt(int x,int z){return spread.sample(x/29.0+7,z/29.0-11)>.15?2:1;}
}
