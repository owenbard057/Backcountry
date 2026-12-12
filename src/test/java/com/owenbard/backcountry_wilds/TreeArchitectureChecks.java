package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.PalmGeometry;
import java.util.*;

final class TreeArchitectureChecks {
    record Point(int x,int y,int z){}
    static void run() throws Exception {
        Class<?> model;
        try{model=Class.forName("com.owenbard.backcountry_wilds.worldgen.TreeGeometry");}
        catch(ClassNotFoundException e){throw new AssertionError("Reusable tree architecture is missing",e);}
        var method=model.getMethod("tree",int.class,int.class,int.class,int.class,String.class,boolean.class,long.class);
        long started=System.nanoTime();int total=0;
        for(String family:List.of("SPRUCE","OAK","BIRCH","DARK_OAK","JUNGLE","CHERRY","ANCIENT","SPIRE","SLENDER","SPIREFULL")){
            Set<Integer> silhouettes=new HashSet<>();int small=0,large=0;
            for(int height:new int[]{5,12,22,45})for(long salt:new long[]{3,17,42,789}){
                var shape=(family.equals("SLENDER")?com.owenbard.backcountry_wilds.worldgen.TreeGeometry.slenderBirch(-19,80,23,height,salt):family.startsWith("SPIRE")?com.owenbard.backcountry_wilds.worldgen.TreeGeometry.spire(-19,80,23,height,height>=22,salt,family.equals("SPIREFULL")):(PalmGeometry.Shape)method.invoke(null,-19,80,23,height,family,height>=22,salt));
                var repeated=(family.equals("SLENDER")?com.owenbard.backcountry_wilds.worldgen.TreeGeometry.slenderBirch(-19,80,23,height,salt):family.startsWith("SPIRE")?com.owenbard.backcountry_wilds.worldgen.TreeGeometry.spire(-19,80,23,height,height>=22,salt,family.equals("SPIREFULL")):(PalmGeometry.Shape)method.invoke(null,-19,80,23,height,family,height>=22,salt));
                AncientRainforestChecks.check(shape.equals(repeated),"Tree changed with sample order");
                var voxels=new HashMap<Point,PalmGeometry.Voxel>();var logs=new HashSet<Point>();
                for(var v:shape.voxels()){var p=new Point(v.x(),v.y(),v.z());AncientRainforestChecks.check(voxels.put(p,v)==null,"Duplicate tree voxel");if(v.kind()==PalmGeometry.Kind.LOG)logs.add(p);else AncientRainforestChecks.check(v.distance()>=1&&v.distance()<=6,"Unsupported foliage");}
                var queue=new ArrayDeque<Point>();var connected=new HashSet<Point>();var first=logs.iterator().next();queue.add(first);connected.add(first);
                while(!queue.isEmpty()){var p=queue.remove();for(var d:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}){var q=new Point(p.x+d[0],p.y+d[1],p.z+d[2]);if(logs.contains(q)&&connected.add(q))queue.add(q);}}
                AncientRainforestChecks.check(connected.size()==logs.size(),"Detached branches for "+family+" "+height);
                for(var v:shape.voxels())if(v.kind()==PalmGeometry.Kind.LEAF){boolean support=false;for(var d:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}){var n=voxels.get(new Point(v.x()+d[0],v.y()+d[1],v.z()+d[2]));if(n!=null&&n.distance()==v.distance()-1)support=true;}AncientRainforestChecks.check(support,"Invalid leaf support distance");}
                AncientRainforestChecks.check(shape.voxels().size()<16000,"Pathological tree volume");
                silhouettes.add(shape.hashCode());if(height==5)small+=shape.voxels().size();if(height==45)large+=shape.voxels().size();total+=shape.voxels().size();
            }
            AncientRainforestChecks.check(silhouettes.size()==16&&large>small*3,"Missing size/shape variation for "+family);
        }
        // Rebuild a wide old-growth crown from independently clipped negative-coordinate chunks.
        // The known asymmetric recipe reaches fourteen blocks beyond its root.
        for(long salt:new long[]{3416,17,42,789}){
            var shape=(PalmGeometry.Shape)method.invoke(null,-4,80,-19,52,"ANCIENT",true,salt);
            var original=new HashSet<PalmGeometry.Voxel>(shape.voxels());var partitioned=new HashSet<PalmGeometry.Voxel>();
            for(int cx=-3;cx<=1;cx++)for(int cz=-4;cz<=0;cz++){
                int minX=cx*16,minZ=cz*16;
                boolean included=-4>=Math.floorDiv(minX-16,4)*4&&-4<=Math.floorDiv(minX+31,4)*4+3
                    &&-19>=Math.floorDiv(minZ-16,4)*4&&-19<=Math.floorDiv(minZ+31,4)*4+3;
                if(included)for(var v:shape.voxels())if(Math.floorDiv(v.x(),16)==cx&&Math.floorDiv(v.z(),16)==cz)partitioned.add(v);
            }
            AncientRainforestChecks.check(original.equals(partitioned),"Old-growth crown lost at chunk edge");
        }
        System.out.println("TREE ARCHITECTURE PASS 160 models, connected branches and supported foliage, voxels="+total+" timeMs="+(System.nanoTime()-started)/1e6);
    }
    static void lighterCrowns() throws Exception {
        var method = Class.forName("com.owenbard.backcountry_wilds.worldgen.TreeGeometry").getMethod(
            "tree",int.class,int.class,int.class,int.class,String.class,boolean.class,long.class,boolean.class);
        for (String family : List.of("SPRUCE","ANCIENT","BIRCH","OAK","JUNGLE","CHERRY","DARK_OAK")) {
            for (int height : new int[]{5,12,24,45}) for (long salt : new long[]{3,17,42,789}) {
                var oldTree = (PalmGeometry.Shape)method.invoke(null,-19,80,23,height,family,height>=24,salt,false);
                var newTree = (PalmGeometry.Shape)method.invoke(null,-19,80,23,height,family,height>=24,salt,true);
                if (family.equals("BIRCH")) {
                    AncientRainforestChecks.check(oldTree.equals(newTree),"Birch geometry changed");
                    continue;
                }
                long oldWood = oldTree.voxels().stream().filter(v -> v.kind()==PalmGeometry.Kind.LOG).count();
                long newWood = newTree.voxels().stream().filter(v -> v.kind()==PalmGeometry.Kind.LOG).count();
                AncientRainforestChecks.check(newWood<=oldWood && (height<12 || newWood*10<=oldWood*9),
                    family+" retains too much wood at height "+height+" old="+oldWood+" new="+newWood);
                AncientRainforestChecks.check(newTree.voxels().size()-newWood>=oldTree.voxels().size()/2,
                    family+" lost too much canopy at height "+height);
                var voxels = new HashMap<Point,PalmGeometry.Voxel>();
                for (var v : newTree.voxels()) voxels.put(new Point(v.x(),v.y(),v.z()),v);
                for (var v : newTree.voxels()) if (v.kind()==PalmGeometry.Kind.LEAF) {
                    boolean supported = false;
                    for (var d : new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}) {
                        var neighbor = voxels.get(new Point(v.x()+d[0],v.y()+d[1],v.z()+d[2]));
                        supported |= neighbor!=null && neighbor.distance()==v.distance()-1;
                    }
                    AncientRainforestChecks.check(v.distance()<=6 && supported,"Unsupported "+family+" foliage");
                }
            }
        }
        System.out.println("LIGHTER TREE CROWNS PASS 112 models, reduced wood and identical birch");
    }
    static void jungleStructure() throws Exception {
        var method=Class.forName("com.owenbard.backcountry_wilds.worldgen.TreeGeometry").getMethod(
            "jungle",int.class,int.class,int.class,int.class,boolean.class,long.class);
        for(int h:new int[]{8,14,22,28,32})for(long salt:new long[]{3,17,42,789,31337,11249}) {
            boolean tall=h>=22;
            var shape=(PalmGeometry.Shape)method.invoke(null,-17,84,-1,h,tall,salt);
            var voxels=new HashMap<Point,PalmGeometry.Voxel>();
            int leafCount=0,rootWidth=0,minX=1000,maxX=-1000,minZ=1000,maxZ=-1000;
            for(var v:shape.voxels()) {
                voxels.put(new Point(v.x(),v.y(),v.z()),v);
                AncientRainforestChecks.check(Math.abs(v.x()+17)<=12&&Math.abs(v.z()+1)<=12,"Jungle crown escaped the neighboring-chunk search");
                if(v.kind()==PalmGeometry.Kind.LOG) {
                    if(v.y()==83)rootWidth++;
                    continue;
                }
                leafCount++;
                minX=Math.min(minX,v.x());maxX=Math.max(maxX,v.x());
                minZ=Math.min(minZ,v.z());maxZ=Math.max(maxZ,v.z());
                if(tall)AncientRainforestChecks.check(v.y()>=84+h*.53,"Emergent jungle trunk has a low leafy skirt");
            }
            AncientRainforestChecks.check(tall?rootWidth>4:rootWidth==1,"Jungle buttress belongs on the tallest cohort");
            AncientRainforestChecks.check(!tall||leafCount>=220&&maxX-minX>=9&&maxZ-minZ>=9,"Emergent crown is too small");
            for(var v:shape.voxels()) if(v.kind()==PalmGeometry.Kind.LEAF) {
                boolean supported=false;
                for(var d:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}) {
                    var n=voxels.get(new Point(v.x()+d[0],v.y()+d[1],v.z()+d[2]));
                    supported|=n!=null&&n.distance()==v.distance()-1;
                }
                AncientRainforestChecks.check(v.distance()<=6&&supported,"Unsupported jungle foliage");
            }
        }
        System.out.println("JUNGLE ARCHITECTURE PASS 30 models, crown widths, buttresses, foliage support and chunk reach");
    }
}
