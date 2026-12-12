package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: share of snowy country and its distance to warm provinces. Args: seed */
public final class SnowyProbe {
    private SnowyProbe(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);
        var world=new WorldgenContext(seed,"all",null,11,15,24);
        int step=400,span=60000,n=0,snowy=0,warm=0;double minGap=1e9;int[] nearest=null;
        var snowyPts=new java.util.ArrayList<int[]>();var warmPts=new java.util.ArrayList<int[]>();
        for(int x=-span;x<=span;x+=step)for(int z=-span;z<=span;z+=step){
            n++;
            if(world.provinces.snowyAt(x,z)){snowy++;snowyPts.add(new int[]{x,z});}
            double w=world.provinces.influenceAt(x,z,TerrainStyle.TROPICAL_ARCHIPELAGO)+world.provinces.influenceAt(x,z,TerrainStyle.SANDSTONE_PLATEAUS);
            if(w>0){warm++;warmPts.add(new int[]{x,z});}
        }
        for(var s:snowyPts)for(var w:warmPts){double d=Math.hypot(s[0]-w[0],s[1]-w[1]);if(d<minGap){minGap=d;nearest=new int[]{s[0],s[1],w[0],w[1]};}}
        System.out.printf("SNOWY share=%.3f warm(any influence)=%.3f minGap=%.0f at %s%n",snowy/(double)n,warm/(double)n,minGap,java.util.Arrays.toString(nearest));
        // nearest snowy column to spawn
        for(int r=0;r<span;r+=step){boolean hit=false;for(var s:snowyPts)if(Math.max(Math.abs(s[0]),Math.abs(s[1]))==r){System.out.println("SNOWY nearest "+s[0]+" "+s[1]+" "+world.provinces.describeAt(s[0],s[1]));hit=true;break;}if(hit)break;}
    }
}
