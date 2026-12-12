package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
/** Developer-only: shaded relief of terrain elevation. Args: seed terrain cx cz span step out.png */
public final class ReliefLook{private ReliefLook(){}public static void main(String[] a)throws Exception{
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 int t=Integer.parseInt(a[1]);var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,t>=28?12:11,18,t);
 int cx=Integer.parseInt(a[2]),cz=Integer.parseInt(a[3]),span=Integer.parseInt(a[4]),step=Integer.parseInt(a[5]);int n=span/step;
 double[][] h=new double[n+2][n+2];
 java.util.stream.IntStream.range(0,n+2).parallel().forEach(r->{for(int c=0;c<n+2;c++)h[r][c]=w.terrain.elevationAt(cx-span/2+(c-1)*step,cz-span/2+(r-1)*step);});
 double lo=1e9,hi=-1e9;for(var row:h)for(double v:row){lo=Math.min(lo,v);hi=Math.max(hi,v);}
 var img=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);
 for(int r=0;r<n;r++)for(int c=0;c<n;c++){double dx=(h[r+1][c+2]-h[r+1][c])/(2.0*step),dz=(h[r+2][c+1]-h[r][c+1])/(2.0*step);
  double shade=Math.clamp(.6+(-dx-dz)*.9,0.05,1.2);double e=(h[r+1][c+1]-lo)/Math.max(1,hi-lo);
  boolean wet=Boolean.getBoolean("water")&&w.surface.sampleAt(cx-span/2+c*step,cz-span/2+r*step).water().wet();
  if(wet){img.setRGB(c,r,(int)(40*shade)<<16|(int)(90*shade)<<8|(int)Math.min(255,200*shade));continue;}
  int R=(int)Math.clamp((150+e*90)*shade,0,255),G=(int)Math.clamp((110+e*80)*shade,0,255),B=(int)Math.clamp((80+e*70)*shade,0,255);img.setRGB(c,r,R<<16|G<<8|B);}
 javax.imageio.ImageIO.write(img,"png",new java.io.File(a[6]));System.out.println("RELIEF "+lo+".."+hi);}}
