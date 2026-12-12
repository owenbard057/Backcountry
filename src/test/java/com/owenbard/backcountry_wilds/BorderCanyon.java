package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: steep walls in the Red Canyon edge band (influence .2-.9). Args: seed cx cz radius */
public final class BorderCanyon{private BorderCanyon(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,28);
 int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);int n=0;
 for(int x=cx-r;x<=cx+r&&n<8;x+=16)for(int z=cz-r;z<=cz+r&&n<8;z+=16){double red=w.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS);if(red<Double.parseDouble(System.getProperty("lo",".25"))||red>Double.parseDouble(System.getProperty("hi",".85")))continue;
  int h=w.terrain.elevationAt(x,z);int lo=h;for(int k=0;k<8;k++){double ang=k*Math.PI/4;lo=Math.min(lo,w.terrain.elevationAt(x+(int)(Math.cos(ang)*20),z+(int)(Math.sin(ang)*20)));}
  if(h-lo>Integer.getInteger("drop",35)){System.out.println("WALL "+x+" "+z+" y="+h+" drop="+(h-lo)+" red="+String.format("%.2f",red));n++;}}}}
