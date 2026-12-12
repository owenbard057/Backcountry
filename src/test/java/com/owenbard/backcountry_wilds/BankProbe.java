package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: final surface height across a line. Args: seed terrain x0 z0 x1 z1 */
public final class BankProbe{private BankProbe(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,17,Integer.parseInt(a[1]));
 int x0=Integer.parseInt(a[2]),z0=Integer.parseInt(a[3]),x1=Integer.parseInt(a[4]),z1=Integer.parseInt(a[5]);int n=Math.max(Math.abs(x1-x0),Math.abs(z1-z0));
 StringBuilder sb=new StringBuilder();
 for(int i=0;i<=n;i++){int x=x0+(x1-x0)*i/n,z=z0+(z1-z0)*i/n;var c=w.hydrology.columnAt(x,z);sb.append(c.wet()?"~"+c.waterY():""+c.bedY()).append(' ');}
 System.out.println("BANK "+sb);}}
