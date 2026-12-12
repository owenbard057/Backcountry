package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import java.lang.reflect.Method;
import java.util.*;

/** Distribution checks use accepted production features, never a parallel probability model. */
public final class PalmSpacingChecks {
    private record Anchor(int x,int z) {}
    private record Counts(long seed,int beachSites,int beachPalms,int nearSites,int nearPalms,int palms,int setbackPalms) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();run();}
    public static void run()throws Exception {
        Method feature=TropicalDecorator.class.getDeclaredMethod("feature",int.class,int.class,boolean.class);feature.setAccessible(true);
        List<Counts> surveys=new ArrayList<>();
        for(long seed:new long[]{42,8675309,-271828}) {
            var world=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);var decorator=new TropicalDecorator(world);
            var island=world.terrain.tropical().islandAt(-1,-1);
            if(island.volcano())island=world.terrain.tropical().islandAt(-1,0);
            int mx=(int)Math.round(island.x()),mz=(int)Math.round(island.z());
            int beach=0,beachPalms=0,near=0,nearPalms=0,palms=0,setback=0;
            Map<Anchor,Optional<?>> decisions=new LinkedHashMap<>();
            for(int gx=Math.floorDiv(mx-950,8);gx<=Math.floorDiv(mx+950,8);gx+=2)for(int gz=Math.floorDiv(mz-950,8);gz<=Math.floorDiv(mz+950,8);gz+=2) {
                long hash=Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL^0x70616c6dL);
                int x=gx*8+(int)((hash>>>8)%8),z=gz*8+(int)((hash>>>20)%8);
                // The user's small-islet chains intentionally carry a few shore palms;
                // the setback survey measures the open beaches of the larger islands.
                if(world.terrain.tropical().geographyAt(x,z).smallCay())continue;
                int bed=world.terrain.elevationAt(x,z);if(bed<65||bed>83||world.terrain.slopeAt(x,z)>.88)continue;
                var surface=world.surface.sampleAt(x,z);if(surface.water().wet())continue;
                boolean sand=surface.top().is(Blocks.SAND);int distance=seaDistance(world,x,z);
                if(sand)beach++;if(distance<=16)near++;
                var result=(Optional<?>)feature.invoke(decorator,gx,gz,false);if(sand)decisions.put(new Anchor(gx,gz),result);if(result.isEmpty())continue;
                var accepted=result.get();var palm=accepted.getClass().getDeclaredMethod("palm");palm.setAccessible(true);
                if(!(Boolean)palm.invoke(accepted)){check(!sand,"Beach palm gaps were filled with jungle trees on sand");continue;}
                palms++;if(sand)beachPalms++;if(distance<=16)nearPalms++;if(distance>24)setback++;
                decisions.put(new Anchor(gx,gz),result);
            }
            // Rebuild after cache eviction in the opposite order with a fresh decorator.
            // Both rejected beach gaps and full accepted palm shapes must remain identical.
            var reverse=new TropicalDecorator(world);var anchors=new ArrayList<>(decisions.keySet());Collections.reverse(anchors);
            for(var a:anchors)check(decisions.get(a).equals(feature.invoke(reverse,a.x,a.z,false)),"Palm placement depends on cache/sampling order at "+a);
            var counts=new Counts(seed,beach,beachPalms,near,nearPalms,palms,setback);surveys.add(counts);
            System.out.println("PALM SPACING "+counts+" beachDensity="+beachPalms/(double)beach+" closeDensity="+nearPalms/(double)near+" setbackShare="+setback/(double)palms);
        }
        int beach=0,beachPalms=0,near=0,nearPalms=0,palms=0,setback=0;
        for(var s:surveys){beach+=s.beachSites;beachPalms+=s.beachPalms;near+=s.nearSites;nearPalms+=s.nearPalms;palms+=s.palms;setback+=s.setbackPalms;}
        check(beach>300&&near>150&&palms>20,"Insufficient multi-seed shoreline distribution coverage");
        check(beachPalms/(double)beach<.22,"Beaches still carry the former dense palm population: "+beachPalms/(double)beach);
        check(nearPalms/(double)near<.04,"Palms remain common immediately beside ocean water: "+nearPalms/(double)near);
        check(setback/(double)palms>.65,"Most coastal palms must be farther than 24 blocks back from the sea: "+setback/(double)palms);
        check(beachPalms>=8,"Beach palms disappeared entirely instead of becoming occasional");
        System.out.println("PASS palm spacing: beachDensity="+beachPalms/(double)beach+" nearDensity="+nearPalms/(double)near+" setbackShare="+setback/(double)palms);
    }
    private static int seaDistance(WorldgenContext world,int x,int z) {
        // Measure the accepted sea plane, so an inland fresh stream is never a shoreline.
        for(int distance=4;distance<=48;distance+=4)for(int direction=0;direction<8;direction++) {
            double angle=direction*Math.PI/4;int px=x+(int)Math.round(Math.cos(angle)*distance),pz=z+(int)Math.round(Math.sin(angle)*distance);
            if(world.terrain.oceanPlaneAt(px,pz)==64&&world.terrain.elevationAt(px,pz)<64)return distance;
        }
        return 52;
    }
}
