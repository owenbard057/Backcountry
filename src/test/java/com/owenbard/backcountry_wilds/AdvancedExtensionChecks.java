package com.owenbard.backcountry_wilds;

import com.google.gson.JsonObject;
import com.owenbard.backcountry_wilds.province.*;
import com.owenbard.backcountry_wilds.province.builtin.NorthernDivideProvince;
import com.owenbard.backcountry_wilds.province.engine.*;
import com.owenbard.backcountry_wilds.terrain.*;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;
import com.owenbard.backcountry_wilds.terrain.engine.*;
import com.owenbard.backcountry_wilds.terrain.fields.FieldContext;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import net.minecraft.resources.Identifier;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Private declarative definitions only: no bootstrap, global registry writes or H1/page builds. */
public final class AdvancedExtensionChecks {
    private static final long[] SEEDS={8675309,-271828,314159265};
    private static final String ORIGINAL_MACRO_SHA="2cbf1f312c565a4557cad14215a81b509b6d06a10109e456a473762150984128";
    private static final ProvinceEngineSettings PLACEMENT=new ProvinceEngineSettings(3700,.25,650);
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static AdvancedTerrainProfile variant() {
        var json=new JsonObject();json.addProperty("recipe","divide");
        json.addProperty("macro_scale",1100);json.addProperty("mountain_mass_scale",850);json.addProperty("ridge_scale",600);
        json.addProperty("secondary_ridge_scale",170);json.addProperty("domain_warp_scale",340);json.addProperty("domain_warp_strength",55);json.addProperty("valley_width",105);
        return AdvancedTerrainProfile.fromJson(json);
    }
    private static ProvinceDefinition clone(ProvinceDefinition original,String id,AdvancedTerrainProfile advanced,TerrainLandform.Factory factory) {
        var t=original.terrain();var terrain=new TerrainProfile(t.elevationRange(),t.roughness(),t.valleyScale(),t.prominenceGoal(),TerrainStyle.NORTHERN_DIVIDE,t.detailProfile(),factory,advanced);
        return new ProvinceDefinition(Identifier.parse("backcountry_wilds:"+id),id,original.identity(),terrain,original.climate(),original.hydrology(),original.vegetation(),original.surfacePalette(),original.features(),ProvincePlacement.BROAD);
    }
    private static ProvinceEngine provinces(long seed,List<ProvinceDefinition> definitions) {
        // Layout0 avoids landmark/H1 surveys. Real placement weights still exercise pure and mixed regions.
        return new ProvinceEngine(seed,definitions,PLACEMENT,0);
    }
    private static TerrainEngine engine(long seed,ProvinceEngine provinces){return new TerrainEngine(seed,provinces,TerrainEngineSettings.alphaDefaults(),2,Map.of());}
    private static AdvancedDivideLandform provider(long seed,AdvancedTerrainProfile profile) {
        var stage=AdvancedDivideLandform.Stage.valueOf(System.getProperty("backcountry_wilds.advancedLayers","FULL").toUpperCase(Locale.ROOT));
        return new AdvancedDivideLandform(seed,profile,stage);
    }
    private static List<int[]> points() {
        List<int[]> result=new ArrayList<>();
        for(int x=-12_000;x<=12_000;x+=384)for(int z:new int[]{-2304,0,2304})result.add(new int[]{x,z});
        for(int origin:new int[]{-1_000_000,1_000_000})for(int x=-4096;x<=4096;x+=512)result.add(new int[]{origin+x,origin-x});
        return result;
    }
    private static AdvancedDivideLandform.Fields oldFields(DivideTerrain.Sample s) {
        return new AdvancedDivideLandform.Fields(s.height(),s.relief(),0,0,s.valley(),0,0,0,s.height());
    }
    private static double[] values(AdvancedDivideLandform.Fields f){return new double[]{f.regionalElevation(),f.mountainEnvelope(),f.primaryRidge(),f.secondaryRidge(),f.valley(),f.cirque(),f.meso(),f.micro(),f.height()};}
    private static AdvancedDivideLandform.Fields expected(int x,int z,List<ProvinceInfluence> influences,
        Map<String,AdvancedDivideLandform> providers,DivideTerrain old,Set<String> custom) {
        double[] sum=new double[9];double total=0;
        for(var w:influences) {
            if(custom.contains(w.province().id().toString()))continue;
            var provider=providers.get(w.province().id().toString());
            var field=provider==null?oldFields(old.macroSampleAt(x,z)):provider.fieldsAt(x,z);
            var components=values(field);total+=w.weight();for(int i=0;i<sum.length;i++)sum[i]+=components[i]*w.weight();
        }
        if(total==0)return oldFields(old.macroSampleAt(x,z));
        for(int i=0;i<sum.length;i++)sum[i]/=total;
        return new AdvancedDivideLandform.Fields(sum[0],sum[1],sum[2],sum[3],sum[4],sum[5],sum[6],sum[7],sum[8]);
    }
    private static void nativeBlend(ProvinceDefinition original,boolean secondEnabled)throws Exception {
        var a=clone(original,"advanced_extension_a",AdvancedTerrainProfile.divide(),null);
        var b=clone(original,"advanced_extension_b",secondEnabled?variant():AdvancedTerrainProfile.disabled(),null);
        for(long seed:SEEDS) {
            var placement=provinces(seed,List.of(a,b));var terrain=engine(seed,placement);var old=new DivideTerrain(placement,false);
            var reference=new HashMap<String,AdvancedDivideLandform>();reference.put(a.id().toString(),provider(seed,a.terrain().advancedProfile()));
            if(secondEnabled)reference.put(b.id().toString(),provider(seed,b.terrain().advancedProfile()));
            int pureA=0,pureB=0,mixed=0,frequencyWitnesses=0;List<AdvancedDivideLandform.Fields> snapshots=new ArrayList<>();
            var coordinates=points();
            for(var point:coordinates) {
                int x=point[0],z=point[1];var influences=placement.weightedInfluencesAt(x,z);
                double weightA=influences.stream().filter(w->w.province()==a).mapToDouble(ProvinceInfluence::weight).sum();
                double weightB=influences.stream().filter(w->w.province()==b).mapToDouble(ProvinceInfluence::weight).sum();
                var actual=terrain.advancedDivideFieldsAt(x,z);snapshots.add(actual);
                check(actual.equals(expected(x,z,influences,reference,old,Set.of())),"Native advanced profiles do not blend independently seed="+seed+" x="+x+" z="+z+" enabledB="+secondEnabled);
                if(weightA==1)pureA++;if(weightB==1){pureB++;if(!secondEnabled)check(Double.doubleToLongBits(actual.height())==Double.doubleToLongBits(old.macroSampleAt(x,z).height()),"Disabled native territory inherits an enabled macro");}
                if(weightA>.1&&weightB>.1) {
                    mixed++;
                    if(secondEnabled&&frequencyWitnesses<12) {
                        var interpolated=interpolatedProfile(a.terrain().advancedProfile(),b.terrain().advancedProfile(),weightB);
                        double wrong=provider(seed,interpolated).fieldsAt(x,z).height();
                        if(Math.abs(wrong-actual.height())>1)frequencyWitnesses++;
                    }
                }
            }
            check(pureA>=5&&pureB>=5&&mixed>=8,"Extension profile placement fixture is vacuous seed="+seed+" pure="+pureA+"/"+pureB+" mixed="+mixed);
            if(secondEnabled)check(frequencyWitnesses>=5,"Profile spectra fixture cannot distinguish sampling from wavelength interpolation");
            var reverse=engine(seed,provinces(seed,List.of(a,b)));
            // Recreate providers, then read the same placement in reversed column order.
            for(int i=coordinates.size()-1;i>=0;i--) {
                var point=coordinates.get(i);var fields=terrain.advancedDivideFieldsAt(point[0],point[1]);check(fields.equals(snapshots.get(i)),"Native profile blend changes on reversed column reads");
                var other=reverse.advancedDivideFieldsAt(point[0],point[1]);
                check(fields.equals(other),"Provider recreation changes native profile geometry");
            }
            check(terrain.regionalStats().builds()==0,"Raw extension test accidentally built regional H1 pages");
            System.out.println("PASS native Divide extension seed="+seed+" enabledB="+secondEnabled+" pure="+pureA+"/"+pureB+" mixed="+mixed+" fixedSpectrumWitnesses="+frequencyWitnesses);
        }
    }
    private static AdvancedTerrainProfile interpolatedProfile(AdvancedTerrainProfile a,AdvancedTerrainProfile b,double weight) {
        var json=new JsonObject();json.addProperty("recipe","divide");
        json.addProperty("macro_scale",a.macroScale()+(b.macroScale()-a.macroScale())*weight);
        json.addProperty("mountain_mass_scale",a.mountainMassScale()+(b.mountainMassScale()-a.mountainMassScale())*weight);
        json.addProperty("ridge_scale",a.ridgeScale()+(b.ridgeScale()-a.ridgeScale())*weight);
        json.addProperty("secondary_ridge_scale",a.secondaryRidgeScale()+(b.secondaryRidgeScale()-a.secondaryRidgeScale())*weight);
        json.addProperty("domain_warp_scale",a.domainWarpScale()+(b.domainWarpScale()-a.domainWarpScale())*weight);
        json.addProperty("domain_warp_strength",a.domainWarpStrength()+(b.domainWarpStrength()-a.domainWarpStrength())*weight);
        json.addProperty("valley_width",a.valleyWidth()+(b.valleyWidth()-a.valleyWidth())*weight);
        return AdvancedTerrainProfile.fromJson(json);
    }
    private static void customReplacement(ProvinceDefinition original) {
        long seed=8675309;var a=clone(original,"advanced_extension_native",AdvancedTerrainProfile.divide(),null);
        var b=clone(original,"advanced_extension_custom",variant(),(actualSeed,placement)->(x,z)->customSample(actualSeed,x));
        var placement=provinces(seed,List.of(a,b));var terrain=engine(seed,placement);var old=new DivideTerrain(placement,false);
        var reference=Map.of(a.id().toString(),provider(seed,a.terrain().advancedProfile()));int mixed=0,pureCustom=0;
        for(var point:points()) {
            int x=point[0],z=point[1];var influences=placement.weightedInfluencesAt(x,z);
            double nativeWeight=influences.stream().filter(w->w.province()==a).mapToDouble(ProvinceInfluence::weight).sum();
            var fields=terrain.advancedDivideFieldsAt(x,z);
            check(fields.equals(expected(x,z,influences,reference,old,Set.of(b.id().toString()))),"Custom factory recipe leaks into the native macro override");
            check(Math.abs(terrain.nativeInfluenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE)-nativeWeight)<1e-12,"Custom factory counts as native Divide terrain");
            if(nativeWeight==0) {
                pureCustom++;var s=terrain.baseSampleAt(x,z);var expected=customSample(seed,x);
                check(Double.doubleToLongBits(s.preciseElevation())==Double.doubleToLongBits(expected.height())&&s.continental()==expected.continental()&&s.valleyFactor()==expected.valley(),"Pure custom provider is replaced by the native macro");
                check(terrain.waterProtectionAt(x,z)==0&&terrain.divideLakeLevelAt(x,z)==-1,"Pure custom provider inherits native water geography");
            }else if(nativeWeight>.1&&nativeWeight<.9) {
                mixed++;
                if(mixed<=8) {
                    double expected=terrain.divide().sampleAt(x,z).height()*nativeWeight+customSample(seed,x).height()*(1-nativeWeight);
                    check(Math.abs(terrain.baseSampleAt(x,z).preciseElevation()-expected)<1e-10,"Custom/native base heights are not blended with their actual weights");
                }
            }
        }
        check(mixed>=8&&pureCustom>=5,"Custom factory transition fixture is vacuous");
        check(terrain.regionalStats().builds()==0,"Custom raw extension test accidentally built H1 pages");
        System.out.println("PASS custom factory excluded from native macro/water; pure="+pureCustom+" mixed="+mixed);
    }
    private static TerrainLandform.Sample customSample(long seed,int x){return new TerrainLandform.Sample(177+Math.floorMod(seed,7)+Math.sin(x/700.0)*3,.37,.23,.19,.11);}
    private static void mixedRawContext(ProvinceDefinition original,boolean custom)throws Exception {
        long seed=8675309;var a=clone(original,"advanced_context_native",AdvancedTerrainProfile.divide(),null);
        var b=clone(original,"advanced_context_other",custom?variant():AdvancedTerrainProfile.disabled(),custom?(s,p)->(x,z)->customSample(s,x):null);
        var placement=provinces(seed,List.of(a,b));var terrain=engine(seed,placement);var old=new DivideTerrain(placement,false);
        var nativeProvider=provider(seed,a.terrain().advancedProfile());
        Method raw=TerrainEngine.class.getDeclaredMethod("rawAdvancedContextAt",int.class,int.class);raw.setAccessible(true);int checked=0;
        for(var point:points()) {
            int x=point[0],z=point[1];var influences=placement.weightedInfluencesAt(x,z);
            double nativeWeight=influences.stream().filter(w->w.province()==a).mapToDouble(ProvinceInfluence::weight).sum();
            if(nativeWeight<=.1||nativeWeight>=.9)continue;
            double otherEnvelope=custom?customSample(seed,x).relief():old.macroSampleAt(x,z).relief();
            double expected=nativeProvider.fieldsAt(x,z).mountainEnvelope()*nativeWeight+otherEnvelope*(1-nativeWeight);
            var context=(FieldContext)raw.invoke(terrain,x,z);
            check(Math.abs(context.mountainEnvelope()-expected)<1e-12,"Raw context double-folds active geometry custom="+custom+" weight="+nativeWeight+" expected="+expected+" actual="+context.mountainEnvelope());
            if(++checked==8)break;
        }
        check(checked==8,"Mixed raw-context fixture is vacuous");check(terrain.regionalStats().builds()==0,"Raw context regression triggered H1 regional pages");
        System.out.println("PASS raw context contributor metadata custom="+custom+" mixed="+checked);
    }
    /** Can run with the frozen alpha9 DivideTerrain first on the classpath: only its private raw sampler is used. */
    public static String originalMacroFingerprint()throws Exception {
        var original=NorthernDivideProvince.create();var disabled=clone(original,"advanced_extension_original",AdvancedTerrainProfile.disabled(),null);
        var digest=MessageDigest.getInstance("SHA-256");Method raw=DivideTerrain.class.getDeclaredMethod("baseAt",int.class,int.class);raw.setAccessible(true);
        for(long seed:SEEDS) {
            var old=new DivideTerrain(provinces(seed,List.of(disabled)),false);
            for(int x:new int[]{-1024,-65,-1,0,1,64,1024,65536})for(int z:new int[]{-65,0,65}) {
                var sample=(DivideTerrain.Sample)raw.invoke(old,x,z);
                String primitives=Double.toHexString(sample.height())+"|"+Double.toHexString(sample.relief())+"|"+Double.toHexString(sample.valley())+"|"+Double.toHexString(sample.basin())+"|"+Double.toHexString(sample.pass())+"|"+sample.lakeLevel()+"|"+sample.majorLake()+"|"+sample.streamLevel()+"|"+sample.waterfall()+"\n";
                digest.update(primitives.getBytes(StandardCharsets.UTF_8));
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
    public static void run()throws Exception {
        var digest=originalMacroFingerprint();check(digest.equals(ORIGINAL_MACRO_SHA),"Disabled original macro differs from frozen alpha9: "+digest);
        System.out.println("PASS frozen alpha9 raw Divide fingerprint samples=72 SHA256="+digest);
        var original=NorthernDivideProvince.create();nativeBlend(original,false);nativeBlend(original,true);customReplacement(original);
        mixedRawContext(original,false);mixedRawContext(original,true);
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0&&args[0].equals("legacy"))System.out.println("ORIGINAL DIVIDE MACRO SHA256="+originalMacroFingerprint());
        else if(args.length>0&&args[0].equals("context")){var original=NorthernDivideProvince.create();mixedRawContext(original,false);mixedRawContext(original,true);}
        else run();
    }
}
