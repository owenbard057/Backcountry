package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

/** Connected dominant-province area, not a cell-spacing assertion. Edge components are excluded. */
final class ProvinceFootprintSurvey {
    static void run() {
        int step=128,span=385,tiny=0,edgeRegions=0;List<Double> diameters=new ArrayList<>();Map<String,Integer> counts=new TreeMap<>();
        Map<String,List<Double>> familyDiameters=new TreeMap<>(),familyWidths=new TreeMap<>();
        for(long seed:new long[]{8675309,-271828,314159265,42,-8675309}) {
            var world=new WorldgenContext(seed,"all",TerrainUpgradeChecks.PROVINCES,2,1);
            String[] ids=new String[span*span];boolean[] seen=new boolean[ids.length];
            for(int z=0;z<span;z++)for(int x=0;x<span;x++)ids[z*span+x]=world.provinces.provinceAt((x-span/2)*step,(z-span/2)*step).id().getPath();
            for(int start=0;start<ids.length;start++) {
                if(seen[start])continue;var queue=new ArrayDeque<Integer>();queue.add(start);seen[start]=true;
                int area=0,minX=span,maxX=0,minZ=span,maxZ=0;boolean edge=false;
                while(!queue.isEmpty()) {
                    int i=queue.removeFirst(),x=i%span,z=i/span;area++;
                    minX=Math.min(minX,x);maxX=Math.max(maxX,x);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
                    if(x==0||z==0||x==span-1||z==span-1)edge=true;
                    for(int direction=0;direction<4;direction++) {
                        int nx=x+(direction==0?1:direction==1?-1:0),nz=z+(direction==2?1:direction==3?-1:0);
                        if(nx<0||nz<0||nx>=span||nz>=span)continue;int ni=nz*span+nx;
                        if(!seen[ni]&&ids[ni].equals(ids[start])){seen[ni]=true;queue.add(ni);}
                    }
                }
                if(edge)edgeRegions++;else if(area<=16)tiny++;
                if(!edge&&area>16) {
                    double diameter=2*Math.sqrt(area*step*(double)step/Math.PI);diameters.add(diameter);
                    counts.merge(ids[start],1,Integer::sum);
                    familyDiameters.computeIfAbsent(ids[start],unused->new ArrayList<>()).add(diameter);
                    familyWidths.computeIfAbsent(ids[start],unused->new ArrayList<>()).add(Math.max(maxX-minX+1,maxZ-minZ+1)*(double)step);
                }
            }
        }
        diameters.sort(Double::compare);long inRange=diameters.stream().filter(d->d>=3000&&d<=5000).count();
        System.out.println("Complete province regions="+diameters.size()+" counts="+counts+" 3-5km="+inRange
            +" fraction="+inRange/(double)diameters.size()+" median="+diameters.get(diameters.size()/2)
            +" p95="+diameters.get((int)(diameters.size()*.95))+" max="+diameters.getLast());
        TerrainUpgradeChecks.check(diameters.size()>100&&inRange>diameters.size()*.6,"Most actual province footprints must be 3-5km");
        for(var family:familyDiameters.entrySet()) {
            var sizes=family.getValue();var widths=familyWidths.get(family.getKey());sizes.sort(Double::compare);widths.sort(Double::compare);
            long typical=sizes.stream().filter(d->d>=3000&&d<=5000).count();
            System.out.println("Footprints family="+family.getKey()+" complete="+sizes.size()+" typical="+typical+" equivalent median="+sizes.get(sizes.size()/2)
                +" bounding width median="+widths.get(widths.size()/2)+" p95="+widths.get((int)(widths.size()*.95)));
            TerrainUpgradeChecks.check(typical>sizes.size()*.6,"A province family fails typical 3-5km footprints");
        }
        System.out.println("Footprint exclusions: clipped edge components="+edgeRegions+" complete tiny fragments <=16 pixels="+tiny);
    }
}
