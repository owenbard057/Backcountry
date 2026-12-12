package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: compares final ground with the red canyon sample across a salt flat. Args: seed cx cz */
public final class SaltFlatness{private SaltFlatness(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,18,29);int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]);
 for(int d=-300;d<=300;d+=25){int x=cx+d,z=cz-500;var s=w.terrain.redCanyon().saltAt(x,z);
  System.out.printf("FLAT %d %d w=%.2f salt=%.2f red=%.2f final=%d precise=%.2f%n",x,z,s.weight(),s.salt(),w.terrain.redCanyon().sampleAt(x,z).height(),w.terrain.elevationAt(x,z),w.terrain.sampleAt(x,z).preciseElevation());}}}
