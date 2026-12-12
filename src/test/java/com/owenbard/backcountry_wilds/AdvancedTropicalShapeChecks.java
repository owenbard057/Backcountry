package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;

/** Low sandy platforms, rocky alternatives, smaller sealed lava areas and irregular upper cones. */
public final class AdvancedTropicalShapeChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void run(){
        int sandy=0,rocky=0,allRock=0,volcanoes=0;double beachLow=100,beachHigh=0;
        for(long seed:new long[]{8675309,-271828,314159265}){
            var old=new TropicalIslandLandform(seed,null);var next=new TropicalIslandLandform(seed,null,AdvancedTerrainProfile.tropical());
            var rebuilt=new TropicalIslandLandform(seed,null,AdvancedTerrainProfile.tropical());
            for(int gx=-3;gx<=3;gx++)for(int gz=-3;gz<=3;gz++){
                var chain=next.smallCaysAt(gx,gz);boolean whole=!chain.isEmpty();
                for(var cay:chain){
                    int x=(int)Math.round(cay.x()),z=(int)Math.round(cay.z());var center=next.geographyAt(x,z);
                    check(center.smallCay()&&center.height()>64,"New island center is submerged or swallowed");
                    check(center.equals(rebuilt.geographyAt(x,z)),"Tropical geometry depends on sampling order");
                    if(next.rockyCayAt(x,z)){rocky++;check(center.height()>85&&center.height()<140,"Rock islet lacks prominence");}
                    else {sandy++;whole=false;double lo=1000,hi=0;int samples=0;
                        for(int dx=-12;dx<=12;dx+=4)for(int dz=-12;dz<=12;dz+=4){double h=next.geographyAt(x+dx,z+dz).height();if(h>65){lo=Math.min(lo,h);hi=Math.max(hi,h);samples++;}}
                        check(samples>=30&&hi<=72&&hi-lo<3,"Sandy cay remains a cone: "+lo+".."+hi);
                    }
                }
                if(whole)allRock++;
                var i=next.islandAt(gx,gz);if(!i.volcano())continue;volcanoes++;
                int cx=(int)Math.round(i.x()),cz=(int)Math.round(i.z()),before=0,after=0;double topLo=999,topHi=0;
                for(int x=cx-54;x<=cx+54;x++)for(int z=cz-54;z<=cz+54;z++){
                    if(old.lavaPlaneAt(x,z)>=0)before++;int plane=next.lavaPlaneAt(x,z);
                    if(plane>=0){after++;for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})
                        if(next.lavaPlaneAt(x+d[0],z+d[1])<0)check(next.geographyAt(x+d[0],z+d[1]).height()>=plane,"Lava crater has a breached wall seed="+seed+" at="+(x+d[0])+","+(z+d[1])+" plane="+plane);}
                }
                for(int angle=0;angle<32;angle++){double a=angle*Math.PI/16;int x=cx+(int)Math.round(Math.cos(a)*44),z=cz+(int)Math.round(Math.sin(a)*44);double h=next.geographyAt(x,z).height();topLo=Math.min(topLo,h);topHi=Math.max(topHi,h);}
                check(after>150&&after<before*.6,"Lava crater was not made substantially smaller");
                check(topHi-topLo>10&&topHi<i.peak()+25,"Volcanic rim remains uniform or oversized");
            }
            for(int x=-4096;x<=4096;x+=128)for(int z=-4096;z<=4096;z+=128){double h=next.beachLimitAt(x,z);beachLow=Math.min(beachLow,h);beachHigh=Math.max(beachHigh,h);}
            System.out.println("PASS tropical shapes seed="+seed+" sandy="+sandy+" rocky="+rocky+" rockyChains="+allRock+" volcanoes="+volcanoes);
        }
        check(sandy>100&&rocky>30&&allRock>5&&volcanoes>10,"Missing tropical morphology variety");
        check(beachLow<69&&beachHigh>80,"Beach/jungle setback remains uniform");
    }
    public static void main(String[] args){run();}
}
