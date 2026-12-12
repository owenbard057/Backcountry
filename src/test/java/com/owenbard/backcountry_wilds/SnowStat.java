package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: alpine snow share above the treeline. Args: seed cx cz r */
public final class SnowStat{private SnowStat(){}public static void main(String[] a)throws Exception{
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,18,27);int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);
 var m=w.surface.getClass().getDeclaredMethod("alpineFormAt",int.class,int.class);m.setAccessible(true);
 int[] hist=new int[12];int above=0,snow=0,n=0;double maxAbove=-1e9;int maxH=0;
 for(int x=cx-r;x<=cx+r;x+=16)for(int z=cz-r;z<=cz+r;z+=16){n++;var f=m.invoke(w.surface,x,z);var am=f.getClass().getDeclaredMethod("aboveTreeline");am.setAccessible(true);double at=(double)am.invoke(f);
  int hh=w.terrain.elevationAt(x,z);if(hh>maxH){maxH=hh;System.out.println("PEAK "+x+" "+z+" "+hh);}
  if(Double.isNaN(at)||at<0)continue;above++;maxAbove=Math.max(maxAbove,at);hist[Math.min(11,(int)(at/25))]++;if(w.surface.alpineSnowAt(x,z))snow++;}
 System.out.println("SNOW n="+n+" above="+above+" snow="+snow+" maxAbove="+maxAbove+" maxH="+maxH+" hist25="+java.util.Arrays.toString(hist));}}
