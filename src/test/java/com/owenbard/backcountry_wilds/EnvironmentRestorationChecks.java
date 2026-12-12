package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

/** Separates local ecology/relief corrections from the retained mountain architecture. */
public final class EnvironmentRestorationChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void audit() {
        for(String family:List.of("granite_highlands","great_northern_forest","northern_divide","red_canyon_country","tropical_archipelago")) {
            var legacy=new WorldgenContext(8675309,family,null,2,3,1);
            var current=new WorldgenContext(8675309,family,null,2,3,2);
            double before=0,after=0;int n=0;
            for(int x=-1024;x<=1024;x+=128)for(int z=-1024;z<=1024;z+=128) {
                var base=current.terrain.baseSampleAt(x,z);var now=current.terrain.detailFieldsAt(x,z);
                if(base.preciseElevation()>260||now.slope()>.65||current.terrain.waterProtectionAt(x,z)>.25)continue;
                var old=legacy.terrain.detailFieldsAt(x,z);before+=Math.abs(old.finalHeight()-old.baseHeight());
                after+=Math.abs(now.finalHeight()-now.baseHeight());n++;
            }
            System.out.println("RESTORATION AUDIT "+family+" samples="+n+" inheritedDetail="+(before/Math.max(1,n))+" advancedDetail="+(after/Math.max(1,n)));
        }
    }
    public static void run() {
        MountainFaceReliefChecks.run();
        for(long seed:new long[]{8675309,-271828,42}) {
            for(String family:List.of("granite_highlands","great_northern_forest","northern_divide","red_canyon_country","tropical_archipelago")) {
                var old=new WorldgenContext(seed,family,null,2,3,2);
                var next=new WorldgenContext(seed,family,null,2,4,3);
                int changed=0,quiet=0;double lowDifference=0,largest=0;
                for(int x=-1024;x<=1024;x+=128)for(int z=-1024;z<=1024;z+=128) {
                    var a=old.terrain.sampleAt(x,z);var b=next.terrain.sampleAt(x,z);double delta=Math.abs(a.preciseElevation()-b.preciseElevation());
                    check(old.terrain.baseSampleAt(x,z).equals(next.terrain.baseSampleAt(x,z)),"Restoration changed macro geography: "+family);
                    largest=Math.max(largest,delta);
                    if(next.terrain.waterProtectionAt(x,z)>=1-1e-12)check(delta<1e-7,"Local relief damaged measured water envelope "+family);
                    if(next.terrain.detailFieldsAt(x,z).slope()<.65&&next.terrain.waterProtectionAt(x,z)<.25&&a.elevation()<260){quiet++;lowDifference+=delta;if(delta>.2)changed++;}
                }
                check(largest<24,"Restoration overwhelmed mountain silhouette: "+family+" delta="+largest);
                if(quiet>20)check(changed>quiet*.25&&lowDifference/quiet>.25,"Lowland restoration missing: "+family+" changed="+changed+"/"+quiet);
                System.out.println("RESTORED seed="+seed+" "+family+" localChanges="+changed+"/"+quiet+" mean="+(lowDifference/Math.max(1,quiet))+" max="+largest);
            }
            var mixed=new WorldgenContext(seed,"all",null,2,4,3);
            int ecotones=0;
            for(int x=-6000;x<=6000;x+=96)for(int z=-3000;z<=3000;z+=96) {
                double alpine=mixed.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)+mixed.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS);
                if(alpine<.45||alpine>.55)continue;
                double a=mixed.vegetation.alpineEcology().upperLimitAt(x,z),b=mixed.vegetation.alpineEcology().upperLimitAt(x+1,z);
                check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<4,"Hard mixed alpine boundary remains");
                ecotones++;if(ecotones>=12)break;
            }
            check(ecotones>0,"No mixed ecotones tested");
            check(mixed.provinces.settings().cellSize()==3700&&mixed.provinces.settings().transitionWidth()>650,"New transition footprint not widened independently");
        }
        System.out.println("Environment restoration geometry and ecotones PASS");
    }
}
