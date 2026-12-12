package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.detail.*;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.google.gson.JsonParser;
import java.util.*;

final class TerrainProfileChecks {
    static void run() {
        // Future tropical profile: wet, strongly weathered, non-glacial, moderate relief.
        var tropical=TerrainDetailProfile.fromJson(JsonParser.parseString("""
            {"ruggedness":0.5,"erosion_depth":30,"gully_depth":12,"ridge_strength":0.3,"ridge_sharpness":2,
             "cliff_strength":0.5,"talus_strength":0.2,"warp_strength":40,"glacial_influence":0,"rock_resistance":0.4,
             "runoff":0.95,"channel_threshold":20,"deposition":0.6,
             "bands":[{"purpose":"ridge","wavelength":400,"amplitude":10},
                      {"purpose":"weathering","wavelength":120,"amplitude":4},
                      {"purpose":"ledge","wavelength":30,"amplitude":1}]}
            """).getAsJsonObject());
        var quiet=TerrainDetailProfile.quiet();
        var blend=TerrainDetailProfile.blend(List.of(new TerrainDetailProfile.Weighted(tropical,.25),new TerrainDetailProfile.Weighted(quiet,.75)));
        TerrainUpgradeChecks.check(Math.abs(blend.runoff()-.2375)<1e-12&&blend.erosionDepth()==7.5,"Future-profile interpolation wrong");
        var world=new WorldgenContext(42,"granite_highlands",null,0,1,1,Map.of("backcountry_wilds:granite_highlands",
            (TerrainLandform)(x,z)->new TerrainLandform.Sample(180+Math.sin(x/700.0)*30,.5,.4,.2,0)));
        TerrainUpgradeChecks.check(world.terrain.baseSampleAt(0,0).preciseElevation()==180,"Custom landform interface ignored");
        TerrainUpgradeChecks.check(Math.abs(world.terrain.baseSampleAt(700,0).preciseElevation()-(180+Math.sin(1)*30))<1e-12,"Custom landform coordinates changed");
        // Definition-bound factories recreate providers without an injected runtime map.
        var originalDefinition=world.provinces.registeredProvinces().getFirst();
        var profile=new com.owenbard.backcountry_wilds.terrain.TerrainProfile(originalDefinition.terrain().elevationRange(),.5,1,"test",
            originalDefinition.terrain().style(),tropical,(seed,provinces)->(x,z)->new TerrainLandform.Sample(170+Math.floorMod(seed,31)+Math.sin(x/600.0)*12,.5,.4,.2,0));
        var definition=new com.owenbard.backcountry_wilds.province.ProvinceDefinition(originalDefinition.id(),"Future wet upland",originalDefinition.identity(),profile,
            originalDefinition.climate(),originalDefinition.hydrology(),originalDefinition.vegetation(),originalDefinition.surfacePalette(),originalDefinition.features());
        var provinceEngine=new com.owenbard.backcountry_wilds.province.engine.ProvinceEngine(42,List.of(definition),com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings.alphaDefaults());
        var settings=com.owenbard.backcountry_wilds.terrain.engine.TerrainEngineSettings.alphaDefaults();
        var first=new com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine(42,provinceEngine,settings,1,Map.of());
        var reload=new com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine(42,provinceEngine,settings,1,Map.of());
        var other=new com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine(43,provinceEngine,settings,1,Map.of());
        TerrainUpgradeChecks.check(first.baseSampleAt(-601,64).equals(reload.baseSampleAt(-601,64)),"Definition-bound provider changes on reload");
        TerrainUpgradeChecks.check(first.baseSampleAt(0,0).preciseElevation()==181&&other.baseSampleAt(0,0).preciseElevation()==182,"Factory does not bind actual world seed");
        var secondProfile=new com.owenbard.backcountry_wilds.terrain.TerrainProfile(originalDefinition.terrain().elevationRange(),.5,1,"test",
            originalDefinition.terrain().style(),tropical,(seed,provinces)->(x,z)->new TerrainLandform.Sample(210,.9,.8,.7,.6));
        var second=new com.owenbard.backcountry_wilds.province.ProvinceDefinition(net.minecraft.resources.Identifier.parse("backcountry_wilds:future_wet_test"),"Second future upland",originalDefinition.identity(),secondProfile,
            originalDefinition.climate(),originalDefinition.hydrology(),originalDefinition.vegetation(),originalDefinition.surfacePalette(),originalDefinition.features());
        var mixedProvinces=new com.owenbard.backcountry_wilds.province.engine.ProvinceEngine(42,List.of(definition,second),
            new com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings(3700,.25,650),2);
        var mixed=new com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine(42,mixedProvinces,settings,1,Map.of());int transitions=0;
        for(int x=-4096;x<4096;x+=64) {
            var weights=mixedProvinces.weightedInfluencesAt(x,0);if(weights.size()<2)continue;transitions++;
            double weight=weights.stream().filter(p->p.province()==second).mapToDouble(p->p.weight()).sum();
            var s=mixed.baseSampleAt(x,0);
            TerrainUpgradeChecks.check(Math.abs(s.continental()-(.5*(1-weight)+.9*weight))<1e-12
                &&Math.abs(s.valleyFactor()-(.2*(1-weight)+.7*weight))<1e-12,"Custom landform metadata does not follow province blending");
        }
        TerrainUpgradeChecks.check(transitions>5,"Future provider transition was not exercised");
        var nativeRed=new WorldgenContext(42,"red_canyon_country",null,0,1,1).provinces.registeredProvinces().getFirst();
        var nativeMixedProvinces=new com.owenbard.backcountry_wilds.province.engine.ProvinceEngine(42,List.of(nativeRed,second),
            new com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings(3700,.25,650),2);
        var nativeMixed=new com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine(42,nativeMixedProvinces,settings,1,Map.of());int nativeTransitions=0;
        for(int x=-4096;x<4096;x+=64) {
            var weights=nativeMixedProvinces.weightedInfluencesAt(x,0);if(weights.size()<2)continue;nativeTransitions++;
            double custom=weights.stream().filter(p->p.province()==second).mapToDouble(p->p.weight()).sum();
            var s=nativeMixed.baseSampleAt(x,0);var red=nativeMixed.redCanyon().sampleAt(x,0);
            TerrainUpgradeChecks.check(Math.abs(s.continental()-(red.continental()*(1-custom)+.9*custom))<1e-12
                &&Math.abs(s.valleyFactor()-(red.valley()*(1-custom)+.7*custom))<1e-12
                &&Math.abs(s.mountainFactor()-(red.relief()*(1-custom)+.8*custom))<1e-12,
                "Custom/native blend retains unrelated fallback metadata");
        }
        TerrainUpgradeChecks.check(nativeTransitions>5,"Custom/native transition was not exercised");
        for(String family:List.of("great_northern_forest","northern_divide","red_canyon_country")) {
            var customWorld=new WorldgenContext(8675309,family,null,0,1,1,Map.of("backcountry_wilds:"+family,
                (TerrainLandform)(x,z)->new TerrainLandform.Sample(120,.5,0,1,0)));
            for(int x=-2048;x<=2048;x+=256)for(int z=-2048;z<=2048;z+=256) {
                TerrainUpgradeChecks.check(customWorld.terrain.waterProtectionAt(x,z)==0
                    &&customWorld.terrain.northernLakeLevelAt(x,z)==-1&&customWorld.terrain.divideLakeLevelAt(x,z)==-1
                    &&customWorld.terrain.drainageHeightAt(x,z)==120
                    &&customWorld.terrain.openingAt(x,z)==com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain.NO_OPENING,
                    "Custom provider inherits incompatible native water geography: "+family);
            }
        }
        var flatBase=(BaseTopography)(x,z)->120;
        var flat=new TerrainDetailEngine(42,new RegionalTopography(42,flatBase),(x,z)->List.of(new TerrainDetailProfile.Weighted(tropical,1)),TerrainDetailEngine.Layers.FULL);
        var original=world.terrain.baseSampleAt(0,0);var base=new com.owenbard.backcountry_wilds.terrain.engine.TerrainSample(120,.5,0,1,0,original.primaryProvince(),original.secondaryProvince(),1,120);
        var detail=flat.sampleAt(0,0,base,0);
        TerrainUpgradeChecks.check(detail.finalHeight()==120,"Tropical profile roughens a perfectly flat floor");
        System.out.println("PASS future tropical profiles, continuous blends, custom landform hook and quiet flat floors");
    }
}
