package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.lang.reflect.*;
import java.util.*;

/** Samples the production tiny-cay features and ground writer, including negative chunk edges. */
public final class TinyCayEcologyChecks {
    private record Cell(int x,int z,boolean lower) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();run();}
    public static void run()throws Exception {
        // The lightweight Bootstrap has no resource tag reload. Temporarily provide the
        // real survival host tag; restore every holder so other checks retain their state.
        try(var tags=soilSurvivalTags()){survey(1);}
    }
    public static void runAdvanced()throws Exception {try(var tags=soilSurvivalTags()){survey(2);}}
    private static void survey(int revision)throws Exception {
        Method feature=TropicalDecorator.class.getDeclaredMethod("feature",int.class,int.class,boolean.class);feature.setAccessible(true);
        Method ground=TropicalDecorator.class.getDeclaredMethod("ground",WorldGenLevel.class,int.class,int.class);ground.setAccessible(true);
        int cays=0,totalPalms=0,bare=0,grass=0,crossing=0;
        for(long seed:new long[]{42,8675309,-271828}) {
            var world=new WorldgenContext(seed,"tropical_archipelago",null,2,2,revision);
            var decorator=new TropicalDecorator(world);int sampled=0;
            Map<Cell,Optional<?>> decisions=new LinkedHashMap<>();
            search:for(int groupX=-4;groupX<=-2;groupX++)for(int groupZ=-4;groupZ<=-2;groupZ++)
                for(var cay:world.terrain.tropical().smallCaysAt(groupX,groupZ)) {
                    int cx=(int)Math.round(cay.x()),cz=(int)Math.round(cay.z());
                    if(!world.terrain.tropical().geographyAt(cx,cz).smallCay()||world.surface.sampleAt(cx,cz).water().wet())continue;
                    int palms=0;int radius=(int)Math.ceil(cay.radius());
                    for(int gx=Math.floorDiv(cx-radius,8);gx<=Math.floorDiv(cx+radius,8);gx++)for(int gz=Math.floorDiv(cz-radius,8);gz<=Math.floorDiv(cz+radius,8);gz++) {
                        var result=(Optional<?>)feature.invoke(decorator,gx,gz,false);decisions.put(new Cell(gx,gz,false),result);
                        if(result.isEmpty())continue;
                        var tree=result.get();var shape=(PalmGeometry.Shape)access(tree,"shape");int y=(Integer)access(tree,"rootY");
                        var root=shape.voxels().stream().filter(v->v.kind()==PalmGeometry.Kind.LOG&&v.y()==y).findFirst().orElseThrow();
                        var owner=world.terrain.tropical().smallCayAt(root.x(),root.z());if(owner==null||owner.salt()!=cay.salt())continue;
                        check((Boolean)access(tree,"palm"),"Tiny cay gained dense jungle canopy at "+root);
                        palms++;check(world.surface.sampleAt(root.x(),root.z()).water().bedY()+1==y,"Palm root misses accepted surface");
                        Set<String> chunks=new HashSet<>();for(var voxel:shape.voxels()) {
                            chunks.add((voxel.x()>>4)+":"+(voxel.z()>>4));
                            if(voxel.kind()==PalmGeometry.Kind.LEAF)check(voxel.distance()>=1&&voxel.distance()<=6,"Cay palm has unsupported natural leaf");
                        }
                        if(chunks.size()>1)crossing++;
                    }
                    for(int gx=Math.floorDiv(cx-radius,4);gx<=Math.floorDiv(cx+radius,4);gx++)for(int gz=Math.floorDiv(cz-radius,4);gz<=Math.floorDiv(cz+radius,4);gz++) {
                        var result=(Optional<?>)feature.invoke(decorator,gx,gz,true);
                        decisions.put(new Cell(gx,gz,true),result);if(result.isEmpty())continue;
                        var tree=result.get();var shape=(PalmGeometry.Shape)access(tree,"shape");int y=(Integer)access(tree,"rootY");
                        var root=shape.voxels().stream().filter(v->v.kind()==PalmGeometry.Kind.LOG&&v.y()==y).findFirst().orElseThrow();
                        var owner=world.terrain.tropical().smallCayAt(root.x(),root.z());
                        check(owner==null||owner.salt()!=cay.salt(),"Tiny cay gained jungle understorey at "+root);
                    }
                    var written=new HashMap<BlockPos,BlockState>();var level=memoryLevel(world,written);
                    for(int x=cx-radius;x<=cx+radius;x+=2)for(int z=cz-radius;z<=cz+radius;z+=2) {
                        var owner=world.terrain.tropical().smallCayAt(x,z);if(owner!=null&&owner.salt()==cay.salt())ground.invoke(decorator,level,x,z);
                    }
                    for(var state:written.values()) {
                        check(state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.SHORT_GRASS)||revision==2&&state.is(Blocks.FERN),"Tiny cay acquired jungle floor plant or bamboo: "+state);
                        if(state.is(Blocks.SHORT_GRASS)||state.is(Blocks.FERN))grass++;
                    }
                    check(palms<=4,"Tiny cay has a palm thicket: "+palms);
                    cays++;totalPalms+=palms;if(palms==0)bare++;
                    System.out.println("TINY CAY seed="+seed+" center="+cx+","+cz+" palms="+palms);
                    if(++sampled==6)break search;
                }
            check(sampled==6,"Insufficient eligible tiny cays for seed "+seed);
            var reverse=new TropicalDecorator(world);var cells=new ArrayList<>(decisions.keySet());Collections.reverse(cells);
            for(var cell:cells)check(decisions.get(cell).equals(feature.invoke(reverse,cell.x,cell.z,cell.lower)),"Cay ecology depends on query/cache order at "+cell);
        }
        check(totalPalms/(double)cays>=.8&&totalPalms/(double)cays<=3,"Tiny cays should normally carry only a few palms: "+totalPalms+"/"+cays);
        check(bare>0&&bare<cays/2,"Occasional bare cays should survive: "+bare+"/"+cays);
        check(grass>0&&crossing>0,"Missing grassy caps or negative-edge multi-chunk palm coverage: grass="+grass+" crossings="+crossing);
        System.out.println("PASS tiny cay ecology: cays="+cays+" palms="+totalPalms+" bare="+bare+" grass="+grass+" crossChunkPalms="+crossing);
    }
    private static Object access(Object value,String name)throws Exception{var method=value.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(value);}
    private static AutoCloseable soilSurvivalTags()throws Exception {
        var bind=Holder.Reference.class.getDeclaredMethod("bindTags",Collection.class);bind.setAccessible(true);
        Map<Holder.Reference<?>,List<?>> originals=new LinkedHashMap<>();
        for(var block:List.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.MOSS_BLOCK,Blocks.PODZOL,Blocks.COARSE_DIRT)) {
            var holder=block.builtInRegistryHolder();var old=holder.tags().toList();originals.put(holder,old);
            var tags=new ArrayList<>(old);if(!tags.contains(BlockTags.SUPPORTS_VEGETATION))tags.add(BlockTags.SUPPORTS_VEGETATION);bind.invoke(holder,tags);
        }
        return ()->{for(var entry:originals.entrySet())bind.invoke(entry.getKey(),entry.getValue());};
    }
    private static WorldGenLevel memoryLevel(WorldgenContext world,Map<BlockPos,BlockState> written) {
        return (WorldGenLevel)Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),new Class<?>[]{WorldGenLevel.class},(proxy,method,args)->{
            if(method.getName().equals("getBlockState")) {
                BlockPos p=(BlockPos)args[0];var existing=written.get(p);if(existing!=null)return existing;
                var surface=world.surface.sampleAt(p.getX(),p.getZ());int bed=surface.water().bedY();
                return p.getY()>bed?Blocks.AIR.defaultBlockState():p.getY()==bed?surface.top():Blocks.STONE.defaultBlockState();
            }
            if(method.getName().equals("setBlock")){written.put(((BlockPos)args[0]).immutable(),(BlockState)args[1]);return true;}
            throw new UnsupportedOperationException("Ground fixture unexpected world query: "+method.getName());
        });
    }
}
