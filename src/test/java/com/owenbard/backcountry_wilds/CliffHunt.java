package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: finds tall ground that rises straight out of low ground. Args: seed terrain radius step */
public final class CliffHunt {
    private CliffHunt(){}
    public static void main(String[] a) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(a[0]);int terrain=Integer.parseInt(a[1]),radius=Integer.parseInt(a[2]),step=Integer.parseInt(a[3]);
        var local=ThreadLocal.withInitial(()->new WorldgenContext(seed,"all",null,8,12,terrain));
        IntStream.rangeClosed(-radius/step,radius/step).parallel().forEach(gx->{
            var w=local.get();
            for(int gz=-radius/step;gz<=radius/step;gz++) {
                int x=gx*step,z=gz*step,h=w.terrain.elevationAt(x,z);
                if(h<300)continue;
                int low=Integer.MAX_VALUE;
                for(int[] d:new int[][]{{48,0},{-48,0},{0,48},{0,-48}})low=Math.min(low,w.terrain.elevationAt(x+d[0],z+d[1]));
                if(h-low<200)continue;
                var s=w.terrain.sampleAt(x,z);
                System.out.printf("CLIFF %d,%d h=%d low48=%d province=%s/%s%n",x,z,h,low,s.primaryProvince().key(),s.secondaryProvince().key());
            }
        });
    }
}
