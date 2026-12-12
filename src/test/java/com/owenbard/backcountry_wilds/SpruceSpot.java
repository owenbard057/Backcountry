package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
public final class SpruceSpot{private SpruceSpot(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,17,26);
 for(int r=0;r<=40;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;int x=i*96,z=j*96;
  var v=w.surface.sampleAt(x,z).vegetation();
  if(v.primarySpecies().name().equals(a.length>1?a[1]:"SPRUCE")&&v.canopyDensity()>.3&&w.surface.rainforestInfluence(x,z)<.1&&!w.provinces.snowyAt(x,z)){
   System.out.println("SPOT "+x+" "+z+" y="+w.terrain.elevationAt(x,z)+" canopy="+v.canopyDensity()+" "+w.provinces.describeAt(x,z));return;}}}}
