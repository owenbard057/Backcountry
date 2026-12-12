package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Developer-only: hypsometric relief map with soft hillshade and 100-block contours, to judge
 * range layouts. Args: seed terrain cx cz span step out.png [steep: marks grades over 2.5 red]
 */
public final class TopoLook {
    private TopoLook(){}
    /** -Dlook.top (colour range above Y60, default 1500) and -Dlook.contour (default 100) suit low country. */
    private static final double TOP=Double.parseDouble(System.getProperty("look.top","1500")),CONTOUR=Double.parseDouble(System.getProperty("look.contour","100"));
    public static void main(String[] a) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(a[0]);int terrain=Integer.parseInt(a[1]);
        int cx=Integer.parseInt(a[2]),cz=Integer.parseInt(a[3]),span=Integer.parseInt(a[4]),step=Integer.parseInt(a[5]);
        int n=span/step;double[][] h=new double[n][n];
        var local=ThreadLocal.withInitial(()->new WorldgenContext(seed,"all",null,8,12,terrain));
        IntStream.range(0,n).parallel().forEach(r->{var w=local.get();for(int c=0;c<n;c++)h[r][c]=w.terrain.sampleAt(cx-span/2+c*step,cz-span/2+r*step).preciseElevation();});
        var img=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);
        double max=0;
        for(int r=0;r<n;r++)for(int c=0;c<n;c++) {
            max=Math.max(max,h[r][c]);
            int r0=Math.max(0,r-1),r1=Math.min(n-1,r+1),c0=Math.max(0,c-1),c1=Math.min(n-1,c+1);
            double gx=(h[r][c1]-h[r][c0])/((c1-c0)*step),gz=(h[r1][c]-h[r0][c])/((r1-r0)*step);
            double shade=Math.clamp(.78+.32*(-gx*.6-gz*.8)/Math.sqrt(1+gx*gx+gz*gz),.35,1.1);
            double t=Math.clamp((h[r][c]-60)/TOP,0,1);
            double[] col=t<.12?mix(new double[]{90,140,80},new double[]{150,170,100},t/.12):t<.35?mix(new double[]{150,170,100},new double[]{170,140,100},(t-.12)/.23)
                :t<.6?mix(new double[]{170,140,100},new double[]{150,140,135},(t-.35)/.25):mix(new double[]{150,140,135},new double[]{250,250,255},(t-.6)/.4);
            boolean contour=Math.floor(h[r][c]/CONTOUR)!=Math.floor(h[r][c1]/CONTOUR)||Math.floor(h[r][c]/CONTOUR)!=Math.floor(h[r1][c]/CONTOUR);
            double k=contour?.72:1;
            if(a.length>7&&Math.max(Math.abs(gx),Math.abs(gz))>2.5){col=new double[]{230,40,40};k=1;shade=1;}
            img.setRGB(c,r,((int)Math.clamp(col[0]*shade*k,0,255)<<16)|((int)Math.clamp(col[1]*shade*k,0,255)<<8)|(int)Math.clamp(col[2]*shade*k,0,255));
        }
        ImageIO.write(img,"png",new File(a[6]));
        System.out.printf("TOPOLOOK %s max=%.0f%n",a[6],max);
    }
    private static double[] mix(double[] a,double[] b,double t){return new double[]{a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,a[2]+(b[2]-a[2])*t};}
}
