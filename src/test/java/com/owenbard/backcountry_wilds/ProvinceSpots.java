package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.EnumMap;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: the nearest core column of each province style, for renders. Args: seed terrain */
public final class ProvinceSpots {
    private ProvinceSpots(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        var world=new WorldgenContext(seed,"all",null,terrain>=28?12:terrain>=24?11:10,terrain>=28?18:terrain>=24?15:14,terrain);
        var found=new EnumMap<TerrainStyle,int[]>(TerrainStyle.class);
        for(int r=0;r<=60;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
            if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
            int x=i*320,z=j*320;
            for(var w:world.provinces.weightedInfluencesAt(x,z)){
                var style=w.province().terrain().style();
                if(w.weight()>.98&&!found.containsKey(style)){found.put(style,new int[]{x,z,world.terrain.elevationAt(x,z)});
                    System.out.printf("SPOT %s %d %d y=%d%n",style,x,z,world.terrain.elevationAt(x,z));}
            }
        }
    }
}
