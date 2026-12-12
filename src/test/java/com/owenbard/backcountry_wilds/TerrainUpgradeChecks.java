package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

/** New-world acceptance lives separately from immutable earlier-version fixtures. */
final class TerrainUpgradeChecks {
    static final List<String> PROVINCES=List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide");
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    static void placement() {
        for(long seed:new long[]{8675309,-271828,314159265,42,-8675309}) {
            var old=new WorldgenContext(seed,"all",PROVINCES,1,1);
            var upgraded=new WorldgenContext(seed,"all",PROVINCES,2,1);
            Set<String> interiors=new HashSet<>();int transitions=0;double jump=0;
            for(int x=-12000;x<=12000;x+=128)for(int z=-12000;z<=12000;z+=128) {
                var weights=upgraded.provinces.weightedInfluencesAt(x,z);
                check(Math.abs(weights.stream().mapToDouble(p->p.weight()).sum()-1)<1e-12,"Weights do not sum to one");
                if(weights.getFirst().weight()>.95)interiors.add(weights.getFirst().province().id().getPath());
                if(weights.size()>1) {
                    transitions++;
                    for(var p:weights)jump=Math.max(jump,Math.abs(p.weight()-upgraded.provinces.weightedInfluencesAt(x+1,z).stream()
                        .filter(q->q.province()==p.province()).mapToDouble(q->q.weight()).sum()));
                }
            }
            check(interiors.containsAll(PROVINCES),"Missing new interiors: "+interiors);
            check(transitions>500&&jump<.012,"Abrupt or missing transitions: "+jump);
            // Legacy layout remains a separately selectable map rather than being silently resized.
            var oldSite=old.provinces.regionalSiteAt(2,3);var newSite=upgraded.provinces.regionalSiteAt(2,3);
            check(Math.hypot(oldSite.seedX()-newSite.seedX(),oldSite.seedZ()-newSite.seedZ())>10000,"New layout never changed");
            System.out.println("Compact layout seed="+seed+" interiors="+interiors+" transitions="+transitions+" one-block jump="+jump);
        }
        ProvinceFootprintSurvey.run();
    }
    static void foundation() throws Exception {
        // Reflection makes the absent feature an explicit assertion instead of a compiler error.
        try {
            Class.forName("com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile");
            Class.forName("com.owenbard.backcountry_wilds.terrain.detail.RegionalTopography");
            WorldgenContext.class.getConstructor(long.class,String.class,List.class,int.class,int.class,int.class);
        }catch(ReflectiveOperationException missing){throw new AssertionError("Shared terrain profiles/topography/revision are missing",missing);}
    }
    static void fracturedRidges() throws Exception {
        Class<?> type;
        try { type=Class.forName("com.owenbard.backcountry_wilds.terrain.detail.FractureField"); }
        catch(ClassNotFoundException missing){throw new AssertionError("Angular intersecting rock-spur field is missing",missing);}
        var constructor=type.getConstructor(long.class);var sample=type.getMethod("sample",double.class,double.class);
        var a=constructor.newInstance(42L);var b=constructor.newInstance(42L);var c=constructor.newInstance(-42L);
        int changes=0,creases=0;double maxJump=0;
        for(int z=-800;z<=800;z+=17)for(int x=-800;x<=800;x+=13) {
            double value=(double)sample.invoke(a,x/240.0,z/240.0);
            check(value>=0&&value<=1&&Double.isFinite(value),"Fracture field out of range");
            check(value==(double)sample.invoke(b,x/240.0,z/240.0),"Fracture field is not seed repeatable");
            if(Math.abs(value-(double)sample.invoke(c,x/240.0,z/240.0))>.05)changes++;
            double left=(double)sample.invoke(a,(x-1)/240.0,z/240.0),right=(double)sample.invoke(a,(x+1)/240.0,z/240.0);
            maxJump=Math.max(maxJump,Math.abs(right-value));
            if(Math.abs(left+right-2*value)>.0005)creases++;
        }
        check(changes>1000&&creases>30,"Missing seed variation or sharply intersecting spurs");
        check(maxJump<.04,"Fracture cell boundaries introduce terrain jumps");
        System.out.println("PASS angular spurs: creases="+creases+" seed variation="+changes+" one-block jump="+maxJump);
    }
    static void morphology() {
        for(long seed:new long[]{8675309,-271828,314159265})for(String province:PROVINCES) {
            var old=new WorldgenContext(seed,province,null,0,1);
            var world=new WorldgenContext(seed,province,null,0,1,1);
            int changed=0,flat=0;double sum=0,max=0,flatMax=0;long start=System.nanoTime();
            for(int x=-2048;x<=2048;x+=64)for(int z=-2048;z<=2048;z+=64) {
                var base=world.terrain.baseSampleAt(x,z);var finalTerrain=world.terrain.sampleAt(x,z);var fields=world.terrain.detailFieldsAt(x,z);
                check(base.equals(old.terrain.sampleAt(x,z)),"Legacy base changed for "+province);
                double delta=finalTerrain.preciseElevation()-base.preciseElevation();sum+=delta*delta;max=Math.max(max,Math.abs(delta));
                if(Math.abs(delta)>.2)changed++;
                if(fields.slope()<.04&&base.valleyFactor()>.8){flat++;flatMax=Math.max(flatMax,Math.abs(delta));}
                check(finalTerrain.elevation()>=65&&finalTerrain.elevation()<=500,"Unsafe final terrain bounds");
                check(Double.isFinite(fields.accumulation())&&fields.accumulation()>=0,"Invalid drainage contribution");
                check(fields.erosion()>=0&&fields.deposition()>=0,"Inverted erosion/deposition");
            }
            System.out.println("Upgraded morphology seed="+seed+" province="+province+" changed="+changed+" rms="+Math.sqrt(sum/4225)+" max="+max+" quietFloor="+flatMax+" flatSamples="+flat+" seconds="+(System.nanoTime()-start)/1e9);
            check(changed>100,"New terrain shaping has no visible effect");check(max<80&&flatMax<8,"Detail destroys silhouettes or quiet floors");
        }
    }
    static void seams() {
        var world=new WorldgenContext(8675309,"all",PROVINCES,2,1,1);double max=0;String at="";
        for(int x=-4096;x<=4096;x+=64)for(int z=-4096;z<=4096;z+=64) {
            var a=world.terrain.detailFieldsAt(x,z);var b=world.terrain.detailFieldsAt(x-1,z);
            double delta=Math.abs((a.finalHeight()-a.baseHeight())-(b.finalHeight()-b.baseHeight()));
            if(delta>max){max=delta;at=x+","+z+" a="+a+" b="+b;}
        }
        System.out.println("Additional detail one-block boundary delta="+max+" at "+at);
        check(max<4,"Shared detail introduces a grid/protection seam at "+at+": "+max);
    }
}
