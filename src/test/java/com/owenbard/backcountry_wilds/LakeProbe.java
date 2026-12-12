package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
/** Developer-only: plains glacial lake columns on a coarse grid. Args: seed span */
public final class LakeProbe{private LakeProbe(){}
 public static void main(String[] a){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
  var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,15,24);int span=Integer.parseInt(a[1]);int lake=0,plains=0;var seen=new java.util.ArrayList<int[]>();
  for(int x=-span;x<=span;x+=100)for(int z=-span;z<=span;z+=100){
   if(w.provinces.influenceAt(x,z,TerrainStyle.MEADOW_PLAINS)<.5)continue;plains++;
   int p=w.terrain.oceanPlaneAt(x,z);if(p<0)continue;lake++;
   boolean near=false;for(var s:seen)if(Math.hypot(s[0]-x,s[1]-z)<1500)near=true;
   if(!near){seen.add(new int[]{x,z});System.out.println("LAKE at "+x+" "+z+" level="+p+" ground="+w.terrain.elevationAt(x,z)+" type="+w.hydrology.columnAt(x,z).type());}}
  System.out.printf("LAKE plains=%d lakeCols=%d share=%.3f lakes=%d%n",plains,lake,lake/(double)Math.max(1,plains),seen.size());}}
