package com.owenbard.backcountry_wilds;

import com.google.gson.JsonParser;
import com.owenbard.backcountry_wilds.terrain.fields.*;
import com.owenbard.backcountry_wilds.terrain.landforms.LandformFields;
import com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import java.util.*;

/** Pure original-landform math and profile validation; no Minecraft bootstrap or world generation. */
public final class AdvancedLandformChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static FieldContext context(double envelope,double valley,double flow,double slope){return new FieldContext(42,105,envelope,.8,.4,valley,.5,.5,slope,.02,.7,.3,flow,.2,.1,.85,.8,.7,.4);}
    public static void main(String[] args){run();}
    public static void run() {
        var divide=AdvancedTerrainProfile.divide();check(divide.enabled()&&divide.mountainMassStrength()>=250,"Divide profile lacks broad mountain amplitude");
        check(!AdvancedTerrainProfile.disabled().enabled(),"Legacy constructor default enables advanced geography");
        for(String invalid:new String[]{"{\"macro_scale\":0}","{\"ridge_sharpness\":-1}","{\"mountain_mass_strength\":1025}","{\"micro_roughness\":50,\"meso_roughness\":2}","{\"geological_resistance\":1.1}","{\"valley_width\":0}","{\"domain_warp_strength\":-1}","{\"landform_weights\":{\"horn\":-0.1}}","{\"landform_weights\":{\"unknown\":1}}"}) {
            boolean failed=false;try{AdvancedTerrainProfile.fromJson(JsonParser.parseString(invalid).getAsJsonObject(),divide);}catch(IllegalArgumentException exception){failed=true;}check(failed,"Invalid profile accepted: "+invalid);
        }
        check(AdvancedTerrainProfile.fromJson(JsonParser.parseString("{}").getAsJsonObject(),divide).equals(divide),"Missing profile fields change defaults");
        var recipeOverride=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"recipe\":\"red\",\"enabled\":false,\"ridge_strength\":77}").getAsJsonObject());
        check(!recipeOverride.enabled()&&recipeOverride.ridgeStrength()==77&&recipeOverride.valleyDepth()==AdvancedTerrainProfile.red().valleyDepth(),"Recipe defaults and explicit overrides are not composed");
        for(String invalid:new String[]{"{\"regional_elevation\":\"NaN\"}","{\"domain_warp_scale\":20,\"domain_warp_strength\":21}","{\"recipe\":\"unknown\"}","{\"enabled\":true,\"landform_weights\":{}}"}) {
            boolean failed=false;try{AdvancedTerrainProfile.fromJson(JsonParser.parseString(invalid).getAsJsonObject(),divide);}catch(IllegalArgumentException exception){failed=true;}check(failed,"Invalid invariant accepted: "+invalid);
        }
        boolean immutable=false;try{divide.weights().put(LandformType.HORN,0.0);}catch(UnsupportedOperationException exception){immutable=true;}check(immutable,"Landform weights are mutable");
        var mountain=context(.9,.05,32,.8);var valley=context(.2,.9,120,.12);var flat=context(0,0,0,0);
        double hierarchy=0,cuts=0;int samples=0;
        for(var type:LandformType.values()) {
            var field=LandformFields.field(type,42,divide);var same=LandformFields.field(type,42,divide);double variation=0;double previous=Double.NaN;
            var habitat=type==LandformType.FLOODPLAIN?valley:mountain;
            for(int i=0;i<240;i++) {
                double x=-13_000_000+i*79.0,z=7_000_000+i*113.0;double value=field.sample(x,z,habitat);
                check(Double.isFinite(value)&&value>=0&&value<=1,"Unbounded/nonfinite "+type+": "+value);
                check(Double.doubleToLongBits(value)==Double.doubleToLongBits(same.sample(x,z,habitat)),"Salted field differs on rebuild: "+type);
                if(Double.isFinite(previous))variation+=Math.abs(value-previous);previous=value;
                check(Math.abs(value-field.sample(x+.001,z,habitat))<.002,"Field discontinuity at far/negative coordinates: "+type);
                if(type==LandformType.PRIMARY_RIDGE)hierarchy+=value;
                if(type==LandformType.GLACIAL_VALLEY)cuts+=field.sample(x,z,valley);
            }
            check(variation>.0001,"Landform has no mathematical variation: "+type);
            samples+=240;
        }
        check(LandformFields.primaryRidge(42,1200,3).sample(-2345,987,flat)==0,"Ridges appear without a mountain envelope");
        check(LandformFields.horn(42,700,4).sample(-2345,987,flat)==0,"Horn appears without mountain geography");
        check(LandformFields.ravine(42,420,55).sample(-2345,987,flat)==0,"Drainage ravine appears without contributing flow");
        check(LandformFields.floodplain(FieldOps.constant(0),.1).sample(0,0,mountain)==0,"Floodplain spreads onto steep mountainsides");
        double vCut=LandformFields.valley(FieldOps.constant(.03),.1).sample(0,0,valley);
        double uCut=LandformFields.glacialValley(FieldOps.constant(.03),.1).sample(0,0,valley);
        check(uCut>vCut+.2,"Glacial trough lacks a wider flat floor than fluvial valley");
        check(LandformFields.valley(FieldOps.constant(.2),.1).sample(0,0,valley)==0&&LandformFields.glacialValley(FieldOps.constant(.2),.1).sample(0,0,valley)==0,"Valley extends beyond its bounded width");
        SurfaceField ramp=(x,z,c)->x;
        var terrace=LandformFields.terrace(ramp);
        double boundary=2.0/7-1;
        check(Math.abs(terrace.sample(boundary-.000001,0,mountain)-terrace.sample(boundary+.000001,0,mountain))<.00001,"Terrace shelf creates a hard terrain seam");
        check(LandformFields.plateau(FieldOps.constant(1)).sample(0,0,mountain)==1&&LandformFields.plateau(FieldOps.constant(-1)).sample(0,0,mountain)==0,"Plateau lacks bounded top and lowland regions");
        check(hierarchy>1&&cuts>1,"Missing connected ridge or glacial valley signals");
        var recipes=List.of(divide,AdvancedTerrainProfile.red(),AdvancedTerrainProfile.granite(),AdvancedTerrainProfile.northern(),AdvancedTerrainProfile.tropical(),AdvancedTerrainProfile.cascade(),AdvancedTerrainProfile.meadow());
        List<Double> means=new ArrayList<>();for(var profile:recipes) {
            var field=LandformFields.recipe(42,profile);double sum=0,min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
            for(int x=-4096;x<=4096;x+=128)for(int z=-4096;z<=4096;z+=128){double h=field.sample(x,z,mountain);check(Double.isFinite(h),"Nonfinite recipe");sum+=h;min=Math.min(min,h);max=Math.max(max,h);}
            means.add(sum/(65*65));check(max-min>1,"Recipe collapses to constant geography");
        }
        check(Math.abs(means.get(0)-means.get(3))>50,"Divide and Northern recipes have indistinguishable relief");
        check(Math.abs(means.get(2)-means.get(6))>40,"Granite and Meadow recipes have indistinguishable relief");
        System.out.println("PASS advanced landforms: "+samples+" bounded deterministic samples; recipe means="+means);
    }
}
