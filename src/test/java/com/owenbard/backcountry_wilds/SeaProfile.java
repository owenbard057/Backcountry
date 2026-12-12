package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: heights along a line across a coast. Args: seed x0 z0 x1 z1 step */
public final class SeaProfile{private SeaProfile(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,19,29);
 int x0=Integer.parseInt(a[1]),z0=Integer.parseInt(a[2]),x1=Integer.parseInt(a[3]),z1=Integer.parseInt(a[4]),st=Integer.parseInt(a[5]);
 int n=(int)(Math.hypot(x1-x0,z1-z0)/st);
 for(int i=0;i<=n;i++){int x=x0+(x1-x0)*i/n,z=z0+(z1-z0)*i/n;var s=w.terrain.seaAt(x,z);
  System.out.printf("P %d,%d elev=%d d=%.0f a=%.2f%n",x,z,w.terrain.elevationAt(x,z),s.distance(),s.allowance());}}}
