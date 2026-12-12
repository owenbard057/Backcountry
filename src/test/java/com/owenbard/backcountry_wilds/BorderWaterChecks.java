package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.environment.detail.*;
import java.util.*;
import static com.owenbard.backcountry_wilds.environment.detail.DetailPiece.Material;

/** User regression: disconnected cuboid rocks must not survive the composition adapter. */
public final class BorderWaterChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void run() throws Exception {
        var registry=DetailPieceRegistry.load();var failures=new ArrayList<String>();
        var context=new DetailPlacementContext(0,150,0,Map.of("tropical_archipelago",1.0),.2,0,12,.4,.3,.7,.7,32,.5,.6,.3,false,true,true,1);
        for(var piece:registry.pieces())for(long salt=0;salt<24;salt++) {
            var c=new DetailCandidatePlanner.Candidate(0,0,0,0,salt,piece,new DetailTransform(0,false,0),context,"");
            var voxels=new HashSet<DetailGeometry.Voxel>();
            DetailGeometry.emit(c,-64,-64,64,64,(x,z)->new DetailGeometry.Column(150,false,true),voxels::add,true,true);
            Set<String> remaining=new HashSet<>();
            for(var v:voxels)if(v.y()>150&&(v.material()==Material.ROCK||v.material()==Material.MOSS_ROCK))remaining.add(v.x()+","+v.y()+","+v.z());
            while(!remaining.isEmpty()) {
                var queue=new ArrayDeque<String>();queue.add(remaining.iterator().next());int n=0,minX=999,minY=999,minZ=999,maxX=-999,maxY=-999,maxZ=-999;
                while(!queue.isEmpty()) {
                    String key=queue.remove();if(!remaining.remove(key))continue;var a=key.split(",");int x=Integer.parseInt(a[0]),y=Integer.parseInt(a[1]),z=Integer.parseInt(a[2]);n++;
                    minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
                    for(int[] d:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}})queue.add((x+d[0])+","+(y+d[1])+","+(z+d[2]));
                }
                int dx=maxX-minX+1,dy=maxY-minY+1,dz=maxZ-minZ+1;
                if(dx>=3&&dy>=3&&dz>=3&&n==dx*dy*dz){failures.add(piece.id()+" salt="+salt+" cube="+dx+"x"+dy+"x"+dz);break;}
            }
        }
        System.out.println("CUBOID REPRODUCTIONS "+failures.stream().limit(12).toList());
        check(failures.isEmpty(),"Authored geological components still generate perfect cuboids: "+failures.stream().limit(5).toList());
        System.out.println("PASS all rock recipes reject solid cuboid footprints above their ground");
        ValleyRefinementChecks.run();
        ecologyAndWater();
    }
    public static void flows() throws Exception {
        int high=0,streams=0,wet=0,longRuns=0;double maxLength=0,lengthSum=0;
        for(long seed:new long[]{42,8675309,-271828})for(String family:new String[]{"northern_divide","granite_highlands"}){
            var world=new com.owenbard.backcountry_wilds.worldgen.WorldgenContext(seed,family,null,3,6,5);
            var field=com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);
            var network=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)field.get(world.hydrology);int found=0,upper=0;
            for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)for(var course:network.coursesAt(cx,cz)){
                found++;streams++;maxLength=Math.max(maxLength,course.length());lengthSum+=course.length();if(course.length()>750)longRuns++;var head=course.points().getFirst();if(head.level()>270){high++;upper++;}
                int prior=Integer.MAX_VALUE;for(int i=0;i<course.points().size();i++){
                    var p=course.points().get(i);check(p.level()<=prior,"High-country stream rises downstream");prior=p.level();
                    if(i%31==0){int x=(int)Math.round(p.x()),z=(int)Math.round(p.z());if(world.hydrology.columnAt(x,z).wet())wet++;}
                }
            }
            System.out.println("MOUNTAIN COURSES seed="+seed+" "+family+" courses="+found+" highHeads="+upper+" diagnostics="+network.routeDiagnostics());
        }
        check(high>0&&streams>0&&wet>10&&longRuns>0,"No actual high-country snowmelt feeders: high="+high+" total="+streams+" wet="+wet);
        System.out.println("PASS connected downhill mountain water courses high="+high+" total="+streams+" sampledWet="+wet+" longRuns="+longRuns+" meanLength="+lengthSum/streams+" maxLength="+maxLength);
    }
    private static void ecologyAndWater() throws Exception {
        for(long seed:new long[]{42,8675309,-271828}){
            var mixed=new com.owenbard.backcountry_wilds.worldgen.WorldgenContext(seed,"all",List.of("northern_divide","tropical_archipelago"),3,6,5);
            int collars=0,transitions=0;double largest=0;
            for(int x=-6000;x<=6000;x+=32){
                double raw=mixed.surface.divideInfluence(x,512),nativeForest=mixed.vegetation.ecology().influenceAt(x,512,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE);
                var weights=mixed.vegetation.ecology().influencesAt(x,512);
                check(Math.abs(weights.stream().mapToDouble(w->w.weight()).sum()-1)<1e-9,"Forest collar weights do not sum to one");
                if(raw>.15&&raw<.85&&nativeForest>raw+.12)collars++;
                double neighbor=mixed.vegetation.ecology().influenceAt(x+1,512,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE);
                largest=Math.max(largest,Math.abs(neighbor-nativeForest));
                if(nativeForest>.05&&nativeForest<.95)transitions++;
            }
            check(collars>5&&transitions>20&&largest<.015,"Missing gradual mountain forest approach: collars="+collars+" transitions="+transitions+" delta="+largest);
            System.out.println("FOREST COLLARS seed="+seed+" collarSamples="+collars+" mixedSamples="+transitions+" oneBlockDelta="+largest);
            for(String family:new String[]{"northern_divide","granite_highlands"}){
                var w=new com.owenbard.backcountry_wilds.worldgen.WorldgenContext(seed,family,null,3,6,5);int candidates=0,wet=0;
                for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++){
                    var candidate=w.terrain.alpineBasins().descriptorAt(cx,cz);if(candidate.isEmpty())continue;candidates++;
                    var b=candidate.get();if(wet>=2)continue;
                    var water=w.hydrology.columnAt(b.x(),b.z());
                    check(water.wet()&&water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.ALPINE_LAKE,"Scoured alpine basin did not fill at its shared plane");
                    check(water.waterY()==b.level()&&water.bedY()<b.level()&&w.terrain.waterProtectionAt(b.x(),b.z())==1,"Tarn metadata/terrain mismatch");
                    for(int dx=-100;dx<=100;dx++)for(int dz=-100;dz<=100;dz++) {
                        int x=b.x()+dx,z=b.z()+dz,plane=w.terrain.alpineLakePlaneAt(x,z);if(plane<0||w.terrain.elevationAt(x,z)>=plane)continue;
                        for(int[] o:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){
                            int nx=x+o[0],nz=z+o[1];
                            check(w.terrain.elevationAt(nx,nz)>=plane||w.terrain.alpineLakePlaneAt(nx,nz)==plane,"Tarn spills outside its terrain envelope");
                        }
                    }
                    wet++;
                }
                check(candidates>0&&wet>0,"No additional alpine lakes in bounded "+family+" survey");
                System.out.println("ALPINE TARN seed="+seed+" family="+family+" descriptors="+candidates+" fullyChecked="+wet);
            }
        }
    }
}
