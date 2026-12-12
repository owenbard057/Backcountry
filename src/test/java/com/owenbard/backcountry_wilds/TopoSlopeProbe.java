package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: the upper-face grade shares WildsChecks measures, per range. Args: terrain seed... */
public final class TopoSlopeProbe {
    private TopoSlopeProbe(){}
    public static void main(String[] a) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        int terrain=Integer.parseInt(a[0]);
        int allUpper=0,allSteep=0,allVertical=0;
        for(int s=1;s<a.length;s++) {
            long seed=Long.parseLong(a[s]);
            var world=new WorldgenContext(seed,"all",null,8,12,terrain);
            var ranges=world.terrain.majorRanges().orElseThrow();
            int count=0;
            for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
                var found=ranges.rangeForCell(gx,gz);
                if(found.isEmpty())continue;
                if(++count>6)continue;
                var r=found.get();
                int sx=(int)r.summitX(),sz=(int)r.summitZ(),upper=0,steep=0,vertical=0;
                for(int dx=-1200;dx<=1200;dx+=60)for(int dz=-1200;dz<=1200;dz+=60) {
                    int x=sx+dx,z=sz+dz;
                    if(world.terrain.elevationAt(x,z)<600)continue;
                    upper++;
                    double grade=Math.max(Math.abs(world.terrain.elevationAt(x+16,z)-world.terrain.elevationAt(x-16,z)),
                        Math.abs(world.terrain.elevationAt(x,z+16)-world.terrain.elevationAt(x,z-16)))/32.0;
                    if(grade>2.5)steep++;
                    if(grade>4)vertical++;
                }
                allUpper+=upper;allSteep+=steep;allVertical+=vertical;
                System.out.printf("SLOPE seed=%d range=%s super=%b horn=%b upper=%d steep=%.3f vertical=%.3f%n",seed,r.template().orElse("procedural"),
                    r.superRange(),r.horn(),upper,upper==0?0:steep/(double)upper,upper==0?0:vertical/(double)upper);
            }
        }
        System.out.printf("SLOPE TOTAL terrain=%d upper=%d steep=%.3f vertical=%.3f%n",terrain,allUpper,allSteep/(double)allUpper,allVertical/(double)allUpper);
    }
}
