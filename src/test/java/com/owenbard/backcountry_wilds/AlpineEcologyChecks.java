package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.vegetation.engine.AlpineEcology;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** User's bare upper slopes and sparse, progressively stronger downhill ecotone. */
public final class AlpineEcologyChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){run();}
    public static void run(){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        for(long seed:new long[]{8675309,-271828,314159265})for(String family:new String[]{"northern_divide","granite_highlands"}){
            var w=new WorldgenContext(seed,family,null,2,2,2);var ecology=new AlpineEcology(w.terrain);
            double min=999,max=-999;int bare=0;
            for(int x=-512;x<=512;x+=128)for(int z=-512;z<=512;z+=128){
                double limit=ecology.upperLimitAt(x,z);min=Math.min(min,limit);max=Math.max(max,limit);
                check(limit>=250&&limit<=350,"Unsafe alpine limit "+limit);
                check(ecology.densityFactorAt(x,limit,z)==0&&ecology.densityFactorAt(x,limit+40,z)==0,"Vegetation above upper limit");
                check(ecology.densityFactorAt(x,limit-5,z)<.02,"Dense vegetation immediately below limit");
                check(ecology.densityFactorAt(x,limit-20,z)<ecology.densityFactorAt(x,limit-50,z),"Density fails to increase downhill");
                check(ecology.densityFactorAt(x,limit-80,z)==1,"Lower forests remain suppressed");
                check(ecology.treeHeightAt(x,(int)limit-8,z,24)<=5,"Full sized tree at upper edge");
                check(ecology.treeHeightAt(x,(int)limit,z,24)==0,"Tree crown exceeds upper limit");
                check(!ecology.allowsVegetationAt(x,(int)Math.ceil(limit),z),"Placement bypass above upper edge");
                if(bare<8&&w.terrain.elevationAt(x,z)>=limit){
                    var v=w.vegetation.sampleAt(x,z);var s=w.surface.sampleAt(x,z);
                    check(v.canopyDensity()==0&&v.understoryDensity()==0,"Actual upper mountain vegetation bypass");
                    if(!s.water().wet())check(s.soilDepth()==0,"Green soil pocket above treeline");bare++;
                }
            }
            check(max-min>3,"Horizontal alpine contour");
            var legacy=new AlpineEcology(new WorldgenContext(seed,family,null,2,2,1).terrain);
            check(legacy.upperLimitAt(0,0)==Double.POSITIVE_INFINITY&&legacy.densityFactorAt(0,500,0)==1,"Legacy ecology changed");
            System.out.println("PASS alpine ecotone seed="+seed+" family="+family+" limits="+min+".."+max+" actualBareColumns="+bare);
        }
        for(String family:new String[]{"red_canyon_country","great_northern_forest","tropical_archipelago"}){
            var ecology=new AlpineEcology(new WorldgenContext(8675309,family,null,2,2,2).terrain);
            check(ecology.upperLimitAt(0,0)==Double.POSITIVE_INFINITY,"Alpine policy applied to "+family);
        }
    }
}
