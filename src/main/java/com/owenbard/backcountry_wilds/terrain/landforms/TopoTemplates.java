package com.owenbard.backcountry_wilds.terrain.landforms;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Relief templates made from real elevation data of famous mountain ranges (Wind River, Tetons,
 * Bighorns, North Cascades, Glacier Peak, Sierra Nevada, Alaska Range, Annapurna, the Swiss
 * Alps, Patagonia and others). Each is a grid of 0..1 relief above the range's low country with
 * its long axis along x, built offline by {@code TopoTemplateBuilder} from open DEM data (see
 * {@code backcountry_wilds_topography/DATA_ATTRIBUTION.md} in the jar). Terrain 16 ranges take their ridge and valley
 * layout from one of these; fine detail stays procedural.
 */
public final class TopoTemplates {
    private static final String ROOT="/backcountry_wilds_topography/";

    /** One range. {@code drainage} is the concave (valley-bottom) share of each cell, 0..1. */
    public static final class Template {
        private final String id, name;
        private final int width, height, summitI, summitJ;
        private final double cellMeters, reliefMeters, canyonRim;
        private final float[] relief, drainage;

        private Template(String id, String name, int width, int height, double cellMeters, double reliefMeters,
                float[] relief, float[] drainage, int summitI, int summitJ, double canyonRim) {
            this.id = id;
            this.name = name;
            this.width = width;
            this.height = height;
            this.cellMeters = cellMeters;
            this.reliefMeters = reliefMeters;
            this.relief = relief;
            this.drainage = drainage;
            this.summitI = summitI;
            this.summitJ = summitJ;
            this.canyonRim = canyonRim;
        }

        public String id() { return id; }
        public String name() { return name; }
        public int width() { return width; }
        public int height() { return height; }
        public int summitI() { return summitI; }
        public int summitJ() { return summitJ; }
        public double cellMeters() { return cellMeters; }
        public double reliefMeters() { return reliefMeters; }
        public double canyonRim() { return canyonRim; }

        /** Catmull-Rom sample in cell units; 0 outside the grid. */
        public double relief(double i,double j) { return cubic(relief,i,j); }
        public double drainage(double i,double j) { return drainage == null ? 0 : Math.clamp(bilinear(drainage,i,j),0,1); }

        private volatile float[] skirt;
        /**
         * Terrain 23: the range's surroundings, blurred over about {@code blurMeters} of real ground and
         * sampled at the nearest point of the grid, so it can be carried past the rim. A rim blends into
         * this instead of being cut to zero, which left every range on a raised plinth with a sharp edge.
         */
        public double skirt(double i,double j,double blurMeters) {
            float[] grid=skirt;
            if(grid==null) {
                synchronized(this) {
                    if(skirt==null)skirt=blur(relief,width,height,Math.max(1,(int)Math.round(blurMeters/cellMeters/1.7)));
                    grid=skirt;
                }
            }
            return Math.clamp(bilinear(grid,Math.clamp(i,0,width-1),Math.clamp(j,0,height-1)),0,1);
        }

        /** Three passes of a separable box blur (close to a Gaussian), clamped at the edges. */
        private static float[] blur(float[] source,int w,int h,int radius) {
            float[] a=source.clone(),b=new float[a.length];
            for(int pass=0;pass<3;pass++) {
                for(int j=0;j<h;j++) {
                    double sum=0;
                    for(int k=-radius;k<=radius;k++)sum+=a[j*w+Math.clamp(k,0,w-1)];
                    for(int i=0;i<w;i++) {
                        b[j*w+i]=(float)(sum/(2*radius+1));
                        sum+=a[j*w+Math.min(w-1,i+radius+1)]-a[j*w+Math.max(0,i-radius)];
                    }
                }
                for(int i=0;i<w;i++) {
                    double sum=0;
                    for(int k=-radius;k<=radius;k++)sum+=b[Math.clamp(k,0,h-1)*w+i];
                    for(int j=0;j<h;j++) {
                        a[j*w+i]=(float)(sum/(2*radius+1));
                        sum+=b[Math.min(h-1,j+radius+1)*w+i]-b[Math.max(0,j-radius)*w+i];
                    }
                }
            }
            return a;
        }

        private double cubic(float[] grid,double i,double j) {
            if(i<0||j<0||i>width-1||j>height-1)return 0;
            int i0=(int)Math.floor(i),j0=(int)Math.floor(j);double fx=i-i0,fy=j-j0;
            double result=0;
            for(int b=-1;b<=2;b++) {
                int y=Math.clamp(j0+b,0,height-1);
                double row=0;
                for(int a=-1;a<=2;a++)row+=grid[y*width+Math.clamp(i0+a,0,width-1)]*weight(a-fx);
                result+=row*weight(b-fy);
            }
            return result;
        }

        private double bilinear(float[] grid,double i,double j) {
            if(i<0||j<0||i>width-1||j>height-1)return 0;
            int i0=Math.min((int)i,width-2),j0=Math.min((int)j,height-2);double fx=i-i0,fy=j-j0;
            return (grid[j0*width+i0]*(1-fx)+grid[j0*width+i0+1]*fx)*(1-fy)+(grid[(j0+1)*width+i0]*(1-fx)+grid[(j0+1)*width+i0+1]*fx)*fy;
        }

        private static double weight(double t) {
            t=Math.abs(t);
            return t<1?1.5*t*t*t-2.5*t*t+1:t<2?-.5*t*t*t+2.5*t*t-4*t+2:0;
        }
    }

