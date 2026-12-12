package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
public final class SnowBox{private SnowBox(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,28);int n=0;
 for(int x=Integer.parseInt(a[1]);x<Integer.parseInt(a[3]);x+=16)for(int z=Integer.parseInt(a[2]);z<Integer.parseInt(a[4]);z+=16){var s=w.surface.sampleAt(x,z);if(s.snow()&&n++<5)System.out.println("SNOWAT "+x+" "+z+" top="+s.top()+" y="+s.water().bedY()+" water="+s.water().type()+" snowiness="+w.provinces.snowinessAt(x,z)+" "+w.provinces.describeAt(x,z));}
 System.out.println("SNOWAT total="+n);}}
