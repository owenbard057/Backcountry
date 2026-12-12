package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
/** Developer-only: creek heads and their water at terrain 25 vs 26. Args: seed cellX cellZ */
public final class SpringProbe{private SpringProbe(){}
 public static void main(String[] a)throws Exception{SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
  long seed=Long.parseLong(a[0]);int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]);
  var o=new WorldgenContext(seed,"all",null,11,15,25);var w=new WorldgenContext(seed,"all",null,11,15,26);
  var f=w.hydrology.getClass().getDeclaredField("watershed");f.setAccessible(true);
  var ws=(com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine)f.get(w.hydrology);
  int shown=0;
  for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)for(var c:ws.coursesAt(cx+i,cz+j)){
   var h=c.points().getFirst();int x=(int)Math.round(h.x()),z=(int)Math.round(h.z());
   if(shown++>=6)continue;
   var p1=c.points().get(Math.min(1,c.points().size()-1));
   System.out.printf("SPRING head %d %d level=%d ground=%d lakeFed=%s next=%.0f,%.0f old=%s new=%s up=%s%n",x,z,h.level(),w.terrain.elevationAt(x,z),c.lakeFed(),p1.x(),p1.z(),o.hydrology.columnAt(x,z),w.hydrology.columnAt(x,z),
     w.hydrology.columnAt((int)Math.round(2*h.x()-p1.x()),(int)Math.round(2*h.z()-p1.z())));}
  System.out.println("SPRING courses="+shown);}}
