package com.owenbard.backcountry_wilds;

import com.mojang.serialization.JsonOps;
import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.density.AdvancedDensity;
import com.owenbard.backcountry_wilds.terrain.detail.MountainFaceRelief;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.Version;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.List;

final class UplandProvinceChecks {
    static void run() {
        var version = new Version(1,WorldgenRevisions.LAYOUT,WorldgenRevisions.ENVIRONMENT,WorldgenRevisions.TERRAIN);
        var serialized = Version.CODEC.encodeStart(JsonOps.INSTANCE,version).getOrThrow();
        check(version.equals(Version.CODEC.parse(JsonOps.INSTANCE,serialized).getOrThrow()),"Current chunk stamp did not round trip");
        for (long seed : new long[]{42,8675309,-271828}) {
            var legacy = new WorldgenContext(seed,"all",null,7,9,6);
            check(legacy.provinces.registeredProvinces().size()==8,"Expanded an implicit saved province set");
            var current = new WorldgenContext(seed,"all",null,version.layout(),version.environment(),version.terrain());
            check(current.provinces.registeredProvinces().size()==10,"New provinces missing from current layout");
            var appalachian=com.owenbard.backcountry_wilds.command.ProvinceLocator.find(current,0,0,"appalachian_highlands").orElseThrow();
            int hardwood=0;
            for(int x=-6;x<=6;x+=3)for(int z=-6;z<=6;z+=3) {
                var trees=current.vegetation.sampleAt(appalachian.x()+x,appalachian.z()+z);
                if(trees.primarySpecies()==TreeSpecies.OAK)hardwood++;
            }
            check(hardwood>=20,"Mixed-world Appalachian interior is missing its oak canopy");
            for (String id : List.of("high_plateau","appalachian_highlands")) {
                var world = new WorldgenContext(seed,id,null,version.layout(),version.environment(),version.terrain());
                TerrainStyle style=world.provinces.provinceAt(0,0).terrain().style();
                double incision=new MountainFaceRelief(seed).sampleAt(-33,35,190,1.4,.8,.9,0,style);
                double recess=new AdvancedDensity(seed).mountainSkinDepth(-33,186,35,1.4,.48,12,.7,style);
                check(Double.isFinite(incision)&&incision<=0&&Double.isFinite(recess)&&recess>=0,"Missing upland cliff treatment");
                double min=500,max=64;
                int shelves=0,forested=0;
                for (int x=-1400;x<=1400;x+=64) for (int z=-1400;z<=1400;z+=64) {
                    var sample=world.terrain.baseSampleAt(x,z);
                    double y=sample.preciseElevation();
                    min=Math.min(y,min);
                    max=Math.max(y,max);
                    if(y>165&&Math.abs(y-world.terrain.baseSampleAt(x+16,z).preciseElevation())<3) shelves++;
                    if(y>165)forested++;
                }
                check(max-min>66&&max<300,id+" needs traversable relief: "+min+".."+max);
                if(id.equals("high_plateau"))check(shelves>240,"Missing broad elevated surfaces");
                else check(forested>300,"Missing sustained wooded uplands");
                for(int x=-80;x<=80;x+=40)for(int z=-80;z<=80;z+=40) {
                    var column=world.surface.sampleAt(x,z);
                    check(column.water().bedY()>=64,"Invalid generated upland column");
                    world.surface.cliffRecessAt(x,column.water().bedY()-2,z);
                }
                System.out.printf("UPLAND PASS seed=%d %s elevation=%.1f..%.1f gentleHigh=%d%n",seed,id,min,max,shelves);
            }
        }
    }
    private static void check(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }
}
