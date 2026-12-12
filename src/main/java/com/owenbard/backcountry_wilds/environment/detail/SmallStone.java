package com.owenbard.backcountry_wilds.environment.detail;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.*;
/** Loose stones contain 3–5 blocks, never an authored solid cuboid. */
public final class SmallStone {
    public record Offset(int x,int y,int z){}
    private SmallStone(){}
    public static List<Offset> shape(long salt){
        long h=Hash64.mix(salt);int count=3+(int)((h>>>8)%3);var out=new ArrayList<Offset>();
        out.add(new Offset(0,0,0));out.add(new Offset(1,0,0));out.add(new Offset(0,0,1));
        if(count>=4)out.add((h&1)==0?new Offset(-1,0,0):new Offset(0,1,0));
        if(count==5)out.add((h&2)==0?new Offset(0,0,-1):new Offset(1,1,0));
        return List.copyOf(out);
    }
    public static double densityFactor(double slope,double mountain,double bank){
        return Math.clamp(.08+mountain*.95+Math.max(0,slope-.20)*.7+bank*.75,.08,1.4);
    }
}
