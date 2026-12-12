package com.owenbard.backcountry_wilds;

import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import javax.imageio.ImageIO;

/**
 * Developer-only: Java port of {@code tools/topo/build_ranges23.py} for single ranges, used for the
 * terrain 24 overlay set {@code ranges24}. Same crop fit, supersampling, despiking, base and file
 * format; a spec can add key summits and lift the length cap.
 *
 * <p>Args: outDir cacheDir
 */
public final class Ranges24Builder {
    private Ranges24Builder(){}

    record Spec(String id,String name,double lat,double lon,double lengthKm,double widthKm,int w,int h,double cell,double axis,
                double[][] keys,double maxLengthKm,int targetCells) {}

    static final double MAX_WIDTH_KM=26,KEY_MARGIN_KM=6,GROW=1.35,MIN_CELL_M=72;
    static final int ZOOM=12;

    /** Terrain 24: the Wind River crop reaches Squaretop Mountain and Green River Lakes at its northwest end. */
    static final List<Spec> SPECS=List.of(
        new Spec("wind_river","Wind River Range, Wyoming",43.1,-109.58,62,34,208,114,149,-57.4,
            new double[][]{{43.184,-109.654},{43.125,-109.618},{43.17,-109.66},{42.93,-109.42},{43.2236,-109.7908}},56,750),
        // Port check: the terrain 23 parameters, compared against ranges23/wind_river.bct.
        new Spec("check_wind_river","Wind River Range, Wyoming",43.1,-109.58,62,34,208,114,149,-57.4,
            new double[][]{{43.184,-109.654},{43.125,-109.618},{43.17,-109.66},{42.93,-109.42}},42,560));

    private static final Map<String,float[]> TILES=new HashMap<>();
    private static Path cache;
    private static final HttpClient HTTP=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();

