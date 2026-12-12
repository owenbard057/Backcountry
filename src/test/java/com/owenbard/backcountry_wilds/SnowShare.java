package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: snow share above the treeline. Args: seed env cx cz half */
public final class SnowShare{private SnowShare(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,Integer.parseInt(a[1]),29);int cx=Integer.parseInt(a[2]),cz=Integer.parseInt(a[3]),h=Integer.parseInt(a[4]);
 int[] all=new int[5],snow=new int[5],steepAll=new int[5],steepSnow=new int[5];
 for(int x=cx-h;x<=cx+h;x+=8)for(int z=cz-h;z<=cz+h;z+=8){double lim=w.vegetation.alpineEcology().upperLimitAt(x,z);if(!Double.isFinite(lim))continue;
  double above=w.terrain.sampleAt(x,z).preciseElevation()-lim;if(above<-60)continue;int b=Math.clamp((int)((above+60)/40),0,4);var c=w.surface.sampleAt(x,z);if(c.water().wet())continue;
  all[b]++;if(c.snow())snow[b]++;if(c.slope()>1){steepAll[b]++;if(c.snow())steepSnow[b]++;}}
 for(int b=0;b<5;b++)System.out.printf("SNOWS above %d..%d: %d/%d (%.0f%%) steep %d/%d%n",b*40-60,b*40-20,snow[b],all[b],100.0*snow[b]/Math.max(1,all[b]),steepSnow[b],steepAll[b]);}}
