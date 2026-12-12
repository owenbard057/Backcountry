package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: counts surface top blocks in a square. Args: seed cx cz half */
public final class TopCount{private TopCount(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,18,29);int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),h=Integer.parseInt(a[3]);var m=new java.util.TreeMap<String,Integer>();
 for(int x=cx-h;x<=cx+h;x+=4)for(int z=cz-h;z<=cz+h;z+=4)if(w.terrain.redCanyon().saltAt(x,z).salt()>.9)m.merge(w.surface.sampleAt(x,z).top().getBlock().toString(),1,Integer::sum);
 System.out.println("TOP "+m);}}