    private static final class Holder { static final List<Template> ALL=load("ranges"); }
    private static final class DetailedHolder { static final List<Template> ALL=load("ranges19"); }
    private static final class NaturalHolder { static final List<Template> ALL=load("ranges23"); }
    private static final class Natural24Holder { static final List<Template> ALL=overlay(NaturalHolder.ALL,"ranges24"); }
    private static final class CanyonHolder { static final List<Template> ALL=load("canyons"); }

    private TopoTemplates() {}

    /** Every bundled template, in index order (stable across runs: worlds depend on it). */
    public static List<Template> all() { return Holder.ALL; }

    /** Terrain 19: the same ranges in the same order, built to keep their real ridge and valley network. */
    public static List<Template> detailed() { return DetailedHolder.ALL; }

    /**
     * Terrain 23: the same ranges in the same order, cropped around each range's key summits (larger
     * crops), real linear heights on about 75 m cells, no blur or relief damping, faded only at the rim.
     * Built by {@code tools/topo/build_ranges23.py}.
     */
    public static List<Template> natural() { return NaturalHolder.ALL; }

    /** Terrain 24: the terrain 23 set with the templates in {@code ranges24} replaced (the Wind River crop reaches Squaretop). */
    public static List<Template> natural24() { return Natural24Holder.ALL; }

    private static List<Template> overlay(List<Template> base,String set) {
        var replaced=new java.util.HashMap<String,Template>();
        for(var t:load(set))replaced.put(t.id(),t);
        List<Template> out=new ArrayList<>();
        for(var t:base)out.add(replaced.getOrDefault(t.id(),t));
        return List.copyOf(out);
    }

    /** Red Canyon Country set (terrain 17): ids start with canyon_, butte_ or desert_. Index order matters as for ranges. */
    public static List<Template> canyons() { return CanyonHolder.ALL; }
    private static final class SaltHolder { static final List<Template> ALL=load("salt"); }
    /** Terrain 29: salt-flat places (rugged peaks standing in playas), in index order. */
    public static List<Template> salts() { return SaltHolder.ALL; }

    private static List<Template> load(String set) {
        List<Template> templates=new ArrayList<>();
        try(var index=open(set+"/index.txt");var reader=new BufferedReader(new InputStreamReader(index,StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                line=line.strip();
                if(line.isEmpty()||line.startsWith("#"))continue;
                String[] parts=line.split(" ",8);
                templates.add(read(set,parts[0],parts.length>7?parts[7]:parts[0]));
            }
        } catch(IOException e) {
            throw new UncheckedIOException("Could not load Backcountry "+set+" templates",e);
        }
        if(templates.isEmpty())throw new IllegalStateException("No Backcountry "+set+" templates bundled");
        return List.copyOf(templates);
    }

    private static InputStream open(String name) throws IOException {
        var stream=TopoTemplates.class.getResourceAsStream(ROOT+name);
        if(stream==null)throw new IOException("Missing "+ROOT+name);
        return stream;
    }

    private static Template read(String set,String id,String name) throws IOException {
        try(var in=new DataInputStream(new GZIPInputStream(open(set+"/"+id+".bct")))) {
            if(in.readInt()!=0x42435452)throw new IOException("Bad range template "+id);
            int version=in.readShort();
            if(version!=1&&version!=2)throw new IOException("Unsupported range template version "+version+" for "+id);
            int w=in.readUnsignedShort(),h=in.readUnsignedShort();
            double cell=in.readFloat(),relief=in.readFloat();
            if (w < 2 || h < 2 || (long) w * h > 1_000_000 || !Double.isFinite(cell) || cell <= 0
                || !Double.isFinite(relief) || relief <= 0) throw new IOException("Invalid grid metadata for " + id);
            float[] r=new float[w*h];
            int best=0;
            if(version==1)for(int k=0;k<r.length;k++){r[k]=in.readUnsignedShort()/65535f;if(r[k]>r[best])best=k;}
            else {
                // Version 2: quarter metres above the template base, each row as differences.
                double unit=.25/relief;
                for(int j=0;j<h;j++){int v=0;for(int i=0;i<w;i++){v+=in.readShort();int k=j*w+i;r[k]=(float)Math.clamp(v*unit,0,1);if(r[k]>r[best])best=k;}}
            }
            if (in.read() != -1) throw new IOException("Unexpected data after template " + id);
            if (set.equals("canyons")) {
                double rim = 0;
                if (id.startsWith("canyon_")) {
                    float[] sorted = r.clone();
                    Arrays.sort(sorted);
                    rim = sorted[(int) (sorted.length * .6)];
                }
                return new Template(id,name,w,h,cell,relief,r,null,best%w,best/w,rim);
            }
            // Valley bottoms: where the ground is lower than the mean of a ring around it.
            float[] d=new float[w*h];
            // Older sets: three cells (saved worlds depend on it). Terrain 23 set: about 450 m.
            final int ring=version==1?3:Math.max(3,(int)Math.round(450/cell));
            for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
                double sum=0;int n=0;
                for(int b=-ring;b<=ring;b+=ring)for(int a=-ring;a<=ring;a+=ring) {
                    if(a==0&&b==0)continue;
                    sum+=r[Math.clamp(j+b,0,h-1)*w+Math.clamp(i+a,0,w-1)];n++;
                }
                d[j*w+i]=(float)Math.clamp((sum/n-r[j*w+i])*14,0,1);
            }
            return new Template(id,name,w,h,cell,relief,r,d,best%w,best/w,0);
        }
    }
}
