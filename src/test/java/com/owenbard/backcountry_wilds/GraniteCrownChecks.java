package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import java.util.HashSet;

/** Granite crowns remain mountains, below Divide, with no hard-clipped summit plateaus. */
public final class GraniteCrownChecks {
    public static void main(String[] args){run();}
    public static void run(){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        for(long seed:new long[]{8675309,-271828,314159265}){
            var old=new WorldgenContext(seed,"granite_highlands",null,2,2,1);
            var next=new WorldgenContext(seed,"granite_highlands",null,2,2,2);
            double maximum=0;int changed=0,low=0,bx=0,bz=0;
            for(int x=-4096;x<=4096;x+=64)for(int z=-4096;z<=4096;z+=64){
                double a=old.terrain.baseSampleAt(x,z).preciseElevation(),b=next.terrain.baseSampleAt(x,z).preciseElevation();
                if(a<220){if(a!=b)throw new AssertionError("Lowland approach altered");low++;}
                if(a>300&&b<a-10)changed++;
                if(b>=375)throw new AssertionError("Granite still competes with high Divide/clipped crown seed="+seed+" h="+b+" at="+x+","+z);
                if(b>maximum){maximum=b;bx=x;bz=z;}
            }
            if(maximum<310||changed<100||low<100)throw new AssertionError("Granite mountain/lowland height separation failed "+maximum+" lowered="+changed);
            var levels=new HashSet<Double>();
            for(int dx=-32;dx<=32;dx+=8)for(int dz=-32;dz<=32;dz+=8)levels.add(next.terrain.baseSampleAt(bx+dx,bz+dz).preciseElevation());
            if(levels.size()<40)throw new AssertionError("Flat clipped Granite crown");
            System.out.println("PASS lowered curved granite seed="+seed+" macroMax="+maximum+" loweredHighColumns="+changed+" preservedLowlands="+low+" crownLevels="+levels.size());
        }
    }
}
