package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.lang.reflect.*;
import java.util.*;

/** Diagnostic of the existing terrain graph, independent of river appearance. */
final class WaterRoutingSurvey {
    static void run() throws Exception {
        for(String province:List.of("granite_highlands","great_northern_forest","red_canyon_country")) {
            var w=new WorldgenContext(8675309,province);
            var field=w.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);var engine=field.get(w.hydrology);
            var node=engine.getClass().getDeclaredMethod("node",int.class,int.class);node.setAccessible(true);
            var sample=node.invoke(engine,0,0);var type=sample.getClass();
            var sink=type.getDeclaredMethod("sink");var px=type.getDeclaredMethod("parentX");var pz=type.getDeclaredMethod("parentZ");
            sink.setAccessible(true);px.setAccessible(true);pz.setAccessible(true);
            int max=0,longRoutes=0;double sum=0;int count=0;
            for(int x=-128;x<=128;x+=8)for(int z=-128;z<=128;z+=8) {
                int gx=x,gz=z,steps=0;
                while(steps<256) {
                    var n=node.invoke(engine,gx,gz);if((boolean)sink.invoke(n))break;
                    gx=(int)px.invoke(n);gz=(int)pz.invoke(n);steps++;
                }
                max=Math.max(max,steps*32);sum+=steps*32;count++;if(steps>=32)longRoutes++;
            }
            System.out.println("Raw watershed "+province+" longest="+max+" mean="+sum/count+" routes >=1024="+longRoutes+"/"+count);
        }
    }
}
