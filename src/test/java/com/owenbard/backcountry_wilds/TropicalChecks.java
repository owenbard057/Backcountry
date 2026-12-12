package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

public final class TropicalChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();run();
    }
    public static void run() {
        check(ProvinceRegistry.all().stream().anyMatch(p->p.id().getPath().equals("tropical_archipelago")),"Tropical Archipelago is not registered");
        craterStructures();
        oceanProvider();
        var replacement=new WorldgenContext(42,"tropical_archipelago",null,2,2,1,java.util.Map.of("backcountry_wilds:tropical_archipelago",(com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform)(x,z)->new com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform.Sample(120,.5,0,1,0)));
        check(replacement.surface.sampleAt(-17,33).water().bedY()>=64,"Replacement tropical provider inherits incompatible descriptors");
        check(com.owenbard.backcountry_wilds.command.ProvinceLocator.find(replacement,0,0,"tropical_archipelago","island").isEmpty(),"Locator invents islands for replacement providers");
        darkVolcanicCoast();
        orderAndTransitions();
        for(long seed:new long[]{8675309,-271828,314159265}) {
            var w=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);
            int sea=0,deep=0,shallows=0,land=0,mountains=0;double low=999,high=-999;
            for(int x=-4096;x<=4096;x+=64)for(int z=-4096;z<=4096;z+=64) {
                int h=w.terrain.elevationAt(x,z);low=Math.min(low,h);high=Math.max(high,h);
                var water=w.hydrology.columnAt(x,z);
                if(h<64){sea++;check(water.wet()&&water.waterY()==64,"Ocean floor is dry / uneven sea");if(h<30)deep++;if(h>=48)shallows++;}
                else {land++;if(h>160)mountains++;check(!water.wet()||water.waterY()>64,"Sea floods island");}
            }
            double ocean=sea/(double)(sea+land);
            check(ocean>.70&&ocean<.94,"Ocean-dominated archipelago fraction: "+ocean);
            check(deep>500&&shallows>100&&mountains>15,"Missing deep/shallow/mountain geography");
            check(low>=8&&high<=340,"Tropical elevation bounds");
            System.out.println("PASS TROPICAL seed="+seed+" ocean="+ocean+" deep="+deep+" shelves="+shallows+" mountains="+mountains+" range="+low+".."+high);
        }
    }
    private static void orderAndTransitions() {
        for(long seed:new long[]{8675309,-271828,314159265}) {
            var first=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);
            var second=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);
            var points=new java.util.ArrayList<int[]>();var values=new java.util.ArrayList<com.owenbard.backcountry_wilds.terrain.engine.TerrainSample>();
            for(int x=-2049;x<=2049;x+=257)for(int z=-2049;z<=2049;z+=257){points.add(new int[]{x,z});values.add(first.terrain.sampleAt(x,z));}
            for(int i=points.size()-1;i>=0;i--){var p=points.get(i);check(values.get(i).equals(second.terrain.sampleAt(p[0],p[1])),"Tropical terrain depends on sampling order / negative edge");}
            var mixed=new WorldgenContext(seed,"all",null,2,2,1);int edges=0;
            for(int x=-12000;x<=12000;x+=256)for(int z=-12000;z<=12000;z+=256) {
                double influence=mixed.terrain.tropicalInfluenceAt(x,z);if(influence<=.05||influence>=.95)continue;edges++;
                double h=mixed.terrain.sampleAt(x,z).preciseElevation();
                check(Math.abs(h-mixed.terrain.sampleAt(x+1,z).preciseElevation())<12&&Math.abs(h-mixed.terrain.sampleAt(x,z+1).preciseElevation())<12,"Tropical/continental transition has a height seam");
            }
            check(edges>50,"Mixed-world tropical transitions were not exercised");
            System.out.println("PASS tropical terrain reverse order="+points.size()+" transition samples="+edges+" seed="+seed);
        }
        var old=new WorldgenContext(42,"all",null,2,1,1);
        check(old.provinces.registeredProvinces().size()==4&&!old.terrain.hasTropicalProvider(),"Old implicit saved set expanded to five provinces");
    }
    private static void darkVolcanicCoast() {
        var w=new WorldgenContext(8675309,"tropical_archipelago",null,2,2,1);
        for(int gx=-3;gx<=3;gx++)for(int gz=-3;gz<=3;gz++) {
            var island=w.terrain.tropical().islandAt(gx,gz);if(!island.volcano())continue;
            int dark=0,pale=0;
            for(int dx=-900;dx<=900;dx+=16)for(int dz=-900;dz<=900;dz+=16) {
                int x=(int)Math.round(island.x())+dx,z=(int)Math.round(island.z())+dz,h=w.terrain.elevationAt(x,z);
                if(h<65||h>74)continue;var top=w.surface.sampleAt(x,z).top();
                if(top.is(net.minecraft.world.level.block.Blocks.BASALT)||top.is(net.minecraft.world.level.block.Blocks.BLACKSTONE))dark++;
                if(top.is(net.minecraft.world.level.block.Blocks.SAND))pale++;
            }
            check(dark>20&&pale>20,"Volcano lacks localized dark coasts mixed with pale beaches: "+dark+"/"+pale);
            System.out.println("PASS mixed volcanic coast dark="+dark+" pale="+pale);return;
        }
        throw new AssertionError("Missing volcanic coast target");
    }
    private static void oceanProvider() {
        var provider=new com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform() {
            public Sample sampleAt(int x,int z){return new Sample(20,.1,0,1,0);}
            public double minimumHeight(int seaLevel){return 8;}
            public int waterPlaneAt(int x,int z){return 72;}
        };
        var w=new WorldgenContext(42,"granite_highlands",null,2,2,1,java.util.Map.of("backcountry_wilds:granite_highlands",provider));
        check(w.terrain.oceanPlaneAt(-17,33)==72&&w.terrain.drainageHeightAt(-17,33)==73,"Definition-bound ocean provider ignored");
        check(w.hydrology.columnAt(-17,33).waterY()==72&&w.terrain.waterProtectionAt(-17,33)==1,"Provider reservoir lacks water or shoreline protection");
        check(w.surface.sampleAt(-17,33).water().waterY()==72,"Generic ocean surface cannot be sampled");
        var stepped=new com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform() {
            public Sample sampleAt(int x,int z){return new Sample(x<0?20:80,.1,0,1,0);}
            public double minimumHeight(int seaLevel){return 8;}
            public int waterPlaneAt(int x,int z){return 72;}
        };
        var bankWorld=new WorldgenContext(42,"granite_highlands",null,2,2,0,java.util.Map.of("backcountry_wilds:granite_highlands",stepped));
        var seal=bankWorld.hydrology.dryBankSealAt(0,33);
        check(seal.contains(25)&&seal.contains(71),"Deep ocean dry-bank seal stops above sea floor: "+seal);
        System.out.println("PASS future ocean provider reservoir, drainage surface and protection");
    }
    private static void craterStructures() {
        var w=new WorldgenContext(8675309,"tropical_archipelago",null,2,2,1);
        try {
            var method=com.owenbard.backcountry_wilds.structure.StructureSuitability.class.getDeclaredMethod("sample",WorldgenContext.class,net.minecraft.world.level.levelgen.structure.BoundingBox.class,com.owenbard.backcountry_wilds.structure.TerrainSuitability.Profile.class,boolean.class,boolean.class);
            method.setAccessible(true);
            var permissive=new com.owenbard.backcountry_wilds.structure.TerrainSuitability.Profile(1000,1e6,100,1,100,100,49);
            for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++) {
                var island=w.terrain.tropical().islandAt(gx,gz);if(!island.volcano())continue;
                int x=(int)Math.round(island.x()),z=(int)Math.round(island.z()),y=w.terrain.lavaPlaneAt(x,z);
                check(y>0,"Volcano has no surface lava");
                var box=new net.minecraft.world.level.levelgen.structure.BoundingBox(x-8,y,z-8,x+8,y+10,z+8);
                var result=(com.owenbard.backcountry_wilds.structure.TerrainSuitability.Result)method.invoke(null,w,box,permissive,false,false);
                check(!result.accepted()&&result.reason().equals("lava"),"Structure validator accepts surface lava: "+result);
                System.out.println("PASS tropical crater rejects structures using authoritative surface lava");return;
            }
            throw new AssertionError("No test volcano");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
}
