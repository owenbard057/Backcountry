package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Stage gates: connected broad relief, valleys, seed variation and old/new coexistence. */
public final class AdvancedDivideChecks {
    public static void main(String[] args)throws Exception { run(); }
    public static void run()throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); ProvinceRegistry.bootstrap();
        try { Class.forName("com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform"); }
        catch(ClassNotFoundException e){throw new AssertionError("Northern Divide advanced macro provider missing",e);}
        double[] signatures=new double[3]; int index=0;
        for (long capSeed : new long[]{-271828,314159265}) {
            var capWorld=new WorldgenContext(capSeed,"northern_divide",null,2,2,2);
            int saturated=0;
            for(int x=-1024;x<=1024;x+=8)for(int z=-1024;z<=1024;z+=8)
                if(capWorld.terrain.advancedDivideFieldsAt(x,z).height()==495) saturated++;
            if(saturated>0)throw new AssertionError("Hard clipped summit plateau seed="+capSeed+" columns="+saturated);
        }
        for(long seed:new long[]{8675309,-271828,314159265}) {
            var old=new WorldgenContext(seed,"northern_divide",null,2,2,1);
            var next=new WorldgenContext(seed,"northern_divide",null,2,2,2);
            double minimum=999,maximum=-999,maxStep=0; int high=0,low=0,different=0;
            // H0 measurements deliberately isolate the macro stage from downstream regional work.
            for(int x=-2304;x<=2304;x+=96)for(int z=-2304;z<=2304;z+=96) {
                double h=next.terrain.advancedDivideFieldsAt(x,z).height();
                if(!Double.isFinite(h)||h<65||h>500)throw new AssertionError("Invalid macro height "+h);
                minimum=Math.min(minimum,h);maximum=Math.max(maximum,h);
                if(h>310)high++;if(h<185)low++;
                signatures[index]+=h;
                if(Math.abs(h-old.terrain.baseSampleAt(x,z).preciseElevation())>1)different++;
                maxStep=Math.max(maxStep,Math.abs(h-next.terrain.advancedDivideFieldsAt(x+8,z).height()));
            }
            if(maximum-minimum<170||high<25||low<25||different<100||maxStep>45)
                throw new AssertionError("Macro relief/footprint gate seed="+seed+" range="+(maximum-minimum)+" high="+high+" low="+low+" delta8="+maxStep);
            System.out.println("PASS Divide macro seed="+seed+" min="+minimum+" max="+maximum+" high="+high+" low="+low+" max8="+maxStep);
            index++;
        }
        if(signatures[0]==signatures[1]||signatures[1]==signatures[2])throw new AssertionError("Seed-independent mountains");
    }
}
