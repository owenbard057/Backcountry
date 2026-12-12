package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: lists the terrain 17 real places of Red Canyon Country for a seed. Args: seed terrain [cells] */
public final class RedPlaceProbe {
    private RedPlaceProbe(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        int cells=args.length>2?Integer.parseInt(args[2]):12;
        var world=new WorldgenContext(seed,"all",null,8,12,terrain);
        var red=world.terrain.redCanyon();
        for(int gx=-cells;gx<=cells;gx++)for(int gz=-cells;gz<=cells;gz++) {
            var p=red.placeInCell(gx,gz);
            if(p==null)continue;
            int lo=Integer.MAX_VALUE,hi=Integer.MIN_VALUE;
            for(int dx=-900;dx<=900;dx+=60)for(int dz=-900;dz<=900;dz+=60) {
                int h=world.terrain.elevationAt(p.x()+dx,p.z()+dz);lo=Math.min(lo,h);hi=Math.max(hi,h);
            }
            System.out.printf("PLACE %-28s at %d,%d low=%d high=%d%n",p.id(),p.x(),p.z(),lo,hi);
        }
    }
}
