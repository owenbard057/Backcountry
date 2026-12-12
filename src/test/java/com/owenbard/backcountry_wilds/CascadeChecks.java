package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;
public final class CascadeChecks {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void run()throws Exception{
        check(com.owenbard.backcountry_wilds.province.ProvinceRegistry.all().stream().anyMatch(p->p.id().getPath().equals("cascade_wilderness")),"Cascade Wilderness is not registered");
        var profile=com.owenbard.backcountry_wilds.province.ProvinceRegistry.all().stream().filter(p->p.id().getPath().equals("cascade_wilderness")).findFirst().orElseThrow().terrain().advancedProfile();
        var nativeRecipe=new com.owenbard.backcountry_wilds.terrain.landforms.CascadeLandform(42,profile);
        check(Math.abs(nativeRecipe.sampleAt(-7735,-128).height()-nativeRecipe.sampleAt(-7734,-128).height())<2,"Dominant massif ownership leaves a crown seam");
        double[] signature=new double[3];int index=0;
        for(long seed:new long[]{42,8675309,-271828}){
            var w=new WorldgenContext(seed,"cascade_wilderness",null,4,6,5);
            double min=999,max=0,step=0;int bases=0,valleys=0;
            for(int x=-2400;x<=2400;x+=96)for(int z=-2400;z<=2400;z+=96){
                var s=w.terrain.baseSampleAt(x,z);double h=s.preciseElevation();min=Math.min(min,h);max=Math.max(max,h);signature[index]+=h;
                if(h>270)bases++;if(h<180)valleys++;
                step=Math.max(step,Math.abs(h-w.terrain.baseSampleAt(x+8,z).preciseElevation()));
            }
            check(max>425&&min<180&&max-min>270&&bases>100&&valleys>100&&step<40,"Cascade prominence/footprint gate seed="+seed+" range="+min+".."+max+" broad="+bases+" valleys="+valleys+" step="+step);
            int forest=0,alpine=0,lakes=0,dark=0,rocks=0,snow=0;double canopy=0,ground=0;
            for(int x=-1600;x<=1600;x+=160)for(int z=-1600;z<=1600;z+=160){
                int h=w.terrain.elevationAt(x,z);check(w.surface.cascadeAt(x,z),"Pure Cascade leaked into another material/biome family");
                if(h<235&&w.terrain.slopeAt(x,z)<.5){var v=w.vegetation.sampleAt(x,z);if(v.canopyDensity()>.1){forest++;canopy+=v.canopyDensity();ground+=v.understoryDensity();}}
                if(h>300){var rock=w.surface.rockAt(x,h,z);rocks++;if(rock.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)||rock.is(net.minecraft.world.level.block.Blocks.COBBLED_DEEPSLATE))dark++;}
                if(h>365&&w.surface.snowDepthAt(x,z)>0)snow++;
                if(h>390){check(w.vegetation.sampleAt(x,z).canopyDensity()==0,"Summit growth exceeds Cascade treeline");alpine++;}
            }
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++){var b=w.terrain.alpineBasins().descriptorAt(cx,cz);if(b.isPresent()){var water=w.hydrology.columnAt(b.get().x(),b.get().z());check(water.wet(),"Cascade tarn did not fill");lakes++;}}
            check(dark>rocks*.5&&snow>0,"Cascade dark geology or terrain snowfields absent dark="+dark+"/"+rocks+" snow="+snow);
            check(forest>10&&canopy/forest>.4&&ground/forest>.45&&alpine>0&&lakes>0,"Cascade ecology/water gate forest="+forest+" canopy="+canopy/Math.max(1,forest)+" ground="+ground/Math.max(1,forest)+" alpine="+alpine+" lakes="+lakes);
            System.out.println("PASS CASCADE seed="+seed+" H0="+min+".."+max+" broad="+bases+" valleys="+valleys+" delta8="+step+" canopy="+canopy/forest+" understory="+ground/forest+" tarns="+lakes+" darkShare="+dark/(double)rocks+" snowFields="+snow);index++;
        }
        check(signature[0]!=signature[1]&&signature[1]!=signature[2],"Cascade ignored world seed");
        var old=new WorldgenContext(42,"all",null,3,5,4);check(old.provinces.registeredProvinces().size()==6,"Older implicit world gained Cascade");
        var next=new WorldgenContext(42,"all",null,4,6,5);check(next.provinces.registeredProvinces().size()==7,"New mixed world lacks Cascade");
    }
    public static void flows()throws Exception{
        var w=new WorldgenContext(42,"cascade_wilderness",null,4,6,5);
        var field=com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);
        var network=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)field.get(w.hydrology);
        int courses=0,wet=0;double max=0;
        for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)for(var course:network.coursesAt(cx,cz)){
            courses++;max=Math.max(max,course.length());int prior=Integer.MAX_VALUE;
            for(var point:course.points()){check(point.level()<=prior,"Cascade drainage runs uphill");prior=point.level();}
            for(int i=0;i<course.points().size();i+=31){var point=course.points().get(i);if(w.hydrology.columnAt((int)Math.round(point.x()),(int)Math.round(point.z())).wet())wet++;}
        }
        check(courses>2&&wet>2&&max>550,"Cascade connected drainage missing courses="+courses+" wet="+wet+" longest="+max);
        System.out.println("PASS CASCADE FLOW courses="+courses+" sampledWet="+wet+" longest="+max);
    }
    public static void atlas()throws Exception{
        var w=new WorldgenContext(42,"cascade_wilderness",null,4,6,5);
        var folder=java.nio.file.Path.of("docs/cascade-evidence");java.nio.file.Files.createDirectories(folder);
        try(var out=java.nio.file.Files.newBufferedWriter(folder.resolve("shape-grid.csv"))){out.write("x,z,height,mountain,valley\n");
            for(int z=-2400;z<=2400;z+=32)for(int x=-2400;x<=2400;x+=32){var s=w.terrain.baseSampleAt(x,z);out.write(x+","+z+","+s.preciseElevation()+","+s.mountainFactor()+","+s.valleyFactor()+"\n");}}
        System.out.println("Cascade H0 shape atlas exported; geometry only, excludes final chunk detail/ecology");
    }

}
