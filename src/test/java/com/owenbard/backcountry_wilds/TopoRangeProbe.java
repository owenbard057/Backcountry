package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: lists the Divide ranges of a seed with their real-topography template. Args: seed terrain */
public final class TopoRangeProbe {
    private TopoRangeProbe(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        var world=new WorldgenContext(seed,"all",null,8,12,terrain);
        var ranges=world.terrain.majorRanges().orElseThrow();
        for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++) {
            var found=ranges.rangeForCell(gx,gz);
            if(found.isEmpty())continue;
            var r=found.get();
            System.out.printf("RANGE cell=%d,%d summit=%d,%d top=%d super=%b horn=%b template=%s%n",gx,gz,(int)r.summitX(),(int)r.summitZ(),
                world.terrain.elevationAt((int)r.summitX(),(int)r.summitZ()),r.superRange(),r.horn(),r.template().orElse("-"));
        }
    }
}
