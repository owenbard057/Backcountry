package com.owenbard.backcountry_wilds;
import com.google.gson.GsonBuilder;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.nio.file.*;
import java.util.*;

/** Normal-preset, reproducible multi-seed terrain and ecology review sites. */
final class DivideSurvey {
    record Site(String name,int x,int z,double angle,int aimY,int cameraX,int cameraZ,int cameraY) {}
    record Survey(long seed,List<Site> sites) {}
    static void add(Map<String,Site> sites,WorldgenContext w,String name,int x,int z,int y) {
        if(sites.containsKey(name))return;
        if(name.equals("divide-jagged-peaks")) {
            int ox=x,oz=z;
            for(int dx=-192;dx<=192;dx+=16)for(int dz=-192;dz<=192;dz+=16) {
                int nx=ox+dx,nz=oz+dz,h=w.terrain.elevationAt(nx,nz);
                if(h>y&&w.surface.divideInfluence(nx,nz)==1){x=nx;z=nz;y=h;}
            }
        }
        int distance=name.contains("forest")?16:name.contains("meadow")?55:name.contains("tarn")?130:name.contains("lake")?190:200;
        int lift=name.contains("forest")?5:name.contains("meadow")?18:65;
        int cx=x-distance,cz=z-distance/3;
        int cy=Math.max(w.terrain.elevationAt(cx,cz),y)+lift;
        if(name.equals("divide-jagged-peaks")) {
            double lowest=999;
            for(int i=0;i<24;i++) {
                double a=i*Math.PI/12;int nx=x+(int)(Math.cos(a)*320),nz=z+(int)(Math.sin(a)*320);
                double required=Math.max(w.terrain.elevationAt(nx,nz)+24,y-100);
                for(int j=1;j<20;j++) {
                    double t=j/20.0;
                    int bx=(int)Math.round(nx+(x-nx)*t),bz=(int)Math.round(nz+(z-nz)*t);
                    required=Math.max(required,(w.terrain.elevationAt(bx,bz)+6-t*(y+5))/(1-t));
                }
                if(required<lowest){lowest=required;cx=nx;cz=nz;}
            }
            cy=(int)Math.ceil(lowest);
        }
        sites.putIfAbsent(name,new Site(name,x,z,0,y+5,cx,cz,cy));
    }
    static void run() throws Exception {
        var atlas=new ArrayList<Survey>();var report=new StringBuilder();
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"all",null,1,1);var sites=new LinkedHashMap<String,Site>();
            regions:for(int cx=-5;cx<=5;cx++)for(int cz=-5;cz<=5;cz++) {
                var site=w.provinces.regionalSiteAt(cx,cz);if(!site.province().id().getPath().equals("northern_divide"))continue;
                int sx=(int)site.seedX(),sz=(int)site.seedZ();
                for(int dx=-2600;dx<=2600;dx+=128)for(int dz=-2600;dz<=2600;dz+=128) {
                    int x=sx+dx,z=sz+dz;if(w.surface.divideInfluence(x,z)!=1)continue;
                    var d=w.terrain.divide().sampleAt(x,z);int h=w.terrain.elevationAt(x,z);double slope=w.terrain.slopeAt(x,z);
                    if(h>435)add(sites,w,"divide-jagged-peaks",x,z,h);
                    if(h>310&&slope>1.15)add(sites,w,"divide-steep-faces",x,z,h);
                    if(d.valley()>.95&&h<200&&slope<.15)add(sites,w,"divide-glacial-valley",x,z,h);
                    if(d.pass()>.42&&h>300&&h<365)add(sites,w,"divide-pass",x,z,h);
                    if(!sites.containsKey("divide-alpine-meadow")&&h>320&&h<410&&slope<.25) {
                        var s=w.surface.sampleAt(x,z);if(s.soilDepth()>0&&!s.snow()&&!s.water().wet()&&s.vegetation().canopyDensity()<.1)add(sites,w,"divide-alpine-meadow",x,z,h);
                    }
                    if(!sites.containsKey("divide-valley-forest")&&h<220&&slope<.2) {
                        var s=w.surface.sampleAt(x,z);if(s.soilDepth()>0&&s.vegetation().canopyDensity()>.55)add(sites,w,"divide-valley-forest",x,z,h);
                    }
                    if(!sites.containsKey("divide-snowfields")&&h>365&&slope<.4&&w.surface.sampleAt(x,z).snow())add(sites,w,"divide-snowfields",x,z,h);
                }
                if(sites.size()>=7)break regions;
            }
            chains:for(int cx=-16;cx<=16;cx++)for(int cz=-16;cz<=16;cz++) {
                var chain=w.terrain.divide().chainAt(cx,cz);if(chain.basins().isEmpty())continue;
                var upper=chain.basins().getFirst();var lower=chain.basins().getLast();
                add(sites,w,"divide-cirque-tarn",(int)upper.x(),(int)upper.z(),upper.level());
                add(sites,w,"divide-major-lake",(int)lower.x(),(int)lower.z(),lower.level());
                for(var r:chain.route()) {
                    int x=(int)Math.round(r.x()),z=(int)Math.round(r.z());var d=w.terrain.divide().sampleAt(x,z);
                    if(d.streamLevel()>=0)add(sites,w,"divide-lake-chain",x,z,d.streamLevel());
                }
                if(sites.containsKey("divide-lake-chain"))break chains;
            }
            for(int x=-72000;x<=72000;x+=256)for(int z=-72000;z<=72000;z+=1024) {
                double d=w.surface.divideInfluence(x,z);if(d<.35||d>.65)continue;
                for(String name:List.of("granite_highlands","red_canyon_country","great_northern_forest"))if(DivideChecks.weight(w,x,z,name)>.3)
                    add(sites,w,"divide-transition-"+name,x,z,w.terrain.elevationAt(x,z));
            }
            var expected=List.of("divide-jagged-peaks","divide-steep-faces","divide-glacial-valley","divide-pass","divide-alpine-meadow","divide-valley-forest","divide-snowfields","divide-cirque-tarn","divide-major-lake","divide-lake-chain","divide-transition-granite_highlands","divide-transition-red_canyon_country","divide-transition-great_northern_forest");
            for(String name:expected)DivideChecks.check(sites.containsKey(name),"Divide atlas missing "+name+" seed="+seed);
            if(seed==MultiProvinceChecks.SEEDS[0]) {
                redSites:for(int cx=-5;cx<=5;cx++)for(int cz=-5;cz<=5;cz++) {
                    var region=w.provinces.regionalSiteAt(cx,cz);if(!region.province().id().getPath().equals("red_canyon_country"))continue;
                    int sx=(int)region.seedX(),sz=(int)region.seedZ();
                    for(int dx=-4500;dx<=4500;dx+=64)for(int dz=-4500;dz<=4500;dz+=64) {
                        int x=sx+dx,z=sz+dz;if(w.surface.redInfluence(x,z)!=1)continue;
                        if(!sites.containsKey("red-terracotta-cliff")&&w.terrain.slopeAt(x,z)>1.3&&w.terrain.elevationAt(x,z)>140)
                            add(sites,w,"red-terracotta-cliff",x,z,w.terrain.elevationAt(x,z)-20);
                        if(Math.abs(w.terrain.redCanyon().tributaries().majorFieldAt(x,z))<.002) {
                            var water=w.hydrology.columnAt(x,z);
                            if(water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.RIVER)add(sites,w,"red-major-river",x,z,water.waterY());
                        }
                        if(sites.containsKey("red-major-river")&&sites.containsKey("red-terracotta-cliff"))break redSites;
                    }
                }
                for(String name:List.of("red-major-river","red-terracotta-cliff"))DivideChecks.check(sites.containsKey(name),"Missing final review site "+name);
            }
            var ordered=List.copyOf(sites.values());atlas.add(new Survey(seed,ordered));
            report.append("Seed "+seed+"\n");for(var s:ordered)report.append(s.name()+" "+s.x()+","+s.z()+" Y="+s.aimY()+"\n");
            System.out.println("Divide atlas seed="+seed+" sites="+ordered.size());
        }
        Files.writeString(Path.of("src/gametest/resources/divide-locations.json"),new GsonBuilder().setPrettyPrinting().create().toJson(atlas));
        Files.writeString(Path.of("build/reports/worldgen/divide-sites.txt"),report);
    }
}
