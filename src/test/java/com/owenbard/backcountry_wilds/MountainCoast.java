package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: sea columns next to high ground (a range meeting the sea). Args: seed span [minH maxH] */
public final class MountainCoast{private MountainCoast(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,19,29);int span=Integer.parseInt(a[1]),found=0,lo=a.length>2?Integer.parseInt(a[2]):260,hi=a.length>3?Integer.parseInt(a[3]):9999;
 for(int x=-span;x<=span&&found<6;x+=400)for(int z=-span;z<=span&&found<6;z+=400){
  if(!w.terrain.seaAt(x,z).sea())continue;
  for(int k=0;k<8;k++){double an=k*Math.PI/4;int px=x+(int)(Math.cos(an)*1500),pz=z+(int)(Math.sin(an)*1500);
   int h=w.terrain.elevationAt(px,pz);if(h>lo&&h<hi&&w.provinces.weightedInfluencesAt(px,pz).getFirst().province().terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE){System.out.printf("COAST sea=%d,%d high=%d,%d h=%d%n",x,z,px,pz,h);found++;break;}}}}}
