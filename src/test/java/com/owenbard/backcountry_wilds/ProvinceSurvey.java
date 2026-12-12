package com.owenbard.backcountry_wilds;

import com.google.gson.GsonBuilder;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import java.nio.file.*;
import java.util.*;

/** Development-only atlas/locators. Production contains no commands or forced-province UI. */
final class ProvinceSurvey {
    record Site(String name,int x,int z,double angle,int aimY) {}
    record SeedSites(long seed,List<Site> sites) {}
    static void run() throws Exception {
        List<SeedSites> atlas=new ArrayList<>();StringBuilder report=new StringBuilder();
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"all");Map<String,Site> sites=new LinkedHashMap<>();
            for(int cx=-32;cx<=32;cx++)for(int cz=-32;cz<=32;cz++) {
                var f=world.terrain.redCanyon().landmarkAt(cx,cz);
                if(f.kind()==0||world.surface.redInfluence(f.x(),f.z())!=1)continue;
                String name=f.kind()==1?"red-mesa":f.kind()==2?"red-butte":"red-arch";
                int aim=world.terrain.elevationAt(f.x(),f.z());
                if(f.kind()==3) {
                    var opening=world.terrain.openingAt(f.x(),f.z());
                    if(!opening.present()||world.hydrology.columnAt(f.x(),f.z()).wet())continue;
                    aim=(opening.bottom()+opening.top())/2;
                }
                sites.putIfAbsent(name,new Site(name,f.x(),f.z(),f.angle(),aim));
            }
            int transitionX=0,transitionZ=0;boolean transitionFound=false;
            // Coarse geographic search, then focused local water/slot checks. No per-block atlas.
            for(int x=-64000;x<=64000;x+=256)for(int z=-64000;z<=64000;z+=256) {
                double weight=world.surface.redInfluence(x,z);int h=world.terrain.elevationAt(x,z);
                if(weight==0) {
                    if(h>380)put(sites,"granite-mountains",x,z,h);
                    if(h<160&&world.terrain.slopeAt(x,z)<.25)put(sites,"granite-forest",x,z,h);
                } else if(weight==1) {
                    var f=world.terrain.redCanyon().sampleAt(x,z);
                    if(f.plateau()<.2&&f.canyon()<.2&&f.hoodoo()<.1&&h<135&&world.terrain.slopeAt(x,z)<.10)put(sites,"red-desert",x,z,h);
                    if(f.plateau()>.9&&f.canyon()<.2&&f.mesa()<.1&&f.hoodoo()<.1&&world.terrain.slopeAt(x,z)<.15)put(sites,"red-plateau",x,z,h);
                    if(f.woodland()>.7&&world.terrain.slopeAt(x,z)<.2)put(sites,"red-woodland",x,z,h);
                    if(f.hoodoo()>.85)put(sites,"red-hoodoo",x,z,h);
                    if(f.badlands()>.8)put(sites,"red-badlands",x,z,h);
                    if(f.canyon()>.8&&f.plateau()>.65&&h<130) {
                        int rim=Math.max(Math.max(world.terrain.elevationAt(x+256,z),world.terrain.elevationAt(x-256,z)),
                            Math.max(world.terrain.elevationAt(x,z+256),world.terrain.elevationAt(x,z-256)));
                        if(rim-h>85)put(sites,"red-canyon",x,z,h);
                        if(f.zion()>.6&&rim-h>85)put(sites,"red-zion",x,z,h);
                    }
                    if(f.slot()>.40)put(sites,"red-slot",x,z,h);
                    if(!sites.containsKey("red-river")&&f.canyon()>.4&&f.wash()>.4) {
                        var water=world.hydrology.columnAt(x,z);
                        if(water.type()==WaterFeatureType.RIVER)put(sites,"red-river",x,z,water.waterY());
                    }
                } else if(!transitionFound&&weight>.40&&weight<.60&&h>180) {
                    transitionX=x;transitionZ=z;transitionFound=true;
                }
                if(sites.size()==14&&transitionFound)break;
            }
            MultiProvinceChecks.check(transitionFound,"No transition found for atlas");
            double dx=world.surface.redInfluence(transitionX+128,transitionZ)-world.surface.redInfluence(transitionX-128,transitionZ);
            double dz=world.surface.redInfluence(transitionX,transitionZ+128)-world.surface.redInfluence(transitionX,transitionZ-128);
            double length=Math.hypot(dx,dz);dx/=length;dz/=length;
            Site graniteSide=null,redSide=null;
            for(int distance=0;distance<=8192;distance+=128) {
                int gx=transitionX-(int)Math.round(dx*distance),gz=transitionZ-(int)Math.round(dz*distance);
                int rx=transitionX+(int)Math.round(dx*distance),rz=transitionZ+(int)Math.round(dz*distance);
                if(graniteSide==null&&world.surface.redInfluence(gx,gz)<.20)graniteSide=new Site("transition-to-granite",gx,gz,0,world.terrain.elevationAt(gx,gz));
                if(redSide==null&&world.surface.redInfluence(rx,rz)>.80)redSide=new Site("transition-to-red",rx,rz,0,world.terrain.elevationAt(rx,rz));
                if(graniteSide!=null&&redSide!=null)break;
            }
            MultiProvinceChecks.check(graniteSide!=null&&redSide!=null,"Transition has no reachable two-sided progression");
            sites.put(graniteSide.name,graniteSide);sites.put(redSide.name,redSide);
            String[] expected={"granite-mountains","granite-forest","red-desert","red-canyon","red-slot","red-mesa","red-butte","red-plateau","red-river","red-hoodoo","red-arch","red-woodland","red-zion","red-badlands","transition-to-granite","transition-to-red"};
            for(String name:expected)MultiProvinceChecks.check(sites.containsKey(name),"Atlas missing "+name+" in seed "+seed);
            List<Site> ordered=Arrays.stream(expected).map(sites::get).toList();atlas.add(new SeedSites(seed,ordered));
            report.append("Seed "+seed+"\n");
            for(var site:ordered) {
                report.append(site.name+" "+site.x+","+site.z+" Y="+site.aimY+" red="+world.surface.redInfluence(site.x,site.z)+"\n");
            }
            transitionChecks(world,graniteSide,redSide,report);
            System.out.println("Located all 16 geographic/transition examples for seed "+seed);
        }
        Path output=Path.of("build/reports/worldgen");Files.createDirectories(output);
        String json=new GsonBuilder().setPrettyPrinting().create().toJson(atlas)+"\n";
        Files.writeString(output.resolve("province-locations.json"),json);
        Files.writeString(Path.of("src/gametest/resources/province-locations.json"),json);
        Files.writeString(output.resolve("province-survey.txt"),report);
    }
    private static void put(Map<String,Site> sites,String name,int x,int z,int y){sites.putIfAbsent(name,new Site(name,x,z,0,y));}
    private static void transitionChecks(WorldgenContext world,Site g,Site r,StringBuilder report) {
        double distance=Math.hypot(r.x-g.x,r.z-g.z);MultiProvinceChecks.check(distance>1000,"Transition lacks geographic depth");
        double biggestHeight=0,biggestCanopy=0,biggestSpecies=0,biggestMoisture=0;
        for(int step=0;step<distance;step+=32) {
            double t=step/distance;int x=(int)Math.round(g.x+(r.x-g.x)*t),z=(int)Math.round(g.z+(r.z-g.z)*t);
            var a=world.terrain.sampleAt(x,z);var b=world.terrain.sampleAt(x+1,z);
            double height=Math.abs(a.preciseElevation()-b.preciseElevation());biggestHeight=Math.max(biggestHeight,height);
            var va=world.vegetation.sampleAt(x,z);var vb=world.vegetation.sampleAt(x+1,z);
            if(!world.hydrology.columnAt(x,z).wet()&&!world.hydrology.columnAt(x+1,z).wet()) {
                biggestCanopy=Math.max(biggestCanopy,Math.abs(va.canopyDensity()-vb.canopyDensity()));
                biggestSpecies=Math.max(biggestSpecies,Math.abs(va.primarySpeciesShare()-vb.primarySpeciesShare()));
            }
            biggestMoisture=Math.max(biggestMoisture,Math.abs(world.climate.sampleAt(x,z).moisture()-world.climate.sampleAt(x+1,z).moisture()));
            MultiProvinceChecks.check(height<8,"Abrupt transition terrain step");
        }
        MultiProvinceChecks.check(biggestCanopy<.20&&biggestSpecies<.20&&biggestMoisture<.02,"Hard ecological transition");
        report.append("Transition span="+distance+" max one-block height/canopy/species/moisture="+biggestHeight+"/"+biggestCanopy+"/"+biggestSpecies+"/"+biggestMoisture+"\n");
    }
}
