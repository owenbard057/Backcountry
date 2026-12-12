package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: butte real places and how deep cuts (slots, drainage) score their base ring. Args: seed cx cz radius */
public final class ButteSlots{private ButteSlots(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,Integer.getInteger("terrain",28));var red=w.terrain.redCanyon();
 int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);int cell=com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain.PLACE_CELL;
 for(int gx=Math.floorDiv(cx-r,cell);gx<=Math.floorDiv(cx+r,cell);gx++)for(int gz=Math.floorDiv(cz-r,cell);gz<=Math.floorDiv(cz+r,cell);gz++){
  var p=red.placeInCell(gx,gz);if(p==null||!p.id().startsWith("butte_"))continue;
  // Count base-ring columns sitting 8+ blocks below the median of their 24-block neighbourhood (trenches).
  int trench=0,n=0;double worst=0;int wx=0,wz=0;
  for(int x=p.x()-1200;x<=p.x()+1200;x+=6)for(int z=p.z()-1200;z<=p.z()+1200;z+=6){
   var s=red.sampleAt(x,z);if(s.butte()<.02||s.butte()>.5)continue;n++;
   double h=s.height(),m=(red.sampleAt(x+12,z).height()+red.sampleAt(x-12,z).height()+red.sampleAt(x,z+12).height()+red.sampleAt(x,z-12).height())/4;
   if(m-h>8){trench++;if(m-h>worst){worst=m-h;wx=x;wz=z;}}}
  System.out.println("BUTTE "+p.id()+" at "+p.x()+" "+p.z()+" baseCols="+n+" trench="+trench+" worst="+(int)worst+" at "+wx+" "+wz);}}}
