package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
/** Developer-only: sea shore points (land next to ocean water) by province. Args: seed span */
public final class CoastProbe{private CoastProbe(){}
 public static void main(String[] a){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
  var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,15,24);int span=Integer.parseInt(a[1]);
  var found=new java.util.HashMap<String,Integer>();
  for(int x=-span;x<=span;x+=64)for(int z=-span;z<=span;z+=64){
   boolean sea=w.terrain.oceanPlaneAt(x,z)>=0,east=w.terrain.oceanPlaneAt(x+64,z)>=0;
   if(sea==east)continue;
   String p=w.provinces.describeAt(x,z).split(" [0-9]")[0];
   int n=found.merge(p,1,Integer::sum);
   if(n<=3)System.out.println("COAST "+p+" at "+x+" "+z+" seaWest="+sea);}
  found.forEach((k,v)->System.out.println("COAST count "+k+" "+v));}}
