package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

final class SharedWaterChecks {
    static void run() {
        for(long seed:new long[]{8675309,-271828,314159265})runSeed(seed);
    }
    private static void runSeed(long seed) {
        var world=new WorldgenContext(seed,"granite_highlands",null,0,1,1);
        int courses=0,aligned=0,sampled=0,wet=0;double worst=0;
        var watershed=new com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine(world.terrain,world.hydrology.settings(),true,(x,z)->world.climate.sampleAt(x,z).moisture());
        var dry=new com.owenbard.backcountry_wilds.hydrology.engine.ConnectedDrainage(world.terrain,(x,z)->-1,(x,z)->0.0);
        var wetClimate=new com.owenbard.backcountry_wilds.hydrology.engine.ConnectedDrainage(world.terrain,(x,z)->-1,(x,z)->1.0);
        TerrainUpgradeChecks.check(dry.perennialPotentialAt(64,64)==0&&wetClimate.perennialPotentialAt(64,64)>0,"Rainfall does not control perennial runoff");
        for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++)for(var course:watershed.coursesAt(cx,cz)) {
            courses++;var first=course.points().getFirst();int gx=Math.floorDiv((int)first.x(),64),gz=Math.floorDiv((int)first.z(),64);
            TerrainUpgradeChecks.check(course.lakeOutlet(),"Wet course has no measured destination");
            var terminal=course.points().getLast();var destination=world.hydrology.columnAt((int)Math.round(terminal.x()),(int)Math.round(terminal.z()));
            TerrainUpgradeChecks.check(destination.wet(),"Measured terminal is dry");
            double distance=Double.MAX_VALUE;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                var node=world.terrain.topography().nodeAt(gx+dx,gz+dz);distance=Math.min(distance,Math.hypot(first.x()-node.x(),first.z()-node.z()));
            }
            if(distance<.01)aligned++;worst=Math.max(worst,distance);int previous=Integer.MAX_VALUE,previousActual=Integer.MAX_VALUE;
            for(int i=0;i<course.points().size();i++) {
                var point=course.points().get(i);TerrainUpgradeChecks.check(point.level()<=previous,"Shared water grade climbs");previous=point.level();
                int x=(int)Math.round(point.x()),z=(int)Math.round(point.z());var water=world.hydrology.columnAt(x,z);sampled++;
                if(water.wet()) {
                    wet++;
                    TerrainUpgradeChecks.check(water.waterY()<=previousActual,"Actual water grade climbs at a shared route/confluence: "+x+","+z);
                    previousActual=water.waterY();
                    if(!water.waterfall())for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                        var bank=world.hydrology.columnAt(x+d[0],z+d[1]);TerrainUpgradeChecks.check(bank.wet()||bank.bedY()>=water.waterY(),"Uncontained shared-drainage water");
                    }
                }
            }
        }
        System.out.println("Shared water seed="+seed+" courses="+courses+" graph aligned="+aligned+" worst source distance="+worst+" sampled="+sampled+" wet="+wet+" rejected="+watershed.routeDiagnostics());
        TerrainUpgradeChecks.check(courses>0&&aligned==courses,"Water routes do not share the terrain drainage graph");
        TerrainUpgradeChecks.check(wet>sampled*.7,"Accepted shared courses are mostly disconnected/dry");
    }
}