    static synchronized float[] tile(int z,int x,int y) throws Exception {
        String key=z+"_"+x+"_"+y;
        var t=TILES.get(key);if(t!=null)return t;
        Path file=cache.resolve(key+".png");
        if(!Files.exists(file)) {
            var request=HttpRequest.newBuilder(URI.create("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/"+z+"/"+x+"/"+y+".png")).build();
            byte[] data=null;
            for(int attempt=0;attempt<4&&data==null;attempt++) {
                var response=HTTP.send(request,HttpResponse.BodyHandlers.ofByteArray());
                if(response.statusCode()==200)data=response.body();
            }
            if(data==null)throw new IllegalStateException("tile "+key);
            Files.write(file,data);
        }
        var image=ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(file)));
        t=new float[256*256];
        for(int j=0;j<256;j++)for(int i=0;i<256;i++){int rgb=image.getRGB(i,j);
            t[j*256+i]=(float)(((rgb>>16)&255)*256+((rgb>>8)&255)+(rgb&255)/256.0-32768);}
        TILES.put(key,t);
        return t;
    }

    static double sample(double lat,double lon,int z) throws Exception {
        int n=1<<z;
        double px=(lon+180)/360*n*256-.5;
        double lr=Math.toRadians(lat);
        double py=(1-Math.log(Math.tan(lr)+1/Math.cos(lr))/Math.PI)/2*n*256-.5;
        long x0=(long)Math.floor(px),y0=(long)Math.floor(py);double fx=px-x0,fy=py-y0;
        return at(x0,y0,z)*(1-fx)*(1-fy)+at(x0+1,y0,z)*fx*(1-fy)+at(x0,y0+1,z)*(1-fx)*fy+at(x0+1,y0+1,z)*fx*fy;
    }
    static double at(long xx,long yy,int z) throws Exception {
        int n=1<<z;long tx=Math.floorDiv(xx,256),ty=Math.floorDiv(yy,256);
        return tile(z,(int)Math.floorMod(tx,n),(int)ty)[(int)(yy-ty*256)*256+(int)(xx-tx*256)];
    }

    /** Elevation grid [across][along] over a rotated crop centred on lat/lon. */
    static double[][] cropGrid(double lat,double lon,double axisDeg,double alongM,double acrossM,double cellM,int z) throws Exception {
        int w=(int)Math.round(alongM/cellM),h=(int)Math.round(acrossM/cellM);
        double ux=Math.cos(Math.toRadians(axisDeg)),uy=Math.sin(Math.toRadians(axisDeg));
        double[][] e=new double[h][w];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            double a=(i+.5-w/2.0)*cellM,c=(j+.5-h/2.0)*cellM;
            double east=a*ux-c*uy,north=a*uy+c*ux;
            e[j][i]=sample(lat+north/111320.0,lon+east/(111320.0*Math.cos(Math.toRadians(lat))),z);
        }
        return e;
    }

    static int despike(double[][] e,double cell) {
        int h=e.length,w=e[0].length,bad=0;double limit=Math.max(250,6*cell);
        double[][] med=new double[h][w];double[] win=new double[25];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){int k=0;
            // scipy median_filter, mode 'reflect' (d c b a | a b c d)
            for(int b=-2;b<=2;b++)for(int a=-2;a<=2;a++)win[k++]=e[reflect(j+b,h)][reflect(i+a,w)];
            Arrays.sort(win);med[j][i]=win[12];}
        for(int j=0;j<h;j++)for(int i=0;i<w;i++)if(Math.abs(e[j][i]-med[j][i])>limit){e[j][i]=med[j][i];bad++;}
        return bad;
    }
    static int reflect(int i,int n){if(i<0)return -i-1;if(i>=n)return 2*n-i-1;return i;}

    public static void main(String[] args) throws Exception {
        Path out=Path.of(args[0]);cache=Path.of(args[1]);Files.createDirectories(out);Files.createDirectories(cache);
        var index=new ArrayList<String>();
        for(var s:SPECS) {
            double ux=Math.cos(Math.toRadians(s.axis())),uy=Math.sin(Math.toRadians(s.axis()));
            var pts=new ArrayList<double[]>();
            double cell0=150;
            var e0=cropGrid(s.lat(),s.lon(),s.axis(),s.lengthKm()*1000,s.widthKm()*1000,cell0,11);despike(e0,cell0);
            int bj=0,bi=0;for(int j=0;j<e0.length;j++)for(int i=0;i<e0[0].length;i++)if(e0[j][i]>e0[bj][bi]){bj=j;bi=i;}
            pts.add(new double[]{(bi+.5-e0[0].length/2.0)*cell0,(bj+.5-e0.length/2.0)*cell0});
            for(var k:s.keys()){double n=(k[0]-s.lat())*111320.0,e=(k[1]-s.lon())*111320.0*Math.cos(Math.toRadians(s.lat()));
                pts.add(new double[]{e*ux+n*uy,-e*uy+n*ux});}
            double minA=1e18,maxA=-1e18,minC=1e18,maxC=-1e18;
            for(var p:pts){minA=Math.min(minA,p[0]);maxA=Math.max(maxA,p[0]);minC=Math.min(minC,p[1]);maxC=Math.max(maxC,p[1]);}
            double ca=(minA+maxA)/2,cc=(minC+maxC)/2;
            double length=Math.min(Math.max(maxA-minA+2*KEY_MARGIN_KM*1000,s.w()*s.cell()*GROW),s.maxLengthKm()*1000);
            double width=Math.min(Math.min(Math.max(maxC-minC+2*KEY_MARGIN_KM*1000,s.h()*s.cell()*GROW),MAX_WIDTH_KM*1000),length*.75);
            double east=ca*ux-cc*uy,north=ca*uy+cc*ux;
            double lat=s.lat()+north/111320.0,lon=s.lon()+east/(111320.0*Math.cos(Math.toRadians(s.lat())));
            double cell=Math.max(MIN_CELL_M,length/s.targetCells());
            int w=(int)Math.round(length/cell),h=(int)Math.round(width/cell);
            var sub=cropGrid(lat,lon,s.axis(),w*cell,h*cell,cell/3,ZOOM);
            double[][] e=new double[h][w];
            for(int j=0;j<h;j++)for(int i=0;i<w;i++){double sum=0;for(int b=0;b<3;b++)for(int a=0;a<3;a++)sum+=sub[j*3+b][i*3+a];e[j][i]=sum/9;}
            int spikes=despike(e,cell);
            double[] flat=new double[w*h];int q=0;for(var row:e)for(double v:row)flat[q++]=v;Arrays.sort(flat);
            double base=flat[(int)(flat.length*.04)],top=flat[flat.length-1],relief=top-base;
            float[] r=new float[w*h];double max=0;
            for(int j=0;j<h;j++)for(int i=0;i<w;i++){double v=Math.clamp((e[j][i]-base)/relief,0,1);r[j*w+i]=(float)v;max=Math.max(max,v);}
            for(int i=0;i<r.length;i++)r[i]/=max;
            try(var o=new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(out.resolve(s.id()+".bct"))))) {
                o.writeInt(0x42435452);o.writeShort(2);o.writeShort(w);o.writeShort(h);o.writeFloat((float)cell);o.writeFloat((float)relief);
                for(int j=0;j<h;j++){long prev=0;for(int i=0;i<w;i++){long v=Math.round(Math.clamp(r[j*w+i],0,1)*relief*4);
                    long d=v-prev;if(Math.abs(d)>=32768)throw new IllegalStateException("delta");o.writeShort((int)d);prev=v;}}
            }
            index.add(String.format(Locale.ROOT,"%s %d %d %.1f %.0f %.0f %.1f %s",s.id(),w,h,cell,relief,base,s.axis(),s.name()));
            System.out.printf(Locale.ROOT,"TEMPLATE %s %dx%d cell=%.0fm %.1fx%.1fkm centre=%.4f,%.4f relief=%.0f base=%.0f spikes=%d%n",
                s.id(),w,h,cell,w*cell/1000,h*cell/1000,lat,lon,relief,base,spikes);
            for(var k:s.keys()){double n=(k[0]-lat)*111320.0,ee=(k[1]-lon)*111320.0*Math.cos(Math.toRadians(lat));
                System.out.printf(Locale.ROOT,"  key %.4f,%.4f along=%.0f across=%.0f of %.0f,%.0f%n",k[0],k[1],ee*ux+n*uy,-ee*uy+n*ux,w*cell/2,h*cell/2);}
        }
        Files.write(out.resolve("index.txt"),(String.join("\n",index)+"\n").getBytes());
    }
}
