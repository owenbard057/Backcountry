package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.hydrology.engine.*;

/** Real, adequately long island feeders must enter the ocean through the shared watershed. */
public final class TropicalWaterChecks {
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();run();
    }
    public static void run() throws Exception {
        var field=HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);int totalFalls=0;
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);var watershed=(WatershedEngine)field.get(world.hydrology);
            int courses=0,creeks=0,rivers=0,falls=0,wet=0,dry=0,ocean=0,banks=0;String example="none";
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++)for(var course:watershed.coursesAt(cx,cz)) {
                DivideChecks.check(course.length()>=200,"Tropical stream is only a tiny coastal fragment");courses++;
                var end=course.points().getLast();var terminal=world.hydrology.columnAt((int)Math.round(end.x()),(int)Math.round(end.z()));
                if(terminal.wet()&&terminal.type()==WaterFeatureType.OCEAN&&terminal.waterY()==64)ocean++;
                for(int i=1;i<course.points().size();i++) {
                    var a=course.points().get(i-1);var b=course.points().get(i);
                    int x=(int)Math.round((a.x()+b.x())/2),z=(int)Math.round((a.z()+b.z())/2);var water=world.hydrology.columnAt(x,z);
                    if(water.wet())wet++;else dry++;
                    if(water.wet()&&water.waterY()>64) {
                        if(water.type()==WaterFeatureType.CREEK)creeks++;if(water.type()==WaterFeatureType.RIVER)rivers++;
                        if(water.waterfall()&&a.level()-b.level()>=4){falls++;example=x+" "+(water.waterY()+3)+" "+z;}
                    }
                    double vx=b.x()-a.x(),vz=b.z()-a.z(),norm=Math.max(.001,Math.hypot(vx,vz)),width=Math.max(a.width(),b.width())+3;
                    for(int side:new int[]{-1,1}) {
                        var bank=world.hydrology.columnAt(x+(int)Math.round(-vz/norm*width*side),z+(int)Math.round(vx/norm*width*side));
                        if(!bank.wet()&&!water.waterfall()&&water.waterY()>64){DivideChecks.check(bank.bedY()>=water.waterY(),"Island course has a leaking low dry bank");banks++;}
                    }
                }
            }
            System.out.println("Tropical water seed="+seed+" courses="+courses+" ocean terminals="+ocean+" creeks="+creeks+" rivers="+rivers+" falls="+falls+" wet="+wet+" dry="+dry+" sealed banks="+banks+" waterfall /tp @s "+example+" diagnostics="+watershed.routeDiagnostics());
            DivideChecks.check(courses>0&&ocean>0&&creeks+rivers>0&&falls>0&&dry==0&&banks>0,"Missing contained, continuously wet island stream/cascade to ocean seed="+seed);
            totalFalls+=falls;
        }
        DivideChecks.check(totalFalls>0,"Island streams have no real waterfall reaches");
    }
}
