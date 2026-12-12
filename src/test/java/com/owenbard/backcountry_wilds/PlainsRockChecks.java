package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

/** Bounded geographic tests: quiet plains, real bedrock corridors, retained saved maps. */
public final class PlainsRockChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void run()throws Exception {
        check(ProvinceRegistry.all().stream().anyMatch(p->p.id().getPath().equals("meadow_plains")),"Meadow & Plains is not registered");
        for(long seed:new long[]{42,8675309,-271828}) {
            var old=new WorldgenContext(seed,"all",null,2,4,3);
            var mixed=new WorldgenContext(seed,"all",null,3,5,4);
            check(old.provinces.registeredProvinces().size()==5,"New plains changed old implicit saved province sets");
            check(mixed.provinces.registeredProvinces().size()==6&&mixed.provinces.settings().cellSize()==3700,"New map lost compact scale or plains");
            var plains=new WorldgenContext(seed,"meadow_plains",null,3,5,4);
            double canopy=0,ground=0;int n=0,min=999,max=0;
            for(int x=-512;x<=512;x+=64)for(int z=-512;z<=512;z+=64) {
                int h=plains.terrain.elevationAt(x,z);min=Math.min(min,h);max=Math.max(max,h);
                check(h>=66&&h<=165,"Plains became mountainous or submerged: "+h);
                var v=plains.vegetation.sampleAt(x,z);if(!plains.hydrology.columnAt(x,z).wet()){canopy+=v.canopyDensity();ground+=v.understoryDensity();n++;}
            }
            check(canopy/n<.18&&ground/n>.65,"Plains is forest or lacks dense player-scale grass");
            check(max-min>6,"Plains became a flat slab");
            var before=new WorldgenContext(seed,"great_northern_forest",null,2,4,3);
            var north=new WorldgenContext(seed,"great_northern_forest",null,3,5,4);
            int cliffs=0,changed=0;double difference=0;
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++)if(north.terrain.northern().smallLake(cx,cz).pale())cliffs++;
            for(int x=-1024;x<=1024;x+=128)for(int z=-1024;z<=1024;z+=128) {
                double delta=Math.abs(north.terrain.baseSampleAt(x,z).preciseElevation()-before.terrain.baseSampleAt(x,z).preciseElevation());
                if(delta>2)changed++;difference+=delta;
            }
            check(cliffs>0&&changed>25&&difference>250,"Northern rolling shield hills/lakeside headlands remain absent");
            System.out.println("PLAINS/NORTH seed="+seed+" plains="+min+".."+max+" canopy="+canopy/n+" ground="+ground/n+" northernChanged="+changed+" coastalCandidates="+cliffs);
        }
        var type=Class.forName("com.owenbard.backcountry_wilds.terrain.detail.BedrockLandforms");
        var field=type.getConstructor(long.class).newInstance(42L);
        var sample=type.getMethod("sampleAt",int.class,int.class,double.class,double.class,double.class,double.class,TerrainStyle.class);
        double low=0,high=0;int openings=0,rocks=0;
        for(int x=-512;x<=512;x+=8)for(int z=-256;z<=256;z+=8) {
            var a=sample.invoke(field,x,z,160.0,.25,.7,0.0,TerrainStyle.GRANITE_MOUNTAINS);
            var b=sample.invoke(field,x,z,285.0,.25,.7,0.0,TerrainStyle.GRANITE_MOUNTAINS);
            var r=b.getClass().getMethod("relief");var m=b.getClass().getMethod("rock");
            low+=(double)r.invoke(a);high+=(double)r.invoke(b);double rock=(double)m.invoke(b);
            if(rock<.2)openings++;if(rock>.55)rocks++;
            var protectedSample=sample.invoke(field,x,z,285.0,.25,.7,1.0,TerrainStyle.GRANITE_MOUNTAINS);
            check((double)r.invoke(protectedSample)==0,"Bedrock uplift entered protected water envelope");
        }
        check(low>0&&high>low*2&&openings>1000&&rocks>300,"Bedrock lacks increasing upper-slope scale, forest remnants or grassy corridors");
        System.out.println("BEDROCK lower="+low+" upper="+high+" openings="+openings+" rockCores="+rocks);
        for(long salt=0;salt<500;salt++) {
            var stones=com.owenbard.backcountry_wilds.environment.detail.SmallStone.shape(salt);
            check(stones.size()>=3&&stones.size()<=5&&new java.util.HashSet<>(stones).size()==stones.size(),"Loose stone is oversized or repeats blocks");
            check(!stones.contains(new com.owenbard.backcountry_wilds.environment.detail.SmallStone.Offset(1,0,1)),"Loose stone uses a solid square footprint");
        }
        check(com.owenbard.backcountry_wilds.environment.detail.SmallStone.densityFactor(.1,0,0)<.12,"Ordinary non-mountain forests still have excess scattered stones");
        var divide=new WorldgenContext(42,"northern_divide",null,3,5,4);
        for(int x=-512;x<=512;x+=128)for(int z=-512;z<=512;z+=128) {
            var e=divide.vegetation.alpineEcology();double limit=e.upperLimitAt(x,z);
            check(limit<=295&&!e.allowsVegetationAt(x,295,z)&&!e.allowsVegetationAt(x,296,z),"Divide vegetation exceeds Y295");
            check(e.densityFactorAt(x,limit-10,z)<e.densityFactorAt(x,limit-35,z)&&e.densityFactorAt(x,limit-35,z)<e.densityFactorAt(x,limit-70,z),"Subalpine forest fails to thicken downhill");
        }
        System.out.println("PASS 3–5-block loose stones, sparse lowland budget and Y295 Divide growth taper");
    }
}
