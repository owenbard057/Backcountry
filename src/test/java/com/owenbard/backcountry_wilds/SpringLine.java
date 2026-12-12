package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: water along a line from a creek head upstream. Args: seed hx hz nx nz */
public final class SpringLine{private SpringLine(){}
 public static void main(String[] a){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
  var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,15,26);double hx=Double.parseDouble(a[1]),hz=Double.parseDouble(a[2]),nx=Double.parseDouble(a[3]),nz=Double.parseDouble(a[4]);
  double vx=nx-hx,vz=nz-hz,l=Math.hypot(vx,vz);vx/=l;vz/=l;
  for(int s=6;s>=-22;s-=2){int x=(int)Math.round(hx+vx*s),z=(int)Math.round(hz+vz*s);var c=w.hydrology.columnAt(x,z);
   System.out.printf("LINE s=%d %d %d ground=%d bed=%d water=%d %s moist=%.2f%n",s,x,z,w.terrain.elevationAt(x,z),c.bedY(),c.waterY(),c.type(),c.bankMoisture());}}}
