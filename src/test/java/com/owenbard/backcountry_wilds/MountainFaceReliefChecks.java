package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.detail.MountainFaceRelief;

/** Checks the visible surface incision separately from protected density recesses. */
public final class MountainFaceReliefChecks {
    public static void run() {
        for(long seed:new long[]{0,42,-271828}) {
            var relief=new MountainFaceRelief(seed);double granite=0,divide=0;int cuts=0,gaps=0;
            for(int x=-128;x<=128;x+=2)for(int z=-128;z<=128;z+=2) {
                double a=relief.sampleAt(x,z,330,.85,.9,.8,0,TerrainStyle.GRANITE_MOUNTAINS);
                double b=relief.sampleAt(x,z,330,.85,.9,.8,0,TerrainStyle.NORTHERN_DIVIDE);
                if(a>0||a< -4.01||b>0||b< -9.01)throw new AssertionError("Unbounded face incision");
                if(Math.abs(a-relief.sampleAt(x,z,330,.85,.9,.8,0,TerrainStyle.GRANITE_MOUNTAINS))>1e-12)throw new AssertionError("Unstable face incision");
                if(relief.sampleAt(x,z,150,.15,.9,.8,0,TerrainStyle.NORTHERN_DIVIDE)!=0
                    ||relief.sampleAt(x,z,330,.85,.9,.8,1,TerrainStyle.NORTHERN_DIVIDE)!=0)throw new AssertionError("Quiet terrain/water envelope incised");
                granite+=Math.abs(a);divide+=Math.abs(b);if(b< -1)cuts++;if(b==0)gaps++;
            }
            if(cuts<100||gaps<100||divide<granite*1.3)throw new AssertionError("Face relief lacks distinct joints and intact rock");
            System.out.println("VISIBLE FACE seed="+seed+" deepCutColumns="+cuts+" intactColumns="+gaps+" granite="+granite+" divide="+divide);
        }
        var old=new com.owenbard.backcountry_wilds.worldgen.WorldgenContext(42,"northern_divide",null,2,3,2);
        var next=new com.owenbard.backcountry_wilds.worldgen.WorldgenContext(42,"northern_divide",null,2,4,3);
        int visible=0;
        for(int x=-810;x<=-740;x+=4)for(int z=-807;z<=-737;z+=4) {
            var context=next.terrain.advancedContextAt(x,z);
            double a=old.terrain.sampleAt(x,z).preciseElevation(),b=next.terrain.sampleAt(x,z).preciseElevation();
            if(a>260&&context.slope()>.5&&Math.abs(a-b)>1)visible++;
            if(x==-774&&z==-771)System.out.println("NATURAL FACE CONTEXT "+context+" protection="+next.terrain.waterProtectionAt(x,z));
        }
        System.out.println("NATURAL VISIBLE FACE changed="+visible);
        if(visible<10)throw new AssertionError("Visible joints never reach the naturally generated Divide wall");
    }
}
