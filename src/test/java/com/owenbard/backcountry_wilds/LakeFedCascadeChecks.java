package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.hydrology.engine.*;
/** Actual lake source planes, continuous downhill courses and retained rainfall headwaters. */
public final class LakeFedCascadeChecks {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void run() throws Exception {
        int lakeFed=0,ordinary=0;
        for(long seed:new long[]{42,8675309,-271828}){
            var w=new WorldgenContext(seed,"cascade_wilderness",null,4,7,5);
            var f=HydrologyEngine.class.getDeclaredField("watershed");f.setAccessible(true);
            var network=(WatershedEngine)f.get(w.hydrology);
            for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)for(var course:network.coursesAt(cx,cz)){
                var head=course.points().getFirst();int x=(int)Math.round(head.x()),z=(int)Math.round(head.z());
                int source=w.terrain.alpineLakePlaneAt(x,z);
                if(source<0){ordinary++;continue;}
                check(head.level()==source,"Outlet does not start at the lake plane");
                check(course.length()>128,"Lake outlet too short");int previous=source;
                for(var p:course.points()){check(p.level()<=previous,"Lake outlet climbs uphill");previous=p.level();check(p.width()<=3.1,"Lake feeder is oversized");}
                check(previous<source,"Lake outlet never descends");int creek=0;
                for(int i=0;i<course.points().size();i+=17){var p=course.points().get(i);int px=(int)Math.round(p.x()),pz=(int)Math.round(p.z());var water=w.hydrology.columnAt(px,pz);
                    if(water.wet()&&water.type()==WaterFeatureType.CREEK){check(water.waterY()<=source,"Hydrology raises lake outlet above its source");creek++;}}
                check(creek>0,"Lake-fed route never reaches real creek water columns");lakeFed++;
            }
            System.out.println("CASCADE OUTLETS seed="+seed+" diagnostics="+network.routeDiagnostics());
        }
        check(lakeFed>0&&ordinary>0,"Missing lake-fed Cascade creeks or ordinary headwaters: "+lakeFed+" / "+ordinary);
        System.out.println("PASS Cascade lake-fed creeks="+lakeFed+" ordinary headwaters="+ordinary);
    }
}
