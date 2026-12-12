package com.owenbard.backcountry_wilds;

import java.lang.reflect.*;

/** Pure 3D geology gate; real surface/base-column agreement is tested on server separately. */
public final class AdvancedDensityChecks {
    public static void main(String[] args)throws Exception {run();}
    public static void run()throws Exception {
        Class<?> type;
        try {type=Class.forName("com.owenbard.backcountry_wilds.terrain.density.AdvancedDensity");}
        catch(ClassNotFoundException e){throw new AssertionError("Advanced geological density missing",e);}
        var object=type.getConstructor(long.class).newInstance(8675309L);
        var depth=type.getMethod("skinDepth",int.class,int.class,int.class,double.class,double.class,double.class,double.class);
        int changing=0;
        for(int x=-100;x<100;x+=3) {
            double previous=-1;
            for(int y=70;y<400;y+=5) {
                double d=(double)depth.invoke(object,x,y,-33,.8,.75,.4,.85);
                if(!Double.isFinite(d)||d<0||d>5.5)throw new AssertionError("Unbounded 3D skin "+d);
                if(previous>=0&&d!=previous)changing++;previous=d;
                double gentle=(double)depth.invoke(object,x,y,-33,0d,.75,.4,.85);
                if(gentle!=0)throw new AssertionError("Geological recesses in flat country");
            }
        }
        if(changing<100)throw new AssertionError("Density is not genuinely three dimensional");
        System.out.println("PASS advanced 3D geology: bounded, slope-masked, vertically varying original fields");
    }
}
