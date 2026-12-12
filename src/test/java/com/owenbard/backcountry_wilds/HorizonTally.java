package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
public final class HorizonTally{private HorizonTally(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,18,27);int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);
 var m=new java.util.TreeMap<String,Integer>();
 for(int x=cx-r;x<=cx+r;x+=32)for(int z=cz-r;z<=cz+r;z+=32){var c=com.owenbard.backcountry_wilds.integration.WildsHorizonSampler.sample(w,x,z);m.merge(c.surface().getBlock().toString()+(c.groundY()>350?" high":""),1,Integer::sum);}
 System.out.println("TALLY "+m);}}
