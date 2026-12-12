package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedCanyonWallLandform;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;

/** Wall-scale erosion must add substantial broken relief without disturbing the trunk floor. */
public final class AdvancedCanyonWallChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void run(){
        for(long seed:new long[]{8675309,-271828,314159265}){
            var nativeTerrain=new RedCanyonTerrain(seed);
            var recipe=new AdvancedCanyonWallLandform(seed,AdvancedTerrainProfile.red(),nativeTerrain);
            var rebuilt=new AdvancedCanyonWallLandform(seed,AdvancedTerrainProfile.red(),nativeTerrain);
            int changed=0,floors=0;double min=0,max=0,variation=0;
            for(int x=-4096;x<=4096;x+=64)for(int z=-4096;z<=4096;z+=64){
                var nativeSample=nativeTerrain.sampleAt(x,z);var v=recipe.sampleAt(x,z,nativeSample);
                check(v.equals(rebuilt.sampleAt(x,z,nativeSample)),"Canyon wall depends on cache order");
                check(Double.isFinite(v.relief())&&Math.abs(v.relief())<=2*AdvancedTerrainProfile.red().mesoRoughness(),"Unbounded wall geometry");
                if(Math.abs(nativeTerrain.tributaries().majorFieldAt(x,z))<.015){check(v.relief()==0,"Wall geometry enters river floor");floors++;}
                if(Math.abs(v.relief())>5){changed++;min=Math.min(min,v.relief());max=Math.max(max,v.relief());}
                if(Math.abs(v.relief())>1){var near=recipe.sampleAt(x+8,z,nativeTerrain.sampleAt(x+8,z));variation+=Math.abs(near.relief()-v.relief());}
            }
            check(changed>80&&min< -12&&max>6,"Canyon walls remain smooth: changed="+changed+" range="+min+".."+max);
            check(variation>100&&floors>10,"Missing wall-scale variation or protected floors");
            System.out.println("PASS fractured canyon walls seed="+seed+" changed="+changed+" relief="+min+".."+max+" lateralVariation="+variation+" protectedFloors="+floors);
        }
    }
    public static void main(String[] args){run();}
}
