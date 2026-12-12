package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.vegetation.engine.TropicalCherryAccent;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.hydrology.engine.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

/** Bounded acceptance checks for the three alpha11 additions. */
public final class SmallUpdateChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void run() throws Exception {
        for(long seed:new long[]{42,8675309,-271828}) {
            var cherry=new TropicalCherryAccent(seed);double min=1,max=0;int candidates=0;
            for(int x=-1000;x<=1000;x+=31)for(int z=-300;z<=300;z+=37) {
                double p=cherry.probabilityAt(x,z,150,245,0,false,.25,.8,0);
                check(p>=0&&p<=.225,"Cherries overwhelm upper jungle");min=Math.min(min,p);max=Math.max(max,p);if(p>.03)candidates++;
                check(cherry.probabilityAt(x,z,75,245,0,false,.25,.8,0)==0,"Lowland cherry");
                check(cherry.probabilityAt(x,z,150,245,0,true,.25,.8,0)==0,"Small cay cherry");
                check(cherry.probabilityAt(x,z,150,245,0,false,.8,.8,0)==0,"Cliff cherry");
                check(cherry.probabilityAt(x,z,205,245,.8,false,.25,.8,0)==0,"Bare volcanic summit cherry");
                check(cherry.probabilityAt(x,z,150,245,.8,false,.25,.8,.1)==0,"Crater cherry");
                check(p==new TropicalCherryAccent(seed).probabilityAt(x,z,150,245,0,false,.25,.8,0),"Cherry seed determinism");
            }
            check(max-min>.04&&candidates>100,"Missing irregular high cherry accents");
            var tropical=new WorldgenContext(seed,"tropical_archipelago",null,2,3,2);
            var decorator=new TropicalDecorator(tropical);
            var featureMethod=TropicalDecorator.class.getDeclaredMethod("feature",int.class,int.class,boolean.class);featureMethod.setAccessible(true);
            var island=tropical.terrain.tropical().islandAt(0,0);int cherryFeatures=0;
            int centerX=(int)Math.floor(island.x()/8),centerZ=(int)Math.floor(island.z()/8);
            cherrySearch:for(int gx=centerX-48;gx<=centerX+48;gx+=2)for(int gz=centerZ-48;gz<=centerZ+48;gz+=2) {
                long hash=Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL^0x70616c6dL);
                if((Hash64.mix(hash+0x43484552L)>>>11)*0x1.0p-53>.225)continue;
                var feature=(Optional<?>)featureMethod.invoke(decorator,gx,gz,false);if(feature.isEmpty())continue;
                var isCherry=feature.get().getClass().getDeclaredMethod("cherry");isCherry.setAccessible(true);
                if((boolean)isCherry.invoke(feature.get())){cherryFeatures++;break cherrySearch;}
            }
            check(cherryFeatures>0,"No supported cherry feature in actual upper tropical forest: seed="+seed);
            for(String province:List.of("red_canyon_country","tropical_archipelago")) {
                var world=new WorldgenContext(seed,province,null,2,3,2);
                check(!new RockyStreamMorphology(world.terrain).suitableAt(0,0,.9,.05,100),"Temperate streams leaked into "+province);
            }
            var old=new WorldgenContext(seed,"great_northern_forest",null,2,2,2);
            var world=new WorldgenContext(seed,"great_northern_forest",null,2,3,2);
            var morphology=new RockyStreamMorphology(world.terrain);double narrow=99,wide=0;int shallow=0,deeper=0,rocks=0,water=0;
            for(int x=-640;x<=640;x+=17) {
                check(old.terrain.sampleAt(x,-x).equals(world.terrain.sampleAt(x,-x)),"Environment update changed mountain geometry");
                double width=morphology.halfWidthAt(x,23,5);narrow=Math.min(narrow,width);wide=Math.max(wide,width);
                int depth=morphology.depthAt(x,23);if(depth==1)shallow++;else if(depth==2)deeper++;else throw new AssertionError("Deep rocky stream");
                var center=new WaterColumn(120-depth,120,WaterFeatureType.ROCKY_STREAM,false,0,.5);
                check(world.surface.waterBlockAt(x,120,23,center).is(Blocks.WATER),"Rock blocks central flow spine");
                for(int z=-96;z<=96;z+=3) {
                    var edge=new WaterColumn(118,120,WaterFeatureType.ROCKY_STREAM,false,0,.9);
                    var top=world.surface.waterBlockAt(x,120,z,edge);
                    if(top.is(Blocks.WATER))water++;else rocks++;
                    if(!top.is(Blocks.WATER))check(!world.surface.waterBlockAt(x,119,z,edge).is(Blocks.WATER),"Unsupported stream rock");
                    var legacy=new WaterColumn(118,120,WaterFeatureType.CREEK,false,0,.9);
                    check(old.surface.waterBlockAt(x,120,z,legacy).is(Blocks.WATER),"Legacy water changed");
                }
            }
            check(wide-narrow>1&&shallow>0&&deeper>0,"Missing variable width/depth");
            check(rocks>10&&water>rocks,"Missing clustered channel rocks or channel overloaded");
            check(!morphology.suitableAt(0,0,.9,.5,100),"Steep cascade classified as shallow run");
            var f=HydrologyEngine.class.getDeclaredField("watershed");f.setAccessible(true);
            var watershed=(WatershedEngine)f.get(world.hydrology);int observed=0,wet=0;double minWidth=99,maxWidth=0;
            search:for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)for(var course:watershed.coursesAt(cx,cz)) {
                int previous=Integer.MAX_VALUE;
                for(var point:course.points()) {
                    check(point.level()<=previous,"Stream climbs downstream");previous=point.level();
                    if(!point.rocky())continue;observed++;minWidth=Math.min(minWidth,point.width());maxWidth=Math.max(maxWidth,point.width());
                    int x=(int)Math.round(point.x()),z=(int)Math.round(point.z());
                    var column=world.hydrology.columnAt(x,z);
                    if(column.type()==WaterFeatureType.ROCKY_STREAM) {
                        wet++;check(column.waterY()-column.bedY()>=1&&column.waterY()-column.bedY()<=2,"Actual routed stream too deep");
                        check(world.surface.sampleAt(x,z).soilDepth()==0,"Routed stream lacks rocky bed");
                    }
                }
                if(wet>10)break search;
            }
            check(observed>10&&wet>10,"No actual accepted rocky stream: seed="+seed+" points="+observed+" wet="+wet+" "+watershed.routeDiagnostics());
            System.out.println("SMALL UPDATE seed="+seed+" cherries="+candidates+" actualSupportedCherries="+cherryFeatures+" exposedRocks="+rocks+" rockyRoutePoints="+observed+" actualWet="+wet+" fullWidths="+(minWidth*2)+".."+(maxWidth*2));
        }
        TropicalTreeChecks.run();
        System.out.println("Alpha11 targeted acceptance PASS");
    }
}
