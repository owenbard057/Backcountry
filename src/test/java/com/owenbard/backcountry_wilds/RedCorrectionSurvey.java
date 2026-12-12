package com.owenbard.backcountry_wilds;

import com.google.gson.*;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.nio.file.*;
import java.util.*;

/** Disposable actual-preset viewpoints plus untextured regional relief for the correction. */
final class RedCorrectionSurvey {
    record Site(String name,int x,int z,int aimY,int cameraX,int cameraZ,int cameraY) {}
    record Survey(long seed,List<Site> sites) {}
    static void run() throws Exception {
        var input=JsonParser.parseString(Files.readString(Path.of("src/gametest/resources/province-locations.json"))).getAsJsonArray();
        List<Survey> output=new ArrayList<>();Path report=Path.of("build/reports/worldgen/correction");Files.createDirectories(report);
        for(var entry:input) {
            var obj=entry.getAsJsonObject();long seed=obj.get("seed").getAsLong();
            var w=new WorldgenContext(seed,"all",List.of("granite_highlands","red_canyon_country"));
            List<Site> sites=new ArrayList<>();Map<String,int[]> old=new HashMap<>();
            for(var item:obj.getAsJsonArray("sites")) {var s=item.getAsJsonObject();old.put(s.get("name").getAsString(),new int[]{s.get("x").getAsInt(),s.get("z").getAsInt()});}
            for(String name:List.of("granite-mountains","granite-forest","red-desert","red-plateau","red-hoodoo","red-woodland","red-zion","red-badlands","red-slot")) {
                var p=old.get(name);add(w,sites,name,p[0],p[1],-145,-190,45);
                if(name.equals("red-mesa")||name.equals("red-butte")||name.equals("red-hoodoo"))add(w,sites,name+"-near",p[0],p[1],-65,-85,8);
            }
            for(int kind=1;kind<=2;kind++) {
                String name=kind==1?"red-mesa":"red-butte";var p=old.get(name);com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain.Landmark chosen=null;double nearest=Double.MAX_VALUE;
                for(int cx=Math.floorDiv(p[0],2048)-5;cx<=Math.floorDiv(p[0],2048)+5;cx++)for(int cz=Math.floorDiv(p[1],2048)-5;cz<=Math.floorDiv(p[1],2048)+5;cz++) {
                    var f=w.terrain.redCanyon().landmarkAt(cx,cz);double distance=Math.hypot(f.x()-p[0],f.z()-p[1]);
                    if(f.kind()==kind&&Math.min(f.rx(),f.rz())<330&&w.surface.redInfluence(f.x(),f.z())==1&&distance<nearest){chosen=f;nearest=distance;}
                }
                MultiProvinceChecks.check(chosen!=null,"No actual "+name+" near atlas");
                double a=chosen.angle()+Math.PI/2;int dx=(int)Math.round(Math.cos(a)*chosen.rz()*1.3),dz=(int)Math.round(Math.sin(a)*chosen.rz()*1.3);
                add(w,sites,name,chosen.x(),chosen.z(),dx,dz,25);add(w,sites,name+"-near",chosen.x(),chosen.z(),dx,dz,5);
            }
            var canyon=old.get("red-canyon");int x=canyon[0],z=canyon[1];
            int bestX=x,bestZ=z;double relief=0;
            for(int dx=-3072;dx<=3072;dx+=64)for(int dz=-3072;dz<=3072;dz+=64) {
                int px=x+dx,pz=z+dz;var f=w.terrain.redCanyon().sampleAt(px,pz);
                if(w.surface.redInfluence(px,pz)!=1||Math.abs(w.terrain.redCanyon().tributaries().majorFieldAt(px,pz))>.010||f.canyon()<.75)continue;
                double rim=Math.max(Math.max(w.terrain.elevationAt(px+512,pz),w.terrain.elevationAt(px-512,pz)),Math.max(w.terrain.elevationAt(px,pz+512),w.terrain.elevationAt(px,pz-512)))-f.height();
                if(rim>relief){relief=rim;bestX=px;bestZ=pz;}
            }
            MultiProvinceChecks.check(relief>65,"No actual deep canyon in refreshed atlas");x=bestX;z=bestZ;
            add(w,sites,"canyon-floor",x,z,0,0,5);
            add(w,sites,"canyon-rim",x,z,-150,-240,12);
            add(w,sites,"canyon-aerial",x,z,-120,-160,270);
            add(w,sites,"canyon-distance",x,z,-310,-330,50);
            // A distinct linked drainage example, rather than four views of a lucky major trench.
            var network=w.terrain.redCanyon().tributaries();boolean first=false,second=false;
            int cell=com.owenbard.backcountry_wilds.terrain.engine.RedCanyonDrainage.cellSize();
            search:for(int cx=Math.floorDiv(x,cell)-2;cx<=Math.floorDiv(x,cell)+2;cx++)for(int cz=Math.floorDiv(z,cell)-2;cz<=Math.floorDiv(z,cell)+2;cz++)for(var b:network.branchesAt(cx,cz)) {
                int bx=(int)Math.round(b.x(.48)),bz=(int)Math.round(b.z(.48));
                if(w.surface.redInfluence(bx,bz)!=1)continue;
                if(b.order()==1&&!first){add(w,sites,"tributary-floor",bx,bz,-20,-35,6);add(w,sites,"tributary-rim",bx,bz,-150,-150,75);first=true;}
                if(b.order()==2&&!second){add(w,sites,"ravine",bx,bz,-65,-85,35);second=true;}
                if(first&&second)break search;
            }
            MultiProvinceChecks.check(first&&second,"Correction atlas missing linked side canyons");
            int[] river=null;
            water:for(int dx=-3072;dx<=3072;dx+=32)for(int dz=-3072;dz<=3072;dz+=32) {
                int rx=x+dx,rz=z+dz;if(w.surface.redInfluence(rx,rz)!=1||w.terrain.redCanyon().waterSuitabilityAt(rx,rz)<.1)continue;
                var water=w.hydrology.columnAt(rx,rz);if(water.wet()){river=new int[]{rx,rz};break water;}
            }
            // Wet catchments are intentionally regional; look around the historical river if this canyon is dry.
            if(river==null) {var p=old.get("red-river");water:for(int dx=-4096;dx<=4096;dx+=48)for(int dz=-4096;dz<=4096;dz+=48) {
                int rx=p[0]+dx,rz=p[1]+dz;if(w.surface.redInfluence(rx,rz)!=1||w.terrain.redCanyon().waterSuitabilityAt(rx,rz)<.1)continue;
                if(w.hydrology.columnAt(rx,rz).wet()){river=new int[]{rx,rz};break water;}
            }}
            MultiProvinceChecks.check(river!=null,"Correction atlas has no real surviving river");add(w,sites,"river-floor",river[0],river[1],-35,-50,10);
            var g=old.get("transition-to-granite");var r=old.get("transition-to-red");int tx=(g[0]+r[0])/2,tz=(g[1]+r[1])/2;
            double best=1;int mx=tx,mz=tz;
            for(int dx=-2048;dx<=2048;dx+=64)for(int dz=-2048;dz<=2048;dz+=64) {double error=Math.abs(w.surface.redInfluence(tx+dx,tz+dz)-.5);if(error<best){best=error;mx=tx+dx;mz=tz+dz;}}
            MultiProvinceChecks.check(best<.02,"Transition center not found");
            double gx=w.surface.redInfluence(mx+16,mz)-w.surface.redInfluence(mx-16,mz),gz=w.surface.redInfluence(mx,mz+16)-w.surface.redInfluence(mx,mz-16),len=Math.hypot(gx,gz);gx/=len;gz/=len;
            for(int d:new int[]{-500,0,500})add(w,sites,"transition-"+(d+500),mx+(int)Math.round(gx*d),mz+(int)Math.round(gz*d),-120,-150,75);
            StringBuilder heights=new StringBuilder("x,z,height\n");
            for(int dx=-2048;dx<=2048;dx+=16)for(int dz=-2048;dz<=2048;dz+=16)heights.append(x+dx).append(',').append(z+dz).append(',').append(w.terrain.sampleAt(x+dx,z+dz).preciseElevation()).append('\n');
            Files.writeString(report.resolve("relief-"+seed+".csv"),heights);
            output.add(new Survey(seed,sites));System.out.println("Correction atlas seed="+seed+" views="+sites.size()+" river="+Arrays.toString(river));
        }
        String json=new GsonBuilder().setPrettyPrinting().create().toJson(output)+"\n";
        Files.writeString(Path.of("src/gametest/resources/red-correction-locations.json"),json);Files.writeString(report.resolve("locations.json"),json);
    }
    private static void add(WorldgenContext w,List<Site> sites,String name,int x,int z,int dx,int dz,int above) {
        int aim=w.terrain.elevationAt(x,z),cx=x+dx,cz=z+dz;
        int cy=w.terrain.elevationAt(cx,cz)+above;
        if(name.equals("canyon-rim")) {
            // A nearby fractured rim can rise above the exact camera column.
            // Keep the overview above that local wall rather than inside its side.
            for(int ox=-16;ox<=16;ox+=4)for(int oz=-16;oz<=16;oz+=4)
                cy=Math.max(cy,w.terrain.elevationAt(cx+ox,cz+oz)+above);
        }
        if(name.equals("river-floor")) {
            cx=x-8;cz=z-10;var water=w.hydrology.columnAt(x,z);
            aim=water.waterY();cy=Math.max(w.terrain.elevationAt(cx,cz)+4,aim+6);
        }
        if(name.contains("aerial"))cy=Math.max(aim,w.terrain.elevationAt(cx,cz))+above;
        if(dx==0&&dz==0){
            // Face a real canyon wall from its floor, rather than an arbitrary eastward ledge.
            int ox=x,oz=z,best=aim;
            for(int a=0;a<24;a++)for(int radius:new int[]{160,224,288}) {
                int px=ox+(int)Math.round(Math.cos(a*Math.PI/12)*radius),pz=oz+(int)Math.round(Math.sin(a*Math.PI/12)*radius);
                int height=w.terrain.elevationAt(px,pz);
                if(height>best){best=height;x=px;z=pz;aim=height-15;}
            }
        }
        sites.add(new Site(name,x,z,aim,cx,cz,cy));
    }
}
