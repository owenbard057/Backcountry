package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.province.engine.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;
/** Climate compatibility, optional grasslands, mandatory buffers and continuous global weights. */
public final class ProvinceAdjacencyChecks {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    private static ProvinceDefinition province(String id){return ProvinceRegistry.all().stream().filter(p->p.id().getPath().equals(id)).findFirst().orElseThrow();}
    private static double plains(List<ProvinceInfluence> values){return values.stream().filter(p->p.province().terrain().style()==TerrainStyle.MEADOW_PLAINS).mapToDouble(ProvinceInfluence::weight).sum();}
    @SuppressWarnings("unchecked") public static void run() throws Exception {
        Class<?> policy;
        try{policy=Class.forName("com.owenbard.backcountry_wilds.province.engine.ProvinceTransitionField");}catch(ClassNotFoundException e){throw new AssertionError("Climate-aware province transition field is missing",e);}
        var compatible=policy.getMethod("compatible",ProvinceDefinition.class,ProvinceDefinition.class);
        var apply=policy.getMethod("apply",int.class,int.class,List.class);
        var red=province("red_canyon_country");var tropical=province("tropical_archipelago");var north=province("great_northern_forest");var divide=province("northern_divide");var cascade=province("cascade_wilderness");
        check((boolean)compatible.invoke(null,red,tropical),"Warm tropical/canyon compatibility missing");
        check((boolean)compatible.invoke(null,north,divide),"Northern forest/Divide compatibility missing");
        check(!(boolean)compatible.invoke(null,red,divide)&&!(boolean)compatible.invoke(null,red,cascade),"Contrasting hot/cold provinces can meet directly");
        for(long seed:new long[]{42,8675309,-271828}){
            var field=policy.getConstructor(long.class,Collection.class).newInstance(seed,ProvinceRegistry.all());
            var rounded=(List<ProvinceInfluence>)apply.invoke(field,0,0,List.of(new ProvinceInfluence(red,.5),new ProvinceInfluence(divide,.2500000000000001),new ProvinceInfluence(cascade,.2500000000000001)));
            for(var w:rounded)check(w.weight()>=0&&w.weight()<=1,"Rounded transition weight escaped the unit interval: "+w.weight());
            int direct=0,optional=0;
            for(int x=-6000;x<=6000;x+=400)for(int z=-6000;z<=6000;z+=400){
                var warm=List.of(new ProvinceInfluence(red,.5),new ProvinceInfluence(tropical,.5));
                var result=(List<ProvinceInfluence>)apply.invoke(field,x,z,warm);double p=plains(result);if(p<.01)direct++;if(p>.4)optional++;
                var contrast=(List<ProvinceInfluence>)apply.invoke(field,x,z,List.of(new ProvinceInfluence(red,.5),new ProvinceInfluence(divide,.5)));
                check(plains(contrast)>.99,"Contrasting border has no open meadow core");
                check(Math.abs(result.stream().mapToDouble(ProvinceInfluence::weight).sum()-1)<1e-12,"Transition weights not normalized");
            }
            check(direct>20&&optional>20,"Compatible borders lack both direct and optional plains transitions");
            var world=new WorldgenContext(seed,"all",null,5,7,5);var old=new WorldgenContext(seed,"all",null,4,7,5);
            for(int gx=-2;gx<=2;gx++)for(int gz=-2;gz<=2;gz++)check(world.provinces.regionalSiteAt(gx,gz).equals(old.provinces.regionalSiteAt(gx,gz)),"Adjacency moved province landmarks");
            int buffers=0,wetChecks=0,dryChecks=0;
            for(int x=-5600;x<=5600;x+=256)for(int z=-5600;z<=5600;z+=256){
                var a=world.provinces.weightedInfluencesAt(x,z);var b=world.provinces.weightedInfluencesAt(x+1,z);
                for(var p:ProvinceRegistry.all()){double wa=a.stream().filter(v->v.province()==p).mapToDouble(ProvinceInfluence::weight).sum();double wb=b.stream().filter(v->v.province()==p).mapToDouble(ProvinceInfluence::weight).sum();check(Math.abs(wa-wb)<.025,"Province transition jumps over one block");}
                check(Math.abs(a.stream().mapToDouble(ProvinceInfluence::weight).sum()-1)<1e-10,"Global transition weights not normalized");
                if(plains(a)>.99){var ecology=world.vegetation.ecology().influencesAt(x,z);check(plains(ecology)>.90,"Mountain forest collar invaded the open buffer");buffers++;
                    var neighbors=world.provinces.underlyingInfluencesAt(x,z);
                    if(plains(neighbors)<.001){double moisture=neighbors.stream().mapToDouble(v->v.weight()*v.province().climate().moisture()).sum();
                        if(moisture>.8&&wetChecks==0){check(world.climate.sampleAt(x,z).moisture()>.7,"Wet transition meadow lost host moisture");wetChecks++;}
                        if(moisture<.39&&dryChecks==0){check(world.climate.sampleAt(x,z).moisture()<.58,"Dry transition plain lost host climate");dryChecks++;}
                    }
                }
            }
            check(buffers>20,"Missing meaningful grassland corridors");
            check(wetChecks>0&&dryChecks>0,"Transition atlas lacks green/dry climate variation");
            System.out.println("PASS ADJACENCY seed="+seed+" compatibleDirect="+direct+" optional="+optional+" openBufferSites="+buffers+" wet/dryInheritance="+wetChecks+"/"+dryChecks);
        }
    }
}
