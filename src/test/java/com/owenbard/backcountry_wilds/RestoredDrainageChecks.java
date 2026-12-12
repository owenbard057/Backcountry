package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.hydrology.engine.*;
import java.util.*;

public final class RestoredDrainageChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static WatershedEngine watershed(WorldgenContext world) throws Exception {
        var field=HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);return (WatershedEngine)field.get(world.hydrology);
    }
    public static void run() throws Exception {
        int extra=0,wet=0,rocky=0;
        for(long seed:new long[]{42,8675309,-271828})for(String family:List.of("great_northern_forest","northern_divide")) {
            // Same terrain3 pure province isolates the environmental course-budget change.
            var before=new WorldgenContext(seed,family,null,2,3,3);var after=new WorldgenContext(seed,family,null,2,4,3);
            var old=watershed(before);var next=watershed(after);int a=0,b=0;
            for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++) {
                var previous=old.coursesAt(cx,cz);var courses=next.coursesAt(cx,cz);a+=previous.size();b+=courses.size();
                check(courses.size()<=3,"Course budget unbounded");check(courses.size()>=previous.size(),"Richer drainage lost all previous valid courses");
                for(var course:courses) {
                    check(course.length()>=384&&course.lakeOutlet(),"Incomplete feeder course");
                    int last=Integer.MAX_VALUE;
                    for(int i=0;i<course.points().size();i++) {
                        var point=course.points().get(i);check(point.level()<=last,"Feeder climbs downstream");last=point.level();
                        if(i%23!=0)continue;
                        int x=(int)Math.round(point.x()),z=(int)Math.round(point.z());var water=after.hydrology.columnAt(x,z);
                        if(water.wet()){wet++;check(!after.surface.cliffRecessAt(x,water.bedY(),z),"Stream floor perforated");}
                        if(water.type()==WaterFeatureType.ROCKY_STREAM){rocky++;check(water.waterY()-water.bedY()>=1&&water.waterY()-water.bedY()<=2,"Rocky feeder too deep");}
                    }
                }
                check(courses.equals(next.coursesAt(cx,cz)),"Cached course nondeterminism");
            }
            extra+=b-a;System.out.println("RESTORED DRAINAGE seed="+seed+" "+family+" courses="+a+" -> "+b);
        }
        check(extra>0&&wet>10&&rocky>0,"Missing real extra feeder / rocky streams");
        System.out.println("Restored drainage PASS extraCourses="+extra+" wetChecks="+wet+" rockyChecks="+rocky);
    }
}
