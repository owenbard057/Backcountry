package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

final class ProvinceCommandChecks {
    static void run() throws Exception {
        divideBiomeDestinations();
        Class<?> finder;
        try{finder=Class.forName("com.owenbard.backcountry_wilds.command.ProvinceLocator");}
        catch(ClassNotFoundException e){throw new AssertionError("Province finder command lacks a bounded locator",e);}
        var method=finder.getMethod("find",WorldgenContext.class,int.class,int.class,String.class);
        long start=System.nanoTime();int found=0;
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"all",null,1);
            for(String name:List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide")) {
                var result=(Optional<?>)method.invoke(null,w,-17,257,name);DivideChecks.check(result.isPresent(),"Locate missed "+name+" seed="+seed);
                var location=result.get();var type=location.getClass();int x=(int)type.getMethod("x").invoke(location),z=(int)type.getMethod("z").invoke(location);
                DivideChecks.check(DivideChecks.weight(w,x,z,name)>=.95,"Locator returns transition or wrong province");found++;
            }
            var forced=new WorldgenContext(seed,"granite_highlands");
            DivideChecks.check(((Optional<?>)method.invoke(null,forced,0,0,"northern_divide")).isEmpty(),"Finder invents a disabled province");
        }
        DivideChecks.check(((Optional<?>)method.invoke(null,new WorldgenContext(0),0,0,"unknown")).isEmpty(),"Unknown province not handled");
        divideLandmarks(finder);
        System.out.println("Province locator found="+found+" seconds="+(System.nanoTime()-start)/1e9);
        CompactDivideBasinChecks.run();CompactDivideBasinChecks.integration();
        TropicalDestinationChecks.run();
    }

    private static void divideLandmarks(Class<?> finder) throws Exception {
        java.lang.reflect.Method landmark;
        try {landmark=finder.getMethod("find",WorldgenContext.class,int.class,int.class,String.class,String.class);}
        catch(NoSuchMethodException e){throw new AssertionError("Northern Divide needs a mountain/cirque locator, rather than arbitrary province forest",e);}
        for(long seed:MultiProvinceChecks.SEEDS)for(int layout:List.of(1,2)) {
            var world=new WorldgenContext(seed,"all",null,layout,1,1);
            var result=(Optional<?>)landmark.invoke(null,world,-17,257,"northern_divide","mountains");
            DivideChecks.check(result.isPresent(),"Missing Divide mountain destination seed="+seed+" layout="+layout);
            var p=result.get();var type=p.getClass();int x=(int)type.getMethod("x").invoke(p),z=(int)type.getMethod("z").invoke(p),y=(int)type.getMethod("y").invoke(p);
            double height=world.terrain.sampleAt(x,z).preciseElevation();
            DivideChecks.check(height>=365&&DivideChecks.weight(world,x,z,"northern_divide")>=.95,"Mountain locate returns foothill or transition");
            DivideChecks.check(world.vegetation.sampleAt(x,z).canopyDensity()<.01,"Mountain destination still forested");
            DivideChecks.check(!world.hydrology.columnAt(x,z).wet()&&y>=height+world.surface.snowDepthAt(x,z)+2,"Teleport destination buried in rock/snow or underwater");
            double[] drops=new double[8];for(int i=0;i<8;i++){double angle=i*Math.PI/4;drops[i]=height-world.terrain.sampleAt(x+(int)(128*Math.cos(angle)),z+(int)(128*Math.sin(angle))).preciseElevation();}
            Arrays.sort(drops);DivideChecks.check((drops[3]+drops[4])/2>=40,"Mountain lacks visible nearby relief");
            System.out.println("Divide mountain destination seed="+seed+" layout="+layout+" /tp @s "+x+" "+y+" "+z);
        }
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"northern_divide",null,1,1,1);
            var result=(Optional<?>)landmark.invoke(null,world,0,0,"northern_divide","cirque");
            DivideChecks.check(result.isPresent(),"Missing high cirque destination");
            var p=result.get();var type=p.getClass();int x=(int)type.getMethod("x").invoke(p),z=(int)type.getMethod("z").invoke(p);
            var water=world.hydrology.columnAt(x,z);
            DivideChecks.check(water.wet()&&water.waterY()>=250&&world.terrain.divide().sampleAt(x,z).lakeLevel()==water.waterY(),"Cirque locate returns a low lake or dry mountain");
        }
        DivideChecks.check(((Optional<?>)landmark.invoke(null,new WorldgenContext(0),0,0,"northern_divide","mountains")).isEmpty(),"Landmark finder invents disabled province");
        DivideChecks.check(((Optional<?>)landmark.invoke(null,new WorldgenContext(0,"northern_divide"),0,0,"northern_divide","unknown")).isEmpty(),"Unknown landmark accepted");
        System.out.println("Divide high cirque destinations=3; disabled and unknown landmarks rejected");
    }

    /** A bare low cliff must not be advertised as an alpine mountain destination. */
    private static void divideBiomeDestinations() {
        var owner=new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>() {};
        var registry=new net.minecraft.core.HolderGetter<net.minecraft.world.level.biome.Biome>() {
            public Optional<net.minecraft.core.Holder.Reference<net.minecraft.world.level.biome.Biome>> get(net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> key) {
                return Optional.of(net.minecraft.core.Holder.Reference.createStandAlone(owner,key));
            }
            public Optional<net.minecraft.core.HolderSet.Named<net.minecraft.world.level.biome.Biome>> get(net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> key) {return Optional.empty();}
        };
        int lowBare=0,alpine=0;
        var legacy=new com.owenbard.backcountry_wilds.worldgen.BackcountryBiomeSource(registry);
        legacy.bind(new WorldgenContext(8675309,"northern_divide",null,1,0,1));
        DivideChecks.check(legacy.getNoiseBiome(-512,100,-224,null).unwrapKey().orElseThrow().identifier().getPath().equals("subalpine"),"Legacy environment-zero biome label changed");
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"northern_divide",null,1,1,1);
            var source=new com.owenbard.backcountry_wilds.worldgen.BackcountryBiomeSource(registry);source.bind(world);
            for(int x=-2048;x<=2048;x+=128)for(int z=-2048;z<=2048;z+=128) {
                int height=world.terrain.elevationAt(x,z);
                if(world.hydrology.columnAt(x,z).wet())continue;
                String surface=source.getNoiseBiome(Math.floorDiv(x,4),100,Math.floorDiv(z,4),null).unwrapKey().orElseThrow().identifier().getPath();
                String underground=source.getNoiseBiome(Math.floorDiv(x,4),0,Math.floorDiv(z,4),null).unwrapKey().orElseThrow().identifier().getPath();
                DivideChecks.check(surface.equals(underground),"Divide locate label disagrees with surface: seed="+seed+" x="+x+" z="+z+" height="+height+" surface="+surface+" underground="+underground);
                if(height<285&&world.vegetation.sampleAt(x,z).canopyDensity()<=.005) {
                    lowBare++;DivideChecks.check(!surface.equals("alpine"),"Low bare cliff advertised as alpine mountain");
                }
                if(surface.equals("alpine")){alpine++;DivideChecks.check(height>=365,"Alpine label lacks a mountain");}
            }
        }
        DivideChecks.check(lowBare>0&&alpine>0,"Divide destination regression lacks cliffs or mountains");
        System.out.println("Divide biome destinations low bare cliffs="+lowBare+" alpine mountains="+alpine);
    }
}
