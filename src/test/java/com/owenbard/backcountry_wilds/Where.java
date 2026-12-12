package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: elevation and province at points. Args: seed x z [x z ...] */
public final class Where{private Where(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,Integer.getInteger("terrain",28));
 for(int i=1;i+1<a.length;i+=2){int x=Integer.parseInt(a[i]),z=Integer.parseInt(a[i+1]);System.out.println("WHERE "+x+" "+z+" y="+w.terrain.elevationAt(x,z)+" dem="+w.terrain.regionalDemAt(x,z)+" water="+w.surface.sampleAt(x,z).water()+" snowy="+w.provinces.snowyAt(x,z)+" "+w.provinces.describeAt(x,z));}}}
