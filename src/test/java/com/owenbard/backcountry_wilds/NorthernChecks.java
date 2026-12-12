package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

final class NorthernChecks {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void placement() {
        check(ProvinceRegistry.all().size()>=3,"Northern province missing");
        var profile=ProvinceRegistry.all().stream().filter(p->p.placement().compact()).findFirst().orElseThrow().placement();
        check(profile.transitionWidth()>=800&&profile.transitionWidth()<=1400,"Northern margins retain obsolete multi-kilometer blending");
        for(long seed:MultiProvinceChecks.SEEDS) {
            var all=new WorldgenContext(seed,"all");
            int pure=0,blended=0;double jump=0;
            for(int z=-72000;z<=72000;z+=1800) {
                double previous=-1;int run=0,longest=0;
                for(int x=-72000;x<=72000;x+=100) {
                    var weights=all.provinces.weightedInfluencesAt(x,z);
                    check(Math.abs(weights.stream().mapToDouble(v->v.weight()).sum()-1)<1e-12,"Unnormalized province map");
                    double n=weights.stream().filter(v->v.province().id().getPath().equals("great_northern_forest")).mapToDouble(v->v.weight()).sum();
                    if(n==1){pure++;run++;}else{longest=Math.max(longest,run);run=0;}
                    if(n>0&&n<1)blended++;
                    if(previous>=0)jump=Math.max(jump,Math.abs(n-previous));previous=n;
                }
                check(longest<180,"Northern interior larger than existing province scale: "+longest*100);
            }
            check(pure>1000&&blended>1000,"Northern interiors/transitions missing "+pure+"/"+blended);
            check(jump<.2,"Northern transition discontinuity "+jump);
            System.out.println("Northern placement seed="+seed+" pure="+pure+" blended="+blended+" jump="+jump);
        }
    }
    static void geography() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"great_northern_forest");
            int wet=0,count=0,islands=0;double total=0;int min=999,max=-999;
            for(int z=-12000;z<=12000;z+=160)for(int x=-12000;x<=12000;x+=160) {
                int h=world.terrain.elevationAt(x,z);min=Math.min(min,h);max=Math.max(max,h);total+=h;count++;
                check(h>=64&&h<=260,"Northern terrain outside eroded upland bounds "+h);
                if(world.hydrology.columnAt(x,z).wet())wet++;
            }
            check(max<250&&total/count<160,"Northern hills too alpine "+max+" mean "+total/count);
            check(wet>count*.10&&wet<count*.55,"Lake country coverage missing/excessive: "+wet+"/"+count);
            var geography=world.provinces.geography();
            int major=0;
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                var region=geography.regionAt(cx,cz);if(!region.majorWater())continue;major++;
                int x=(int)region.x(),z=(int)region.z(),water=0,dry=0;Set<Integer> planes=new HashSet<>();
                for(int dx=-2000;dx<=2000;dx+=80)for(int dz=-1400;dz<=1400;dz+=80) {
                    var w=world.hydrology.columnAt(x+dx,z+dz);
                    if(w.wet()){water++;planes.add(w.waterY());}else dry++;
                }
                check(water>600,"Major freshwater boundary absent "+cx+","+cz+" wet="+water);
                check(planes.size()<8,"Uncontained/stepped major lake "+planes);
                if(dry>15)islands++;
            }
            check(major>5&&islands>3,"Major water/island families missing");
            System.out.println("Northern geography seed="+seed+" height="+min+".."+max+" mean="+total/count+" wet="+wet+"/"+count+" island seas="+islands);
        }
    }
    static void ecology() throws Exception {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"great_northern_forest");
            int dry=0,forest=0,conifer=0,mixed=0,open=0,soil=0;double understory=0;Set<String> floors=new HashSet<>();
            var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(world);
            var giant=decorator.getClass().getDeclaredMethod("groveWeightAt",int.class,int.class);giant.setAccessible(true);
            for(int x=-8192;x<=8192;x+=192)for(int z=-8192;z<=8192;z+=192) {
                var s=world.surface.sampleAt(x,z);if(s.water().wet())continue;dry++;
                var v=s.vegetation();understory+=v.understoryDensity();floors.add(s.top().toString());
                check(v.zone().ordinal()<3&&!s.snow(),"Northern ridge acquired alpine ecology");
                if(v.canopyDensity()>.5)forest++;if(v.canopyDensity()<.3)open++;
                if(v.primarySpeciesShare()>.75)conifer++;if(v.primarySpeciesShare()<.35)mixed++;
                if(s.soilDepth()>0)soil++;
                check((double)giant.invoke(decorator,x,z)==0,"Giant granite grove in Northern forest");
            }
            check(forest>dry*.5&&open>dry*.01,"Forest/clearings missing "+forest+"/"+open+"/"+dry);
            check(conifer>50&&mixed>50,"Uniform northern tree communities "+conifer+"/"+mixed);
            check(understory/dry<.48&&understory/dry>.325,"Understory saturated or absent "+understory/dry);
            check(soil>dry*.7&&floors.size()>=4,"Forest floor diversity absent "+floors);
            System.out.println("Northern ecology seed="+seed+" forest/open="+forest+"/"+open+" communities="+conifer+"/"+mixed+" floor="+floors+" understory="+understory/dry);
        }
    }
    static void order() throws Exception {
        var world=new WorldgenContext(0,"great_northern_forest");
        var first=world.hydrology.columnAt(-16,5);var surface=world.surface.sampleAt(-16,5);
        System.out.println("Northern order initial="+first+" surface="+surface.water());
        for(int x=-512;x<512;x+=3)for(int z=-512;z<512;z+=3)world.surface.sampleAt(x,z);
        var after=world.hydrology.columnAt(-16,5);
        var worker=java.util.concurrent.CompletableFuture.supplyAsync(()->{
            for(int x=-32;x<0;x++)for(int z=-16;z<32;z++)world.surface.sampleAt(x,z);
            return world.hydrology.columnAt(-16,5);
        }).join();
        System.out.println("Northern order after="+after+" worker="+worker+" surface="+world.surface.sampleAt(-16,5).water());
        check(first.equals(after)&&first.equals(worker)&&surface.water().equals(first),"Northern generation-order hydrology mismatch");
    }
    static void shores() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"great_northern_forest");int lakes=0,samples=0;double maxJump=0;
            for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
                var lake=world.terrain.northern().smallLake(cx,cz);if(lake.level()<0)continue;
                var center=world.terrain.northern().sampleAt((int)lake.x(),(int)lake.z());
                if(center.majorLake()||center.lakeLevel()<0)continue;lakes++;
                for(int direction=0;direction<16;direction++) {
                    double a=direction*Math.PI/8,ca=Math.cos(lake.angle()),sa=Math.sin(lake.angle());
                    double dx=Math.cos(a)*lake.rx(),dz=Math.sin(a)*lake.rz();
                    double vx=dx*ca-dz*sa,vz=dx*sa+dz*ca,len=Math.hypot(vx,vz);
                    for(double distance=len*1.05;distance<=len*1.6;distance++) {
                        int x=(int)Math.round(lake.x()+vx*distance/len),z=(int)Math.round(lake.z()+vz*distance/len);
                        var s=world.terrain.northern().sampleAt(x,z);if(s.majorLake())continue;
                        for(int[] d:new int[][]{{1,0},{0,1}}) {
                            var n=world.terrain.northern().sampleAt(x+d[0],z+d[1]);if(n.majorLake())continue;
                            maxJump=Math.max(maxJump,Math.abs(s.height()-n.height()));samples++;
                        }
                    }
                }
            }
            // The old fixed major-lake candidate window clipped outer collars.
            // Check both its former boundary and the safe full envelope in every region.
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                var region=world.provinces.geography().regionAt(cx,cz);if(!region.majorWater())continue;
                for(int edge:new int[]{-5600,-4800,4800,5600})for(int along=-4800;along<=4800;along+=32) {
                    int x=(int)region.x()+edge,z=(int)region.z()+along;
                    maxJump=Math.max(maxJump,Math.abs(world.terrain.northern().sampleAt(x,z).height()-world.terrain.northern().sampleAt(x+1,z).height()));samples++;
                    x=(int)region.x()+along;z=(int)region.z()+edge;
                    maxJump=Math.max(maxJump,Math.abs(world.terrain.northern().sampleAt(x,z).height()-world.terrain.northern().sampleAt(x,z+1).height()));samples++;
                }
            }
            System.out.println("Northern minor shores seed="+seed+" lakes="+lakes+" block-edge samples="+samples+" max jump="+maxJump);
            check(lakes>5&&samples>1000&&maxJump<3,"Small lake shore/envelope creates an abrupt terrain step");
        }
    }
    static void waterContinuity() throws Exception {
        var atlas=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("src/gametest/resources/northern-locations.json"))).getAsJsonArray();
        var cls=com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine.class;
        var node=cls.getDeclaredMethod("node",int.class,int.class);node.setAccessible(true);
        var channel=cls.getDeclaredMethod("channel",node.getReturnType());channel.setAccessible(true);
        var runoff=cls.getDeclaredMethod("runoff",int.class,int.class,int.class);runoff.setAccessible(true);
        var pathClass=channel.getReturnType();var xm=pathClass.getDeclaredMethod("x",double.class);xm.setAccessible(true);
        var zm=pathClass.getDeclaredMethod("z",double.class);zm.setAccessible(true);var level=pathClass.getDeclaredMethod("level",double.class);level.setAccessible(true);
        var sink=node.getReturnType().getDeclaredMethod("sink");sink.setAccessible(true);
        var parentX=node.getReturnType().getDeclaredMethod("parentX");parentX.setAccessible(true);var parentZ=node.getReturnType().getDeclaredMethod("parentZ");parentZ.setAccessible(true);
        for(var item:atlas) {
            var entry=item.getAsJsonObject();long seed=entry.get("seed").getAsLong();var world=new WorldgenContext(seed,"all");
            int rx=0,rz=0;for(var s:entry.getAsJsonArray("sites"))if(s.getAsJsonObject().get("name").getAsString().equals("north-river")){rx=s.getAsJsonObject().get("x").getAsInt();rz=s.getAsJsonObject().get("z").getAsInt();}
            var engine=new com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine(world.terrain,world.hydrology.settings());int reaches=0,dry=0,samples=0;
            search:for(int gx=Math.floorDiv(rx,32)-48;gx<=Math.floorDiv(rx,32)+48;gx++)for(int gz=Math.floorDiv(rz,32)-48;gz<=Math.floorDiv(rz,32)+48;gz++) {
                var n=node.invoke(engine,gx,gz);if((boolean)sink.invoke(n)||(int)runoff.invoke(engine,gx,gz,10)<7||(int)runoff.invoke(engine,(int)parentX.invoke(n),(int)parentZ.invoke(n),10)<7)continue;
                var path=channel.invoke(engine,n);int ax=(int)Math.round((double)xm.invoke(path,0.0)),az=(int)Math.round((double)zm.invoke(path,0.0)),dx=(int)Math.round((double)xm.invoke(path,1.0)),dz=(int)Math.round((double)zm.invoke(path,1.0));
                if(world.surface.northernInfluence(ax,az)<.999||world.surface.northernInfluence(dx,dz)<.999)continue;
                // Closed lake interiors are reservoirs, not surface headwater reaches.
                if(world.terrain.northernLakeLevelAt(ax,az)>=0||world.terrain.northernLakeLevelAt(dx,dz)>=0)continue;
                reaches++;int last=999;
                for(int i=2;i<=30;i+=2){double t=i/32.0;int x=(int)Math.round((double)xm.invoke(path,t)),z=(int)Math.round((double)zm.invoke(path,t));var w=world.hydrology.columnAt(x,z);samples++;if(!w.wet())dry++;int grade=(int)level.invoke(path,t);check(grade<=last,"Northern river grade climbs downstream");last=grade;check(!w.wet()||w.waterY()>w.bedY(),"Invalid Northern water depth");}
                if(reaches==30)break search;
            }
            System.out.println("Northern headwater continuity seed="+seed+" reaches="+reaches+" dry="+dry+"/"+samples);
            check(reaches>=10&&dry==0,"Northern reliable creek crosses dry gaps");
        }
    }

    static void rockSupport() throws Exception {
        var atlas=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("src/gametest/resources/northern-locations.json"))).getAsJsonArray();
        for(var item:atlas) {
            var entry=item.getAsJsonObject();long seed=entry.get("seed").getAsLong();var w=new WorldgenContext(seed,"all");
            var site=java.util.stream.StreamSupport.stream(entry.getAsJsonArray("sites").spliterator(),false)
                .map(v->v.getAsJsonObject()).filter(v->v.get("name").getAsString().equals("north-pale-cliffs")).findFirst().orElseThrow();
            int width=97,x0=site.get("x").getAsInt()-48,z0=site.get("z").getAsInt()-48,max=65,recesses=0;
            int[] beds=new int[width*width];
            for(int x=0;x<width;x++)for(int z=0;z<width;z++) {
                int bed=w.hydrology.columnAt(x0+x,z0+z).bedY();beds[x*width+z]=bed;max=Math.max(max,bed);
                check(!w.surface.cliffRecessAt(x0+x,bed,z0+z),"Northern weathering removes the tree anchor");
            }
            int levels=max-63,plane=width*width;boolean[] solid=new boolean[plane*levels];int[] queue=new int[solid.length];int end=0,start=0;
            for(int x=0;x<width;x++)for(int z=0;z<width;z++)for(int y=64;y<=beds[x*width+z];y++) {
                int p=(y-64)*plane+x*width+z;
                if(w.surface.cliffRecessAt(x0+x,y,z0+z)){recesses++;continue;}
                solid[p]=true;
                if(y==64||x==0||z==0||x==width-1||z==width-1){solid[p]=false;queue[end++]=p;}
            }
            while(start<end) {
                int p=queue[start++],y=p/plane,x=p%plane/width,z=p%width;
                for(int q:new int[]{y>0?p-plane:-1,y<levels-1?p+plane:-1,x>0?p-width:-1,x<width-1?p+width:-1,z>0?p-1:-1,z<width-1?p+1:-1})
                    if(q>=0&&solid[q]){solid[q]=false;queue[end++]=q;}
            }
            int detached=0;for(boolean block:solid)if(block)detached++;
            System.out.println("Northern weathered coast seed="+seed+" recessed="+recesses+" detached="+detached);
            check(recesses>100&&detached==0,"Northern cliff is smooth or has detached rock fragments");
        }
    }

    static void rockIslands() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"great_northern_forest");int islands=0;double jump=0;
            search:for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                var region=world.provinces.geography().regionAt(cx,cz);if(!region.majorWater())continue;
                for(int dx=-2500;dx<=2500;dx+=24)for(int dz=-1800;dz<=1800;dz+=24) {
                    int x=(int)region.x()+dx,z=(int)region.z()+dz;var s=world.terrain.northern().sampleAt(x,z);
                    if(s.rockIsland()<.05)continue;
                    var surface=world.surface.sampleAt(x,z);
                    if(!surface.water().wet()) {islands++;check(surface.soilDepth()==0,"Rock island acquired forest soil");}
                    for(int[] d:new int[][]{{1,0},{0,1}}) {
                        var n=world.terrain.northern().sampleAt(x+d[0],z+d[1]);
                        jump=Math.max(jump,Math.abs(s.height()-n.height()));
                    }
                }
                if(islands>150)break search;
            }
            System.out.println("Northern rock island dry samples seed="+seed+" samples="+islands+" maximum block step="+jump);
            check(islands>10&&jump<4,"Rock islands missing or have abrupt pedestal edges");
        }
    }

    static void coasts() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"great_northern_forest");int headlands=0,woodable=0,faces=0;
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                var region=world.provinces.geography().regionAt(cx,cz);if(!region.majorWater()||!region.paleCoast())continue;
                int plane=88+(int)(region.radiusScale()*7);
                for(int dx=-4200;dx<=4200;dx+=32)for(int dz=-4200;dz<=4200;dz+=32) {
                    int x=(int)region.x()+dx,z=(int)region.z()+dz;var land=world.terrain.northern().sampleAt(x,z);
                    if(!land.paleCoast()||land.shore()<.6)continue;
                    var surface=world.surface.sampleAt(x,z);if(surface.water().wet())continue;
                    if(land.lakeLevel()>=0&&surface.slope()>4&&surface.soilDepth()==0&&surface.top().equals(world.surface.rockAt(x,surface.water().bedY(),z)))faces++;
                    if(surface.water().bedY()>plane+10&&surface.slope()<.2) {
                        headlands++;
                        if(surface.soilDepth()>0&&!surface.top().is(net.minecraft.world.level.block.Blocks.GRAVEL)&&!surface.top().is(net.minecraft.world.level.block.Blocks.SAND))woodable++;
                    }
                }
            }
            System.out.println("Northern rocky coast seed="+seed+" forestable headlands="+woodable+"/"+headlands+" steep gray faces="+faces);
            check(headlands>10&&woodable>headlands*.8,"Pale headlands are covered by an overwide gravel beach");
            check(faces>10,"Rocky coasts lack steep weathered stone faces");
        }
    }

}
