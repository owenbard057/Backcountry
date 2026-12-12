package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: sea stages at points. Args: seed x z ... */
public final class SeaProbe{private SeaProbe(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,18,29);
 for(int i=1;i+1<a.length;i+=2){int x=Integer.parseInt(a[i]),z=Integer.parseInt(a[i+1]);var s=w.terrain.seaAt(x,z);
  var col=w.surface.sampleAt(x,z);System.out.println("COL "+col.top()+" snow="+col.snow()+" wet="+col.water());System.out.printf("SEAP %d %d dist=%.0f allow=%.2f cold=%b base=%.1f final=%.1f elev=%d ocean=%d wet=%b prot=%.2f%n",x,z,s.distance(),s.allowance(),s.cold(),
   w.terrain.baseSampleAt(x,z).preciseElevation(),w.terrain.sampleAt(x,z).preciseElevation(),w.terrain.elevationAt(x,z),w.terrain.oceanPlaneAt(x,z),w.hydrology.columnAt(x,z).wet(),w.terrain.waterProtectionAt(x,z));}}}
