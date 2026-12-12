package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.PalmGeometry;
import java.util.*;

/** Pure geometry checks catch disconnected curved logs and foliage that decays after ticks. */
public final class TropicalTreeChecks {
    private record Point(int x,int y,int z) {}
    private static final int[][] DIRECTIONS={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private static void check(boolean valid,String message) { if(!valid)throw new AssertionError(message); }
    public static void main(String[] args) { run(); }
    public static void run() {
        Set<String> variants=new HashSet<>();
        for(long seed=0;seed<96;seed++) {
            var palm=PalmGeometry.palm(-17,70,-1,10+(int)(seed%7),seed*71237+19);
            check(palm.voxels().size()>90,"Palm is absent or has insufficient radiating foliage");
            supported(palm); partition(palm);
            Set<Integer> sectors=new HashSet<>();int roots=0;boolean leaning=false,drooping=false;
            int top=palm.voxels().stream().filter(v->v.kind()==PalmGeometry.Kind.LOG).mapToInt(PalmGeometry.Voxel::y).max().orElseThrow();
            var crown=palm.voxels().stream().filter(v->v.kind()==PalmGeometry.Kind.LOG&&v.y()==top).findFirst().orElseThrow();
            for(var v:palm.voxels()) {
                check(Math.abs(v.x()+17)<=12&&Math.abs(v.z()+1)<=12,"Palm escaped bounded neighbor-search footprint");
                if(v.kind()==PalmGeometry.Kind.LOG&&v.y()==70)roots++;
                if(v.kind()==PalmGeometry.Kind.LOG&&v.y()>75&&(v.x()!=-17||v.z()!=-1))leaning=true;
                if(v.kind()==PalmGeometry.Kind.LEAF) {
                    double dx=v.x()-crown.x(),dz=v.z()-crown.z();
                    if(dx*dx+dz*dz>=16) {
                        sectors.add((int)Math.floor((Math.atan2(dz,dx)+Math.PI)*8/(2*Math.PI))%8);
                        if(v.y()<top-1)drooping=true;
                    }
                }
            }
            check(roots>=3,"Palm has no widened stable base");
            check(leaning,"Palm is a straight pole");
            check(sectors.size()>=6&&drooping,"Palm lacks radiating drooping fronds: seed="+seed+" sectors="+sectors+" drooping="+drooping);
            check(palm.equals(PalmGeometry.palm(-17,70,-1,10+(int)(seed%7),seed*71237+19)),"Palm is generation-order dependent");
            variants.add(palm.toString());
            var jungle=PalmGeometry.jungle(15,80,-16,16+(int)(seed%10),true,seed);
            check(jungle.voxels().size()>350,"Large jungle tree lacks a dense canopy");
            supported(jungle);partition(jungle);
            var lower=PalmGeometry.jungle(-1,68,15,4+(int)(seed%4),false,seed);
            check(lower.voxels().size()>70,"Jungle understorey has no leafy layer");
            supported(lower);partition(lower);
            for(var shape:List.of(jungle,lower))for(var voxel:shape.voxels()) {
                int originX=shape==jungle?15:-1,originZ=shape==jungle?-16:15;
                check(Math.abs(voxel.x()-originX)<=12&&Math.abs(voxel.z()-originZ)<=12,"Jungle escaped neighbor-search footprint");
            }
        }
        check(variants.size()>80,"Palm variants are identical");
        System.out.println("Tropical tree geometry: 96 palm variants, 96 canopy and 96 understorey trees connected, leaf-supported, bounded, negative-edge chunk partitions exact");
    }
    private static void supported(PalmGeometry.Shape shape) {
        Map<Point,PalmGeometry.Voxel> all=new HashMap<>();Set<Point> logs=new HashSet<>();
        for(var v:shape.voxels()) {var p=new Point(v.x(),v.y(),v.z());check(all.put(p,v)==null,"Duplicate geometry voxel");if(v.kind()==PalmGeometry.Kind.LOG)logs.add(p);}
        Set<Point> reached=new HashSet<>();ArrayDeque<Point> queue=new ArrayDeque<>();queue.add(logs.iterator().next());
        while(!queue.isEmpty()) {var p=queue.remove();if(!reached.add(p))continue;for(var d:DIRECTIONS){var n=new Point(p.x+d[0],p.y+d[1],p.z+d[2]);if(logs.contains(n)&&!reached.contains(n))queue.add(n);}}
        check(reached.size()==logs.size(),"Floating/disconnected log in curved trunk or branch");
        Map<Point,Integer> distance=new HashMap<>();queue.addAll(logs);for(var p:logs)distance.put(p,0);
        while(!queue.isEmpty()) {var p=queue.remove();int next=distance.get(p)+1;if(next>6)continue;for(var d:DIRECTIONS){var n=new Point(p.x+d[0],p.y+d[1],p.z+d[2]);if(all.containsKey(n)&&!distance.containsKey(n)){distance.put(n,next);queue.add(n);}}}
        for(var v:shape.voxels())if(v.kind()==PalmGeometry.Kind.LEAF){var p=new Point(v.x(),v.y(),v.z());check(distance.containsKey(p),"Leaf has no natural log support within vanilla decay distance");check(v.distance()==distance.get(p),"Leaf distance is inaccurate and will update/decay after ticks");}
    }
    private static void partition(PalmGeometry.Shape shape) {
        Set<PalmGeometry.Voxel> clipped=new HashSet<>();
        for(int cx=-4;cx<=3;cx++)for(int cz=-4;cz<=3;cz++)for(var v:shape.voxels())if(Math.floorDiv(v.x(),16)==cx&&Math.floorDiv(v.z(),16)==cz)check(clipped.add(v),"Chunk clipping wrote a voxel twice");
        check(clipped.size()==shape.voxels().size(),"Neighbor chunks truncated geometry at negative edges");
    }
}
