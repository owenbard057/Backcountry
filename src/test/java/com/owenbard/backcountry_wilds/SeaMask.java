package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
/** Developer-only: terrain 29 seas over province colours. Args: seed cx cz span step out.png */
public final class SeaMask{private SeaMask(){}public static void main(String[] a)throws Exception{
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,18,29);
 int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),span=Integer.parseInt(a[3]),step=Integer.parseInt(a[4]),n=span/step;
 var img=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);var styles=com.owenbard.backcountry_wilds.terrain.TerrainStyle.values();
 int[] col={0x909090,0xc8643c,0x2f7050,0xa0a0b0,0x30b0a0,0xb0cc60,0x707088,0x205a3c,0xd8b870,0x709040};
 var sea=new java.util.concurrent.atomic.AtomicLong();var mtn=new java.util.concurrent.atomic.AtomicLong();
 java.util.stream.IntStream.range(0,n).parallel().forEach(r->{for(int c=0;c<n;c++){int x=cx-span/2+c*step,z=cz-span/2+r*step;
  var s=w.terrain.seaAt(x,z);var p=w.provinces.weightedInfluencesAt(x,z).getFirst().province().terrain().style();
  int rgb=col[p.ordinal()%col.length];
  if(s.sea()){rgb=s.cold()?0x2c4a78:0x2f6fc0;sea.incrementAndGet();}
  else if(s.allowance()>0&&s.distance()>-150)rgb=0xf0e6b0;
  img.setRGB(c,r,rgb);}});
 javax.imageio.ImageIO.write(img,"png",new java.io.File(a[5]));System.out.printf("SEA share %.3f%n",sea.get()/(double)(n*n));}}
