package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;

final class AncientRainforestChecks {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void run() throws Exception {
        for(var version:java.util.List.of(new com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.Version(1,5,7,5),new com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.Version(1,6,8,5))){
            var encoded=com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.Version.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,version).getOrThrow();
            check(com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.Version.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,encoded).getOrThrow().equals(version),"Chunk revision stamp cannot round trip");
        }
        check(ProvinceRegistry.all().stream().anyMatch(p->p.id().getPath().equals("ancient_rainforest")),"Ancient Rainforest is not registered");
        int coastalFalls=0,totalOutlets=0;
        for(long seed:new long[]{8675309,-271828,42}){
            var w=new WorldgenContext(seed,"ancient_rainforest",null,6,8,5);
            int ocean=0,forest=0,cliffs=0;double min=999,max=-999;
            for(int x=-4096;x<=4096;x+=96)for(int z=-4096;z<=4096;z+=96){
                double h=w.terrain.sampleAt(x,z).preciseElevation();min=Math.min(min,h);max=Math.max(max,h);
                if(w.terrain.oceanPlaneAt(x,z)==64)ocean++;
                if(h>75&&h<230)forest++;
                if(h>64&&h<190&&w.terrain.slopeAt(x,z)>1.2)cliffs++;
            }
            check(ocean>200&&forest>500,"Missing rainforest ocean/forest: "+ocean+" / "+forest);
            check(cliffs>10,"Wild coastal cliffs missing: "+cliffs);
            check(max<285&&min<45,"Rainforest acquired alpine terrain or no submerged shelf: "+min+".."+max);
            System.out.println("Rainforest seed="+seed+" ocean="+ocean+" forest="+forest+" cliffs="+cliffs+" elevation="+min+".."+max);
            int[] forestSite=null,coastSite=null,stackSite=null,beachSite=null;
            int beaches=0,pools=0,sandStacks=0;
            for(int x=-2400;x<=2400;x+=32)for(int z=-2400;z<=2400;z+=32){
                var g=w.terrain.rainforest().coastAt(x,z);double h=w.terrain.rainforest().sampleAt(x,z).height();
                if(stackSite==null&&g.stack()>.8&&h>80)stackSite=new int[]{x,z};
                if(coastSite==null&&g.distance()>12&&g.distance()<40&&g.headland()>.7)coastSite=new int[]{x,z};
                if(g.beach()>.8&&g.distance()>20&&g.distance()<180){
                    if(h>64&&h<70&&g.stack()<.1){beaches++;if(beachSite==null)beachSite=new int[]{x,z};}
                    if(h<63.5&&g.tidePool()>.3&&w.terrain.oceanPlaneAt(x,z)==64)pools++;
                    if(g.stack()>.6&&h>75)sandStacks++;
                }
                if(forestSite==null&&g.distance()>300&&g.distance()<900&&h>80&&h<180&&w.terrain.slopeAt(x,z)<.2){var s=w.surface.sampleAt(x,z);if(!s.water().wet()&&s.soilDepth()>0&&s.vegetation().canopyDensity()>.65)forestSite=new int[]{x,z};}
            }
            check(forestSite!=null&&coastSite!=null&&stackSite!=null,"Forest, cliff or stack scene missing");
            check(beaches>10&&pools>3&&sandStacks>0,"Missing sandy coves, inland tide pools or beach stacks: "+beaches+" / "+pools+" / "+sandStacks);
            System.out.println("RAINFOREST BEACH seed="+seed+" sand="+beaches+" tidePools="+pools+" sandStacks="+sandStacks+" site="+java.util.Arrays.toString(beachSite));
            check(w.environmentalDetails.library().profiles().containsKey("ancient_rainforest"),"Rainforest detail pools missing");
            var old=new WorldgenContext(seed,"all",null,5,7,5);check(old.provinces.registeredProvinces().size()==7,"Legacy implicit set changed");
            var mixed=new WorldgenContext(seed,"all",null,6,8,5);check(mixed.provinces.registeredProvinces().size()==8,"New mixed set missing rainforest");int paired=0;
            for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++){var a=mixed.provinces.regionalSiteAt(gx,gz);if(a.province().id().getPath().equals("ancient_rainforest")){check(mixed.provinces.regionalSiteAt(gx+1,gz).province().id().getPath().equals("cascade_wilderness"),"Rainforest not backed by Cascade");paired++;}}
            check(paired>10,"Coastal companion placement too rare");
            double size=mixed.provinces.settings().cellSize();
            for(int boundary=-4;boundary<=4;boundary++)for(int offset=-3;offset<=3;offset++){
                int x=(int)(boundary*size),z=(int)(offset*size+117);
                double a=mixed.terrain.rainforest().coastAt(x-1,z).distance(),b=mixed.terrain.rainforest().coastAt(x+1,z).distance();
                check(Math.abs(a-b)<20,"Coast reveals cache region boundary");
            }
            var points=new java.util.ArrayList<int[]>();for(int i=0;i<96;i++)points.add(new int[]{-4096+i*97,-3333+i*47});
            var values=points.stream().map(p->w.terrain.rainforest().coastAt(p[0],p[1])).toList();
            try(var workers=java.util.concurrent.Executors.newFixedThreadPool(4)){
                var tasks=new java.util.ArrayList<java.util.concurrent.Future<com.owenbard.backcountry_wilds.terrain.landforms.AncientRainforestLandform.Coast>>();
                for(int i=points.size()-1;i>=0;i--){var p=points.get(i);tasks.add(workers.submit(()->w.terrain.rainforest().coastAt(p[0],p[1])));}
                for(int i=0;i<tasks.size();i++)check(tasks.get(i).get().equals(values.get(values.size()-1-i)),"Coast changed under reversed parallel sampling");
            }
            var folder=java.nio.file.Path.of("docs/release-120-evidence");java.nio.file.Files.createDirectories(folder);
            java.nio.file.Files.writeString(folder.resolve("sites-"+seed+".json"),new com.google.gson.Gson().toJson(java.util.Map.of("forest",forestSite,"coast",coastSite,"stack",stackSite,"beach",beachSite)));
            var field=com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);
            var network=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)field.get(w.hydrology);int courses=0,wet=0,falls=0;double longest=0;
            int cx=Math.floorDiv(forestSite[0],2048),cz=Math.floorDiv(forestSite[1],2048);int outlets=0,maxDrop=0;
            for(int ax=-1;ax<=1;ax++)for(int az=-1;az<=1;az++)for(var course:network.coursesAt(cx+ax,cz+az)){
                courses++;longest=Math.max(longest,course.length());int previous=999;
                for(var point:course.points()){check(point.level()<=previous,"Rainforest water runs uphill");if(previous!=999)maxDrop=Math.max(maxDrop,previous-point.level());previous=point.level();}
                var terminal=course.points().getLast();if(w.terrain.oceanPlaneAt((int)terminal.x(),(int)terminal.z())==64)outlets++;
                for(int i=1;i<course.points().size();i++){
                    var a=course.points().get(i-1);var b=course.points().get(i);if(a.level()-b.level()<=3)continue;
                    int x=(int)Math.round((a.x()+b.x())/2),z=(int)Math.round((a.z()+b.z())/2);
                    var water=w.hydrology.columnAt(x,z);if(w.terrain.rainforest().coastAt(x,z).distance()<200&&water.wet()&&water.waterfall())coastalFalls++;
                }
                for(int i=0;i<course.points().size();i+=17){var p=course.points().get(i);var water=w.hydrology.columnAt((int)Math.round(p.x()),(int)Math.round(p.z()));if(water.wet())wet++;if(water.waterfall())falls++;}
            }
            check(courses>0&&wet>0&&longest>=384,"Connected rainforest drainage missing: "+courses+" / "+wet);
            System.out.println("RAINFOREST ECOLOGY seed="+seed+" paired="+paired+" courses="+courses+" wet="+wet+" falls="+falls+" oceanOutlets="+outlets+" maxReachDrop="+maxDrop+" longest="+longest+" sites="+java.util.Arrays.toString(forestSite));
            totalOutlets+=outlets;
        }
        check(totalOutlets>0&&coastalFalls>0,"Real rainforest ocean outlets/coastal cascades missing");
        System.out.println("RAINFOREST COAST DRAINAGE PASS oceanOutlets="+totalOutlets+" coastalFalls="+coastalFalls+" stamp round trips / parallel samples / cache borders exact");
    }
}
