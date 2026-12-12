package com.owenbard.backcountry_wilds;

import com.google.gson.JsonParser;
import com.owenbard.backcountry_wilds.terrain.fields.FieldContext;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedGeologicalRecipe;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import java.util.List;

/** Bounded H1 additions preserve the caller's authoritative native H0 geography. */
public final class AdvancedGeologicalChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static FieldContext context(double accumulation,double exposure,double slope) {
        return new FieldContext(42,105,.75,.7,.4,.55,.65,.7,slope,.02,.6,.8,accumulation,.6,.2,.85,exposure,.65,.6);
    }
    public static void main(String[] args){run();}
    public static void run() {
        var profiles=List.of(AdvancedTerrainProfile.divide(),AdvancedTerrainProfile.red(),AdvancedTerrainProfile.granite(),AdvancedTerrainProfile.northern(),AdvancedTerrainProfile.tropical(),AdvancedTerrainProfile.cascade(),AdvancedTerrainProfile.meadow());
        var exposed=context(96,.9,.65);var dry=context(0,.9,.65);int samples=0;var ranges=new java.util.ArrayList<String>();
        for(var profile:profiles) {
            var recipe=new AdvancedGeologicalRecipe(42,profile);var same=new AdvancedGeologicalRecipe(42,profile);
            double variation=0,microVariation=0,cut=0,min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;double previous=Double.NaN;
            for(int i=0;i<640;i++) {
                double x=-29_900_000+i*47.0,z=29_000_000-i*93.0;
                var value=recipe.sampleAt(x,z,exposed);
                check(Double.isFinite(value.total()),"Nonfinite geological contribution");
                check(Math.abs(value.total())<=2*profile.mesoRoughness()+1e-9,"H1 geological contribution exceeds declared relief budget");
                check(Math.abs(value.micro())<=Math.min(profile.microRoughness(),profile.mesoRoughness()*.25)+1e-9,"Micro detail exceeds smaller geological scale");
                check(value.equals(same.sampleAt(x,z,exposed)),"Recipe rebuild changes far/negative contribution");
                check(Math.abs(value.total()-recipe.sampleAt(x+.001,z,exposed).total())<.01,"Geological detail has a coordinate seam");
                check(recipe.sampleAt(x,z,dry).canyon()==0,"Tributary/gully carving appears without contributing flow");
                check(value.cirque()<=0&&value.canyon()<=0&&value.secondaryRidge()>=0,"Named contributions have wrong geographic sign");
                if(Double.isFinite(previous))variation+=Math.abs(value.meso()-previous);previous=value.meso();
                microVariation+=Math.abs(value.micro());cut+=Math.abs(value.canyon());samples++;
                min=Math.min(min,value.total());max=Math.max(max,value.total());
            }
            check(variation>.1,"Declared recipe produces no meso geography");
            check(microVariation>.1,"Declared recipe produces no micro fractures");
            if(profile.drainageDensity()>.7&&profile.fluvialInfluence()>.7)check(cut>.1,"Fluvial recipe lacks drainage-masked tributaries");
            ranges.add(String.format(java.util.Locale.ROOT,"%.2f..%.2f",min,max));
        }
        var base=AdvancedTerrainProfile.red();
        var zero=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"meso_roughness\":0,\"micro_roughness\":0}").getAsJsonObject(),base);
        check(new AdvancedGeologicalRecipe(42,zero).sampleAt(-200,140,exposed).total()==0,"Zero roughness leaves hidden geological detail");
        check(new AdvancedGeologicalRecipe(42,AdvancedTerrainProfile.disabled()).sampleAt(-200,140,exposed).total()==0,"Disabled profile changes native terrain");
        var small=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"meso_roughness\":5,\"micro_roughness\":0.8}").getAsJsonObject(),base);
        var high=new AdvancedGeologicalRecipe(42,base);var low=new AdvancedGeologicalRecipe(42,small);var otherSeed=new AdvancedGeologicalRecipe(99,base);
        double highMagnitude=0,lowMagnitude=0,seedDifference=0;
        for(int i=0;i<256;i++){double x=i*41,z=-i*57;highMagnitude+=Math.abs(high.sampleAt(x,z,exposed).total());lowMagnitude+=Math.abs(low.sampleAt(x,z,exposed).total());seedDifference+=Math.abs(high.sampleAt(x,z,exposed).total()-otherSeed.sampleAt(x,z,exposed).total());}
        check(lowMagnitude<highMagnitude*.7,"Meso control does not lower effective geometry");
        check(seedDifference>1,"Recipe ignores deterministic world seed");
        var noCuts=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"drainage_density\":0}").getAsJsonObject(),base);
        check(new AdvancedGeologicalRecipe(42,noCuts).sampleAt(0,0,exposed).canyon()==0,"Drainage control is ignored");
        var terraces=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"landform_weights\":{\"terrace\":1},\"micro_roughness\":0}").getAsJsonObject(),base);
        var canyon=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"landform_weights\":{\"canyon\":1},\"micro_roughness\":0}").getAsJsonObject(),base);
        var terraceRecipe=new AdvancedGeologicalRecipe(42,terraces);var canyonRecipe=new AdvancedGeologicalRecipe(42,canyon);
        double weightDifference=0,exposedMicro=0,shelteredMicro=0;
        var sheltered=context(96,0,.65);
        for(int i=0;i<128;i++) {
            double x=i*67,z=-i*43;var t=terraceRecipe.sampleAt(x,z,exposed);var c=canyonRecipe.sampleAt(x,z,exposed);
            check(t.canyon()==0&&t.secondaryRidge()==0&&t.cirque()==0,"A declared shelf-only recipe secretly adds another landform");
            weightDifference+=Math.abs(t.total()-c.total());
            exposedMicro+=Math.abs(high.sampleAt(x,z,exposed).micro());shelteredMicro+=Math.abs(high.sampleAt(x,z,sheltered).micro());
        }
        check(weightDifference>1,"Declared landform weights do not alter geometry");
        check(shelteredMicro<exposedMicro*.6,"Micro fractures do not favor exposed geological faces");
        var floodplain=AdvancedTerrainProfile.fromJson(JsonParser.parseString("{\"landform_weights\":{\"floodplain\":1},\"micro_roughness\":0}").getAsJsonObject(),AdvancedTerrainProfile.meadow());
        var depositional=new AdvancedGeologicalRecipe(42,floodplain);
        double deposition=0;
        for(int i=0;i<128;i++) {
            double x=i*67,z=-i*43;deposition+=depositional.sampleAt(x,z,context(96,.1,.08)).meso();
            check(depositional.sampleAt(x,z,exposed).meso()==0,"Floodplain depositional shelves spread onto steep slopes");
        }
        check(deposition>.1,"Future floodplain-only recipe has no depositional response");
        System.out.println("PASS advanced geological recipes: "+samples+" bounded H1 samples; lower-roughness magnitude="+lowMagnitude+" vs "+highMagnitude+"; recipe ranges="+ranges);
    }
}
