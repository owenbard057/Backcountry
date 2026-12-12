package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
/** Developer-only: top block after each surface stage. Args: seed x z */
public final class StageProbe{private StageProbe(){}
 public static void main(String[] a)throws Exception{SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
  var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,15,24);int x=Integer.parseInt(a[1]),z=Integer.parseInt(a[2]);
  var s=w.surface;var cls=s.getClass();
  for(String m:new String[]{"sampleUncachedAt","sampleColumnAt","sampleRawAt","sampleAt"}){var meth=cls.getDeclaredMethod(m,int.class,int.class);meth.setAccessible(true);
   System.out.println("STAGE "+m+" "+meth.invoke(s,x,z));}
  var t=cls.getDeclaredMethod("exposureThreshold",int.class,int.class);t.setAccessible(true);
  System.out.println("STAGE exposure "+w.terrain.bedrockExposureAt(x,z)+" threshold "+t.invoke(s,x,z));}}
