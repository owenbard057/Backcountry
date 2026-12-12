package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;
import net.minecraft.world.level.levelgen.DensityFunction;

final class SurfaceGeometryChecks {
    static void run() throws Exception {
        var world=new WorldgenContext(42,"granite_highlands",null,0,1,1,Map.of("backcountry_wilds:granite_highlands",
            (TerrainLandform)(x,z)->new TerrainLandform.Sample(x<0?100:180,.5,.6,.1,0)));
        var constructor=Class.forName("com.owenbard.backcountry_wilds.worldgen.TerrainDensity").getDeclaredConstructor(WorldgenContext.class,boolean.class);
        constructor.setAccessible(true);var density=(DensityFunction)constructor.newInstance(world,false);
        int cavities=0;
        for(int x=0;x<5;x++)for(int z=0;z<16;z+=2)for(int y=110;y<170;y+=2) {
            if(world.surface.cliffRecessAt(x,y,z)) {
                cavities++;TerrainUpgradeChecks.check(density.compute(new DensityFunction.SinglePointContext(x,y,z))<0,"Density refills shared rock cavity");
            }
        }
        TerrainUpgradeChecks.check(cavities>10,"Profile-driven Granite cliff geometry is absent");
        var old=new WorldgenContext(42,"granite_highlands",null,0,1);
        TerrainUpgradeChecks.check(!old.surface.cliffRecessAt(0,120,0),"Legacy Granite geometry changed");
        System.out.println("PASS shared surface/density cavities="+cavities+" with legacy preservation");
    }
}
