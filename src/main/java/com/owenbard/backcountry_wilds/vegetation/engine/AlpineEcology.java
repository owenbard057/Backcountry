package com.owenbard.backcountry_wilds.vegetation.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;

/** One shared, irregular upper vegetation limit for the advanced alpine provinces. */
public final class AlpineEcology {
    private final TerrainEngine terrain;
    private final boolean lushCascade;
    private final ProvinceEcology ecology;
    private final GradientNoise patches;
    private final BoundedCache<Double> limits=new BoundedCache<>(8192);
    public AlpineEcology(TerrainEngine terrain){this(terrain,new ProvinceEcology(terrain.provinceEngine(),false));}
    public AlpineEcology(TerrainEngine terrain,ProvinceEcology ecology){this(terrain,ecology,false);}
    public AlpineEcology(TerrainEngine terrain,ProvinceEcology ecology,boolean lushCascade){this.lushCascade=lushCascade;this.terrain=terrain;this.ecology=ecology;patches=new GradientNoise(terrain.seed()^0x414c50494e454543L);}
    public double upperLimitAt(int x,int z){
        if(terrain.terrainRevision()<2)return Double.POSITIVE_INFINITY;
        return limits.get(x,z,k->{
            double weight=0,level=0;
            for(var influence:ecology.influencesAt(x,z)){
                var p=influence.province().terrain();
                if(!p.advancedProfile().enabled())continue;
                if(p.style()!=TerrainStyle.NORTHERN_DIVIDE&&p.style()!=TerrainStyle.GRANITE_MOUNTAINS&&p.style()!=TerrainStyle.CASCADE_MOUNTAINS)continue;
                weight+=influence.weight();level+=influence.weight()*(p.style()==TerrainStyle.NORTHERN_DIVIDE?divideLimit():p.style()==TerrainStyle.CASCADE_MOUNTAINS?(lushCascade?380:345):310);
            }
            if(terrain.terrainRevision()<3&&weight<.5)return Double.POSITIVE_INFINITY;
            if(weight<1e-9)return Double.POSITIVE_INFINITY;
            var c=terrain.advancedContextAt(x,z);
            double regional=patches.fbm(x/360.0+9.7,z/360.0-14.2,2,2,.4);
            double transition=terrain.terrainRevision()>=3?180*(1-weight)*(1-weight)/weight:0;
            double limit=level/weight+regional*28+c.valley()*10-c.exposure()*12+transition;
            if(terrain.terrainRevision()>=4&&ecology.influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE)>.5)limit=Math.min(divideLimit(),limit);
            return limit;
        });
    }
    /** Terrain 20: true-scale ranges stand taller, so the Divide treeline rises from Y295 to Y460. */
    private double divideLimit(){return terrain.terrainRevision()>=20?460:295;}
    /** Nearly empty at the upper edge, then continuously stronger over eighty vertical blocks. */
    public double densityFactorAt(int x,double y,int z){
        double t=Math.clamp((upperLimitAt(x,z)-y)/80,0,1);
        return t*t*(3-2*t);
    }
    public boolean allowsVegetationAt(int x,int y,int z){return y<upperLimitAt(x,z);}
    /** Upper ecotone trees stay small; a crown margin also keeps foliage below the limit. */
    public int treeHeightAt(int x,int rootY,int z,int requested){
        double distance=upperLimitAt(x,z)-rootY;
        if(distance>=80)return requested;
        int room=(int)Math.floor(distance)-3;
        if(room<3)return 0;
        return Math.min(requested,Math.min(room,3+(int)Math.floor(distance/10)));
    }
}
