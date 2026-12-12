package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: summit heights of the real ranges near spawn, and the spread of land heights. Args: seed terrain */
public final class HeightSurvey {
    private HeightSurvey(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        var world=new WorldgenContext(seed,"all",null,10,14,terrain);
        var ranges=world.terrain.majorRanges().orElseThrow();
        var seen=new ArrayList<double[]>();var tops=new ArrayList<Integer>();
        for(int gx=-5;gx<=5;gx++)for(int gz=-5;gz<=5;gz++) {
            var r=ranges.rangeForCell(gx,gz);if(r.isEmpty()||r.get().template().isEmpty())continue;
            var g=r.get();boolean dup=false;for(var s:seen)if(Math.hypot(s[0]-g.summitX(),s[1]-g.summitZ())<2000)dup=true;
            if(dup)continue;seen.add(new double[]{g.summitX(),g.summitZ()});
            int best=-999,bx=0,bz=0;
            for(int x=(int)g.summitX()-700;x<=g.summitX()+700;x+=10)for(int z=(int)g.summitZ()-700;z<=g.summitZ()+700;z+=10){
                int e=world.terrain.elevationAt(x,z);if(e>best){best=e;bx=x;bz=z;}}
            int base=world.terrain.elevationAt((int)g.summitX()+2500,(int)g.summitZ());
            tops.add(best);
            System.out.printf(Locale.ROOT,"HEIGHT range %-18s top y=%d at %d,%d  ground 2.5km east y=%d%n",g.template().get(),best,bx,bz,base);
        }
        int[] land=new int[0];var list=new ArrayList<Integer>();int ocean=0;
        for(int x=-16000;x<=16000;x+=160)for(int z=-16000;z<=16000;z+=160){
            var c=world.hydrology.columnAt(x,z);if(c.wet()&&c.waterY()<=64){ocean++;continue;}list.add(c.bedY());}
        land=list.stream().mapToInt(i->i).toArray();Arrays.sort(land);
        System.out.printf(Locale.ROOT,"HEIGHT land n=%d (ocean %d) p10=%d p50=%d p90=%d p99=%d max=%d%n",land.length,ocean,
            land[land.length/10],land[land.length/2],land[land.length*9/10],land[land.length*99/100],land[land.length-1]);
        int[] t=tops.stream().mapToInt(i->i).sorted().toArray();
        System.out.printf(Locale.ROOT,"HEIGHT range tops n=%d min=%d median=%d max=%d%n",t.length,t[0],t[t.length/2],t[t.length-1]);
    }
}
