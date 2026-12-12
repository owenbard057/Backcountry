package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Cascade-only ecology revision: preserve geography, extend greenery and retreat lower snow. */
public final class CascadeLushChecks {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void run(){
        for(long seed:new long[]{42,8675309,-271828}){
            var old=new WorldgenContext(seed,"cascade_wilderness",null,4,6,5);
            var next=new WorldgenContext(seed,"cascade_wilderness",null,4,7,5);
            int lowerOld=0,lowerNext=0,upper=0,gained=0;double oldCanopy=0,newCanopy=0;
            for(int x=-1600;x<=1600;x+=96)for(int z=-1600;z<=1600;z+=96){
                int h=old.terrain.elevationAt(x,z);double slope=old.terrain.slopeAt(x,z);
                check(Double.doubleToLongBits(old.terrain.sampleAt(x,z).preciseElevation())==Double.doubleToLongBits(next.terrain.sampleAt(x,z).preciseElevation()),"Ecology changed Cascade mountain geometry");
                check(Double.doubleToLongBits(slope)==Double.doubleToLongBits(next.terrain.slopeAt(x,z)),"Ecology changed steepness");
                double delta=next.vegetation.alpineEcology().upperLimitAt(x,z)-old.vegetation.alpineEcology().upperLimitAt(x,z);
                check(Math.abs(delta-35)<1e-8,"Cascade forest limit did not rise 35 blocks");
                if(h>=325&&h<370){if(old.surface.snowDepthAt(x,z)>0)lowerOld++;if(next.surface.snowDepthAt(x,z)>0)lowerNext++;}
                if(h>410&&next.surface.snowDepthAt(x,z)>0)upper++;
                if(h>=310&&h<380&&slope<.9){double a=old.vegetation.sampleAt(x,z).canopyDensity(),b=next.vegetation.sampleAt(x,z).canopyDensity();oldCanopy+=a;newCanopy+=b;if(b>a+.025)gained++;}
                if(h>=next.vegetation.alpineEcology().upperLimitAt(x,z))check(next.vegetation.sampleAt(x,z).canopyDensity()==0,"Trees above new local treeline");
            }
            check(lowerNext<=lowerOld*.4&&upper>0,"Lower snow retreat erased upper snow or left lower snow unchanged");
            check(gained>10&&newCanopy>oldCanopy*1.3,"Higher Cascade canopy missing gained="+gained);
            System.out.println("PASS LUSH CASCADE seed="+seed+" lowerSnow="+lowerOld+" -> "+lowerNext+" upperSnow="+upper+" gainedCanopySites="+gained+" canopy="+oldCanopy+" -> "+newCanopy);
        }
        var divide=new WorldgenContext(42,"northern_divide",null,4,7,5);
        check(divide.vegetation.alpineEcology().upperLimitAt(0,0)<=295,"Cascade change raised Divide treeline");
    }
}
