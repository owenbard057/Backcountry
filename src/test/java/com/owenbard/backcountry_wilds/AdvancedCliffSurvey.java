package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;

/** Bounded diagnostic over real upstream terrain, separate from actual block acceptance. */
public final class AdvancedCliffSurvey {
    private record Site(int x,int z,double slope) {}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        var w=new WorldgenContext(args.length>0?Long.parseLong(args[0]):0,"northern_divide",null,2,2,2);
        var sites=new ArrayList<Site>();
        for(int x=-1536;x<=1536;x+=128)for(int z=-1536;z<=1536;z+=128) {
            double h=w.terrain.baseSampleAt(x,z).preciseElevation();if(h<180||h>455)continue;
            double s=Math.max(Math.abs(w.terrain.baseSampleAt(x+8,z).preciseElevation()-h),Math.abs(w.terrain.baseSampleAt(x,z+8).preciseElevation()-h))/8;
            sites.add(new Site(x,z,s));
        }
        sites.sort(Comparator.comparingDouble(Site::slope).reversed());int total=0;
        for(var s:sites.subList(0,Math.min(16,sites.size()))) {
            int voids=0,dry=0,cliffs=0;double maximum=0;int drop=0;
            for(int x=s.x-7;x<=s.x+7;x+=2)for(int z=s.z-7;z<=s.z+7;z+=2) {
                var c=w.surface.sampleAt(x,z);if(c.water().wet())continue;dry++;
                var f=w.terrain.advancedContextAt(x,z);maximum=Math.max(maximum,f.slope());
                for(int d:new int[]{-6,6})drop=Math.max(drop,w.terrain.elevationAt(x,z)-Math.min(w.terrain.elevationAt(x+d,z),w.terrain.elevationAt(x,z+d)));
                if(w.surface.cliffBottomY(x,z)<c.water().bedY())cliffs++;
                for(int y=Math.max(65,c.water().bedY()-64);y<=c.water().bedY()-3;y++)if(w.surface.cliffRecessAt(x,y,z))voids++;
            }
            total+=voids;System.out.println("CLIFF SURVEY "+s+" dry="+dry+" cliffs="+cliffs+" regionalSlope="+maximum+" drop6="+drop+" voids="+voids);
        }
        if(total<12)throw new AssertionError("Advanced Divide3D geometry is absent from bounded steep dry terrain: voids="+total);
    }
}
