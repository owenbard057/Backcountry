package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
/** Developer-only: where one province style holds over half the weight. Args: seed layout style cx cz span step out.png */
public final class StyleMask{private StyleMask(){}public static void main(String[] a)throws Exception{
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,Integer.parseInt(a[1]),18,29);var style=com.owenbard.backcountry_wilds.terrain.TerrainStyle.valueOf(a[2]);
 int cx=Integer.parseInt(a[3]),cz=Integer.parseInt(a[4]),span=Integer.parseInt(a[5]),step=Integer.parseInt(a[6]),n=span/step;
 var img=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);
 java.util.stream.IntStream.range(0,n).parallel().forEach(r->{for(int c=0;c<n;c++){double v=w.provinces.influenceAt(cx-span/2+c*step,cz-span/2+r*step,style);int g=(int)(255*(1-v));img.setRGB(c,r,(v>.5?0x206040:0xf0f0e0)^0);}});
 javax.imageio.ImageIO.write(img,"png",new java.io.File(a[7]));System.out.println("MASK done");}}
