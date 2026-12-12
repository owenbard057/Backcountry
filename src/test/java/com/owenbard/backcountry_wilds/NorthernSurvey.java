package com.owenbard.backcountry_wilds;
import com.google.gson.GsonBuilder;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.nio.file.*;
import java.util.*;

/** Bounded regional atlas for actual new-preset Minecraft render acceptance. */
final class NorthernSurvey {
    record Site(String name,int x,int z,double angle,int aimY,int cameraX,int cameraZ,int cameraY) {
        Site(String name,int x,int z,double angle,int aimY){this(name,x,z,angle,aimY,0,0,0);}
    }
    record Survey(long seed,List<Site> sites) {}
    static void put(Map<String,Site> sites,String name,int x,int z,int y){sites.putIfAbsent(name,new Site(name,x,z,0,y));}
    static void run() throws Exception {
        List<Survey> atlas=new ArrayList<>();StringBuilder report=new StringBuilder();
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"all");var regions=w.provinces.geography();var p=w.provinces.registeredProvinces().stream().filter(d->d.placement().compact()).findFirst().orElseThrow().placement();
            Map<String,Site> sites=new LinkedHashMap<>();
            regions:for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
                var region=regions.regionAt(cx,cz);if(!regions.hosts(region,p))continue;
                int centerX=(int)region.x(),centerZ=(int)region.z();
                if(!region.majorWater())put(sites,"north-inland-forest",centerX,centerZ,w.terrain.elevationAt(centerX,centerZ));
                for(int dx=-6400;dx<=6400;dx+=160)for(int dz=-6400;dz<=6400;dz+=160) {
                    int x=centerX+dx,z=centerZ+dz;double weight=w.surface.northernInfluence(x,z);
                    if(weight!=1)continue;
                    var land=w.terrain.northern().sampleAt(x,z);int h=w.terrain.elevationAt(x,z);
                    if(land.majorLake()&&land.shore()>.45) {
                        double angle=Math.atan2(z-region.z(),x-region.x());var site=new Site("north-inland-sea",x,z,angle,h);
                        if(!land.paleCoast()&&land.shore()>.93&&Math.abs(h-land.shoreLevel())<=5)sites.putIfAbsent(site.name(),site);
                        if(land.paleCoast()&&land.lakeLevel()>=0&&h>land.shoreLevel()+12&&w.terrain.slopeAt(x,z)>4)sites.putIfAbsent("north-pale-cliffs",new Site("north-pale-cliffs",x,z,angle,h));
                        if(!land.paleCoast()&&land.shore()>.88&&w.terrain.slopeAt(x,z)<.12)sites.putIfAbsent("north-gentle-shore",new Site("north-gentle-shore",x,z,angle,95));
                        if(!land.paleCoast()&&w.terrain.slopeAt(x,z)>.18)sites.putIfAbsent("north-rocky-shore",new Site("north-rocky-shore",x,z,angle,95));
                    }
                    if(land.majorLake()&&land.lakeLevel()>0&&h>land.lakeLevel()+2&&!land.paleCoast()&&land.rockIsland()==0) {
                        var islandSurface=w.surface.sampleAt(x,z);
                        if(islandSurface.soilDepth()>0&&islandSurface.vegetation().canopyDensity()>.5&&wetRing(w,x,z))
                            put(sites,"north-forest-islands",x,z,h);
                    }
                    if(land.lakeLevel()>0)continue;
                    var s=w.surface.sampleAt(x,z);var v=s.vegetation();if(s.water().wet()) {
                        if(s.water().type()==WaterFeatureType.RIVER)put(sites,"north-river",x,z,s.water().waterY());
                        if(s.water().waterfall())put(sites,"north-rapids",x,z,s.water().waterY());
                        continue;
                    }
                    if(v.canopyDensity()>.6&&v.primarySpeciesShare()<.35&&s.soilDepth()>0)put(sites,"north-mixed-forest",x,z,h);
                    if(v.canopyDensity()>.6&&v.primarySpeciesShare()>.78&&s.soilDepth()>0)put(sites,"north-conifer-forest",x,z,h);
                    if(s.soilDepth()>0&&v.canopyDensity()>.6)put(sites,"north-forest-floor",x,z,h);
                    if(h>175&&s.slope()>.15&&s.slope()<.5&&v.canopyDensity()>.45)put(sites,"north-ancient-ridge",x,z,h);
                    if(v.canopyDensity()<.25&&s.soilDepth()>0&&s.slope()<.12)put(sites,"north-clearing",x,z,h);
                    if(s.water().bankMoisture()>.25&&s.slope()<.1&&s.soilDepth()>0)put(sites,"north-wetland",x,z,h);
                }
                // Narrow cliff fronts and small islets require a finer atlas than
                // the broad forest search. Sample actual geography, not an old
                // cliff coordinate that may now lie on a tapering shoulder.
                if(region.majorWater()&&(!sites.containsKey("north-pale-cliffs")||!sites.containsKey("north-rock-islands")||!sites.containsKey("north-forest-islands"))) {
                    fine:for(int dx=-4200;dx<=4200;dx+=32)for(int dz=-4200;dz<=4200;dz+=32) {
                        int x=centerX+dx,z=centerZ+dz;
                        if(w.surface.northernInfluence(x,z)!=1)continue;
                        var land=w.terrain.northern().sampleAt(x,z);int h=w.terrain.elevationAt(x,z);
                        double angle=Math.atan2(z-region.z(),x-region.x());
                        if(land.paleCoast()&&land.lakeLevel()>=0&&h>land.shoreLevel()+12&&w.terrain.slopeAt(x,z)>4)
                            sites.putIfAbsent("north-pale-cliffs",new Site("north-pale-cliffs",x,z,angle,h));
                        if(land.majorLake()&&land.rockIsland()>.65&&h>land.shoreLevel()+3&&wetRing(w,x,z))
                            sites.putIfAbsent("north-rock-islands",new Site("north-rock-islands",x,z,angle,h));
                        if(!sites.containsKey("north-forest-islands")&&land.majorLake()&&land.lakeLevel()>0&&h>land.lakeLevel()+2&&!land.paleCoast()&&land.rockIsland()==0) {
                            var islandSurface=w.surface.sampleAt(x,z);
                            if(islandSurface.soilDepth()>0&&islandSurface.vegetation().canopyDensity()>.5&&wetRing(w,x,z))
                                sites.putIfAbsent("north-forest-islands",new Site("north-forest-islands",x,z,angle,h));
                        }
                        if(sites.containsKey("north-pale-cliffs")&&sites.containsKey("north-rock-islands")&&sites.containsKey("north-forest-islands"))break fine;
                    }
                }
                for(int lx=Math.floorDiv(centerX-4000,1800);lx<=Math.floorDiv(centerX+4000,1800);lx++)
                    for(int lz=Math.floorDiv(centerZ-4000,1800);lz<=Math.floorDiv(centerZ+4000,1800);lz++) {
                        var lake=w.terrain.northern().smallLake(lx,lz);if(lake.level()<0)continue;
                        int x=(int)lake.x(),z=(int)lake.z();if(w.surface.northernInfluence(x,z)!=1)continue;
                        var land=w.terrain.northern().sampleAt(x,z);if(land.majorLake()||land.lakeLevel()<0)continue;
                        var water=w.hydrology.columnAt(x,z);if(!water.wet())continue;
                        put(sites,lake.rx()<270?"north-small-lake":"north-long-lake",x,z,water.waterY());
                    }
                for(int dx=-9000;dx<=9000;dx+=320)for(int dz=-9000;dz<=9000;dz+=320) {
                    int x=centerX+dx,z=centerZ+dz;double north=w.surface.northernInfluence(x,z);
                    if(north>.35&&north<.65) {
                        if(w.surface.redInfluence(x,z)>.35)put(sites,"north-transition-red",x,z,w.terrain.elevationAt(x,z));
                        if(w.provinces.influenceAt(x,z,TerrainStyle.GRANITE_MOUNTAINS)>.35)put(sites,"north-transition-granite",x,z,w.terrain.elevationAt(x,z));
                    }
                }
                if(sites.size()>=19)break regions;
            }
            // Preserve an actual interior view of both earlier provinces in the new world.
            var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(w);
            var accepted=decorator.getClass().getDeclaredMethod("acceptedHighPlant",int.class,int.class);accepted.setAccessible(true);
            shrubs:for(int gx=-220;gx<=220;gx++)for(int gz=-220;gz<=220;gz++) {
                var plant=(Optional<?>)accepted.invoke(decorator,gx,gz);if(plant.isEmpty())continue;
                var candidate=plant.get();var type=candidate.getClass();
                var pine=type.getDeclaredMethod("pine");pine.setAccessible(true);if((boolean)pine.invoke(candidate))continue;
                var xm=type.getDeclaredMethod("x");xm.setAccessible(true);var zm=type.getDeclaredMethod("z");zm.setAccessible(true);
                int x=(int)xm.invoke(candidate),z=(int)zm.invoke(candidate);
                if(w.surface.sampleAt(x,z).soilDepth()!=0||w.provinces.influenceAt(x,z,TerrainStyle.GRANITE_MOUNTAINS)!=1)continue;
                put(sites,"granite-rock-shrubs",x,z,w.terrain.elevationAt(x,z));break shrubs;
            }
            for(int x=-64000;x<=64000;x+=1024)for(int z=-64000;z<=64000;z+=1024) {
                if(w.surface.redInfluence(x,z)==1)put(sites,"red-preservation",x,z,w.terrain.elevationAt(x,z));
                if(w.provinces.influenceAt(x,z,TerrainStyle.GRANITE_MOUNTAINS)==1)put(sites,"granite-preservation",x,z,w.terrain.elevationAt(x,z));
                if(sites.containsKey("red-preservation")&&sites.containsKey("granite-preservation"))break;
            }
            String[] expected={"north-mixed-forest","north-conifer-forest","north-forest-floor","north-ancient-ridge","north-clearing","north-small-lake","north-long-lake","north-inland-sea","north-forest-islands","north-rock-islands","north-gentle-shore","north-rocky-shore","north-pale-cliffs","north-wetland","north-river","north-rapids","north-inland-forest","north-transition-granite","north-transition-red","granite-preservation","red-preservation","granite-rock-shrubs"};
            System.out.println("Northern atlas discovered seed="+seed+" "+sites.keySet());
            for(String name:expected)NorthernChecks.check(sites.containsKey(name),"Northern atlas missing "+name+" seed="+seed);
            var ordered=Arrays.stream(expected).map(sites::get).map(site->camera(w,site)).toList();atlas.add(new Survey(seed,ordered));report.append("Seed "+seed+"\n");
            for(var site:ordered)report.append(site.name()+" "+site.x()+","+site.z()+" Y="+site.aimY()+"\n");
            System.out.println("Northern atlas seed="+seed+" sites="+ordered.size());
        }
        Files.writeString(Path.of("src/gametest/resources/northern-locations.json"),new GsonBuilder().setPrettyPrinting().create().toJson(atlas));
        Files.writeString(Path.of("build/reports/worldgen/northern-sites.txt"),report);
    }
    static boolean wetRing(WorldgenContext w,int x,int z) {
        for(int i=0;i<12;i++) {
            double a=i*Math.PI/6;
            if(!w.hydrology.columnAt(x+(int)Math.round(Math.cos(a)*85),z+(int)Math.round(Math.sin(a)*85)).wet())return false;
        }
        return true;
    }
    static Site camera(WorldgenContext w,Site site) {
        String name=site.name();double angle=site.angle();int distance=110,lift=40,aim=site.aimY()+10;
        if(name.contains("inland-sea")) {
            int tx=site.x()-(int)Math.round(Math.cos(angle)*180),tz=site.z()-(int)Math.round(Math.sin(angle)*180);
            int cx=site.x()+(int)Math.round(Math.cos(angle)*60),cz=site.z()+(int)Math.round(Math.sin(angle)*60);
            int plane=w.terrain.northern().sampleAt(site.x(),site.z()).shoreLevel();
            return new Site(name,tx,tz,angle,plane+2,cx,cz,Math.max(plane,w.terrain.elevationAt(cx,cz))+45);
        }
        if(name.contains("shore")||name.contains("cliffs")) {distance=190;lift=40;aim=name.contains("cliffs")?w.terrain.elevationAt(site.x(),site.z())-12:site.aimY()+5;}
        if(name.contains("inland-sea")){distance=220;lift=60;angle+=Math.PI;aim=95;}
        if(name.contains("forest-islands")){distance=200;lift=65;}
        if(name.contains("rock-islands")){distance=85;lift=25;aim=site.aimY()+2;}
        if(name.contains("lake")){distance=240;lift=60;aim=site.aimY()+2;}
        if(name.contains("ridge")||name.contains("transition")||name.contains("preservation")){distance=210;lift=85;}
        if(name.contains("forest-floor")){distance=12;lift=4;aim=site.aimY()+4;}
        if(name.contains("rock-shrubs")){distance=22;lift=12;aim=site.aimY()+2;}
        if(name.contains("river")||name.contains("rapids")||name.contains("wetland")){distance=45;lift=18;aim=site.aimY()+3;}
        int x=site.x()-(int)Math.round(Math.cos(angle)*distance),z=site.z()-(int)Math.round(Math.sin(angle)*distance);
        int y=Math.max(w.hydrology.columnAt(x,z).bedY(),w.hydrology.columnAt(x,z).waterY())+lift;
        return new Site(name,site.x(),site.z(),site.angle(),aim,x,z,y);
    }

}
