package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
public final class BasinFind{private BasinFind(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,17,26);int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);
 int minx=1<<30,maxx=-minx,minz=minx,maxz=-minx,c=0;
 for(int x=cx-r;x<=cx+r;x+=8)for(int z=cz-r;z<=cz+r;z+=8){var col=w.hydrology.columnAt(x,z);if(col.type().name().equals("LAKE")){c++;minx=Math.min(minx,x);maxx=Math.max(maxx,x);minz=Math.min(minz,z);maxz=Math.max(maxz,z);}}
 System.out.println("BASIN n="+c+" x "+minx+".."+maxx+" z "+minz+".."+maxz);}}
