package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.hydrology.engine.ConnectedDrainage;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Developer-only: surveys the perennial river and stream courses over a block of drainage cells
 * and draws them over a hillshade, to judge river length and how natural their shapes are.
 *
 * Args: seed terrain layout env centreX centreZ halfCells step out.png
 * Prints course count, length stats (path and straight-line), sinuosity, and the mean heading
 * change per 32 blocks (angular, kinked courses score high; smooth bends score low).
 */
public final class RiverSurvey {
    private RiverSurvey(){}
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]),layout=Integer.parseInt(args[2]),env=Integer.parseInt(args[3]);
        int centreX=Integer.parseInt(args[4]),centreZ=Integer.parseInt(args[5]),half=Integer.parseInt(args[6]),step=Integer.parseInt(args[7]);
        Path out=Path.of(args[8]);
        var world=new WorldgenContext(seed,"all",null,layout,env,terrain);
        var field=world.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);var watershed=field.get(world.hydrology);
        var coursesAt=watershed.getClass().getMethod("coursesAt",int.class,int.class);
        var diagnostics=watershed.getClass().getMethod("routeDiagnostics");
        int cell=Integer.parseInt(System.getProperty("cell","2048"));
        int ccx=Math.floorDiv(centreX,cell),ccz=Math.floorDiv(centreZ,cell);
        long started=System.nanoTime();
        var all=new ArrayList<ConnectedDrainage.Course>();
        var cells=new ArrayList<int[]>();
        for(int dx=-half;dx<half;dx++)for(int dz=-half;dz<half;dz++)cells.add(new int[]{ccx+dx,ccz+dz});
        var lists=cells.parallelStream().map(c->{try{@SuppressWarnings("unchecked") var l=(List<ConnectedDrainage.Course>)coursesAt.invoke(watershed,c[0],c[1]);return l;}catch(Exception e){throw new RuntimeException(e);}}).toList();
        for(var l:lists)all.addAll(l);
        double seconds=(System.nanoTime()-started)/1e9;
        var lengths=new ArrayList<Double>();var spans=new ArrayList<Double>();double turnSum=0,turnLen=0,sinSum=0;int rivers=0;
        for(var c:all){
            var p=c.points();lengths.add(c.length());
            var a=p.getFirst();var b=p.getLast();double span=Math.hypot(b.x()-a.x(),b.z()-a.z());spans.add(span);
            sinSum+=c.length()/Math.max(1,span);
            if(p.getLast().width()>=7)rivers++;
            // Resample every 32 blocks of path and measure heading change.
            var rs=new ArrayList<double[]>();double acc=0;rs.add(new double[]{a.x(),a.z()});
            for(int i=1;i<p.size();i++){acc+=Math.hypot(p.get(i).x()-p.get(i-1).x(),p.get(i).z()-p.get(i-1).z());if(acc>=32){rs.add(new double[]{p.get(i).x(),p.get(i).z()});acc=0;}}
            for(int i=2;i<rs.size();i++){
                double h1=Math.atan2(rs.get(i-1)[1]-rs.get(i-2)[1],rs.get(i-1)[0]-rs.get(i-2)[0]),h2=Math.atan2(rs.get(i)[1]-rs.get(i-1)[1],rs.get(i)[0]-rs.get(i-1)[0]);
                double d=Math.abs(Math.IEEEremainder(h2-h1,2*Math.PI));turnSum+=Math.toDegrees(d);turnLen++;
            }
        }
        lengths.sort(null);spans.sort(null);
        System.out.printf("SURVEY cells=%d courses=%d rivers(width>=7)=%d built=%.1fs%n",cells.size(),all.size(),rivers,seconds);
        if(!all.isEmpty())System.out.printf("SURVEY length median=%.0f p75=%.0f p90=%.0f max=%.0f total=%.0f  span median=%.0f p90=%.0f  sinuosity=%.3f  turn/32=%.1fdeg%n",
            q(lengths,.5),q(lengths,.75),q(lengths,.9),lengths.getLast(),lengths.stream().mapToDouble(d->d).sum(),q(spans,.5),q(spans,.9),sinSum/all.size(),turnSum/Math.max(1,turnLen));
        System.out.println("SURVEY diagnostics(main thread) "+diagnostics.invoke(watershed));
        if(step<=0)return;
        int size=half*2*cell/step,x0=(ccx-half)*cell,z0=(ccz-half)*cell;
        var heights=new int[size*size];
        IntStream.range(0,size).parallel().forEach(j->{for(int i=0;i<size;i++)heights[j*size+i]=world.terrain.elevationAt(x0+i*step,z0+j*step);});
        var image=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);
        for(int j=0;j<size;j++)for(int i=0;i<size;i++){
            int h=heights[j*size+i];
            int hx=heights[j*size+Math.min(size-1,i+1)]-heights[j*size+Math.max(0,i-1)],hz=heights[Math.min(size-1,j+1)*size+i]-heights[Math.max(0,j-1)*size+i];
            double nx=-hx/(2.0*step),nz=-hz/(2.0*step),len=Math.sqrt(nx*nx+nz*nz+1);
            double shade=Math.clamp((nx*-.6+nz*-.6+1*.55)/len/.8,.25,1.15);
            int base=h<63?0x4a6fa8:h<120?lerp(0x6f9a52,0xb8a36a,(h-63)/57.0):h<260?lerp(0xb8a36a,0x8a8580,(h-120)/140.0):lerp(0x8a8580,0xf2f2f2,Math.min(1,(h-260)/160.0));
            image.setRGB(i,j,scale(base,shade));
        }
        var g=image.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        for(var c:all){
            var p=c.points();
            for(int i=1;i<p.size();i++){
                var a=p.get(i-1);var b=p.get(i);
                g.setColor(a.width()>=7?new Color(20,60,220):new Color(40,140,255));
                g.setStroke(new BasicStroke((float)Math.max(1.2,a.width()*2/step),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                g.drawLine((int)Math.round((a.x()-x0)/step),(int)Math.round((a.z()-z0)/step),(int)Math.round((b.x()-x0)/step),(int)Math.round((b.z()-z0)/step));
            }
            var h=p.getFirst();g.setColor(Color.RED);g.fillOval((int)((h.x()-x0)/step)-2,(int)((h.z()-z0)/step)-2,4,4);
        }
        g.dispose();ImageIO.write(image,"png",out.toFile());
        System.out.println("SURVEY wrote "+out+" origin=("+x0+","+z0+") step="+step);
    }
    private static double q(List<Double> v,double f){return v.get(Math.min(v.size()-1,(int)Math.floor(f*v.size())));}
    private static int lerp(int a,int b,double t){t=Math.clamp(t,0,1);int r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t),gg=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t),bb=(int)((a&255)*(1-t)+(b&255)*t);return (r<<16)|(gg<<8)|bb;}
    private static int scale(int c,double s){int r=(int)Math.min(255,((c>>16)&255)*s),g=(int)Math.min(255,((c>>8)&255)*s),b=(int)Math.min(255,(c&255)*s);return (r<<16)|(g<<8)|b;}
}
