package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: volcano islands near spawn that the world actually builds. Args: seed terrain */
public final class VolcanoProbe {
    private VolcanoProbe(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        var world=new WorldgenContext(seed,"all",null,terrain>=24?11:10,terrain>=24?15:14,terrain);
        var t=world.terrain.tropical();int found=0;
        for(int r=0;r<30&&found<6;r++)for(int gx=-r;gx<=r;gx++)for(int gz=-r;gz<=r;gz++){
            if(Math.max(Math.abs(gx),Math.abs(gz))!=r)continue;
            var a=t.islandAt(gx,gz);if(!a.volcano())continue;
            int x=(int)a.x(),z=(int)a.z();
            if(world.terrain.tropicalInfluenceAt(x,z)<.95)continue;
            System.out.printf("VOLCANO %d %d peak=%.0f radius=%.0f elev=%d%n",x,z,a.peak(),a.radius(),world.terrain.elevationAt(x+40,z));found++;
        }
    }
}
