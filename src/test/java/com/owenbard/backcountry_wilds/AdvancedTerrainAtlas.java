package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Developer-only numerical comparisons. --self-test renders fixtures without world sampling. */
public final class AdvancedTerrainAtlas {
    private AdvancedTerrainAtlas(){}
    private static final List<String> FAMILIES=List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide","tropical_archipelago");
    private record Config(long seed,List<String> modes,int centerX,int centerZ,int span,int step,int sliceStep,int minY,int maxY,Path output) {}
    private record Layer(String name,double low,double high,boolean logarithmic,String contextAccessor) {}
    private static final List<Layer> LAYERS=List.of(
        new Layer("macro_elevation",0,500,false,"regionalElevation"),new Layer("base_elevation",0,500,false,null),
        new Layer("final_elevation",0,500,false,null),new Layer("mountain_envelope",0,1,false,"mountainEnvelope"),
        new Layer("primary_ridge",0,1,false,"primaryRidge"),new Layer("secondary_ridge",0,1,false,"secondaryRidge"),
        new Layer("valley",0,1,false,"valley"),new Layer("cirque",0,1,false,"cirque"),new Layer("canyon",0,1,false,"canyon"),
        new Layer("slope",0,2,false,"slope"),new Layer("curvature",-.04,.04,false,"curvature"),
        new Layer("accumulation",0,4,true,"accumulation"),new Layer("flow_x",-1,1,false,"flowX"),new Layer("flow_z",-1,1,false,"flowZ"),
        new Layer("erosion",0,80,false,"erosion"),new Layer("deposition",0,8,false,"deposition"),
        new Layer("resistance",0,1,false,"resistance"),new Layer("exposure",0,1,false,"exposure"),
        new Layer("meso",-50,50,false,"meso"),new Layer("micro",-8,8,false,"micro"),
        new Layer("legacy_mountain_factor",0,1,false,null),new Layer("legacy_ridge_mask",0,1,false,null));
    private static final class Data {
        final int revision;final LinkedHashMap<String,double[][]> values=new LinkedHashMap<>();
        final String[][] provinces;final boolean advancedContext;double elapsedMs;
        Data(int revision,int span,boolean advancedContext) {
            this.revision=revision;this.advancedContext=advancedContext;provinces=new String[span][span];
            for(var layer:LAYERS){double[][] grid=new double[span][span];for(var row:grid)Arrays.fill(row,Double.NaN);values.put(layer.name(),grid);}
        }
    }
    public static void main(String[] args) throws Exception {
        if(Arrays.asList(args).contains("--help")){usage();return;}
        if(Arrays.asList(args).contains("--self-test")){selfTest();return;}
        var config=parse(args);
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        Files.createDirectories(config.output());
        try(var summary=Files.newBufferedWriter(config.output().resolve("metrics.csv"))) {
            summary.write("seed,mode,terrain_revision,layer,available,total,min,p10,median,p90,max,mean,rms,export_ms\n");
            for(String mode:config.modes()) {
                // Explicit families and identical layout/environment isolate the terrain revision.
                var legacy=new WorldgenContext(config.seed(),mode,mode.equals("all")?FAMILIES:null,2,2,1);
                final WorldgenContext advanced;
                try{advanced=new WorldgenContext(config.seed(),mode,mode.equals("all")?FAMILIES:null,2,2,2);}
                catch(IllegalArgumentException unavailable){throw new IllegalStateException("Terrain revision2 is not integrated; no legacy result is relabeled as advanced",unavailable);}
                Data before=sample(legacy,config),after=sample(advanced,config);
                export(before,legacy,mode,config,summary);export(after,advanced,mode,config,summary);
                var delta=subtract(after.values.get("final_elevation"),before.values.get("final_elevation"));
                ImageIO.write(render(delta,new Layer("advanced minus legacy final Y",-100,100,false,null)),"png",config.output().resolve(stem(config,mode)+"-final-delta.png").toFile());
                for(var layer:LAYERS)ImageIO.write(pair(before.values.get(layer.name()),after.values.get(layer.name()),layer),"png",
                    config.output().resolve(stem(config,mode)+"-compare-"+layer.name()+".png").toFile());
                Files.writeString(config.output().resolve(stem(config,mode)+"-metadata.txt"),
                    "seed="+config.seed()+"\nmode="+mode+"\nexplicit_mixed_families="+FAMILIES+"\nlayout_revision=2\nenvironment_revision=2\nterrain_revisions=1,2\ncenter="+config.centerX()+","+config.centerZ()+
                    "\nspan="+config.span()+"\nstep="+config.step()+"\nadvanced_context_available="+after.advancedContext+
                    "\nadvanced_layers_property="+System.getProperty("backcountry_wilds.advancedLayers","unset")+
                    "\nlegacy_layers_property="+System.getProperty("backcountry_wilds.terrainLayers","FULL")+
                    "\nmap_z_increases_downward=true\nmissing_fields=NaN CSV / magenta checkerboard PNG\n"+
                    "density_slice=TerrainDensity.compute above Y48, before delegated caves/aquifers/carvers/structures/surface repair\n");
                System.out.println("Atlas exported seed="+config.seed()+" mode="+mode+" legacy_ms="+before.elapsedMs+" advanced_ms="+after.elapsedMs+" advanced_context="+after.advancedContext);
            }
        }
    }
    private static Data sample(WorldgenContext world,Config config) throws Exception {
        Method contextMethod=optional(world.terrain.getClass(),"advancedContextAt",int.class,int.class);
        if(contextMethod==null)contextMethod=optional(world.terrain.getClass(),"fieldContextAt",int.class,int.class);
        var data=new Data(world.terrainRevision,config.span(),contextMethod!=null);long start=System.nanoTime();
        Map<String,Method> getters=null;
        for(int row=0;row<config.span();row++)for(int col=0;col<config.span();col++) {
            int x=coordinate(config.centerX(),col,config),z=coordinate(config.centerZ(),row,config);
            var base=world.terrain.baseSampleAt(x,z);var end=world.terrain.sampleAt(x,z);var detail=world.terrain.detailFieldsAt(x,z);
            set(data,"base_elevation",row,col,base.preciseElevation());set(data,"final_elevation",row,col,end.preciseElevation());
            set(data,"macro_elevation",row,col,base.preciseElevation());set(data,"legacy_mountain_factor",row,col,base.mountainFactor());
            set(data,"legacy_ridge_mask",row,col,detail.ridgeMask());set(data,"valley",row,col,detail.valleyMask());
            set(data,"slope",row,col,detail.slope());set(data,"curvature",row,col,detail.curvature());set(data,"accumulation",row,col,detail.accumulation());
            set(data,"flow_x",row,col,detail.flowX());set(data,"flow_z",row,col,detail.flowZ());set(data,"erosion",row,col,detail.erosion());set(data,"deposition",row,col,detail.deposition());
            data.provinces[row][col]=base.primaryProvince().id().getPath();
            if(world.terrainRevision==2&&contextMethod!=null) {
                Object context=contextMethod.invoke(world.terrain,x,z);
                if(context!=null) {
                    if(getters==null){getters=new HashMap<>();for(var layer:LAYERS)if(layer.contextAccessor()!=null){var getter=optional(context.getClass(),layer.contextAccessor());if(getter!=null)getters.put(layer.name(),getter);}}
                    for(var entry:getters.entrySet())set(data,entry.getKey(),row,col,((Number)entry.getValue().invoke(context)).doubleValue());
                }
            }
        }
        data.elapsedMs=(System.nanoTime()-start)/1e6;return data;
    }
    private static void set(Data data,String key,int row,int col,double value){if(!Double.isFinite(value))throw new IllegalStateException("Non-finite sampled "+key+" at grid="+col+","+row);data.values.get(key)[row][col]=value;}
    private static Method optional(Class<?> owner,String name,Class<?>... args){try{return owner.getMethod(name,args);}catch(NoSuchMethodException missing){return null;}}
    private static void export(Data data,WorldgenContext world,String mode,Config config,BufferedWriter summary) throws Exception {
        String stem=stem(config,mode)+"-terrain"+data.revision;
        try(var csv=Files.newBufferedWriter(config.output().resolve(stem+"-columns.csv"))) {
            csv.write("x,z,primary_province");for(var layer:LAYERS)csv.write(","+layer.name());csv.newLine();
            for(int row=0;row<config.span();row++)for(int col=0;col<config.span();col++) {
                csv.write(coordinate(config.centerX(),col,config)+","+coordinate(config.centerZ(),row,config)+","+data.provinces[row][col]);
                for(var layer:LAYERS)csv.write(","+Double.toString(data.values.get(layer.name())[row][col]));csv.newLine();
            }
        }
        for(var layer:LAYERS) {
            var grid=data.values.get(layer.name());var stats=statistics(grid);
            summary.write(config.seed()+","+mode+","+data.revision+","+layer.name()+","+stats.length+","+(config.span()*config.span()));
            for(double value:summaryValues(stats))summary.write(","+value);summary.write(","+data.elapsedMs);summary.newLine();
            ImageIO.write(render(grid,layer),"png",config.output().resolve(stem+"-"+layer.name()+".png").toFile());
        }
        ImageIO.write(hillshade(data.values.get("final_elevation"),config.step()),"png",config.output().resolve(stem+"-final-hillshade.png").toFile());
        ImageIO.write(flow(data.values.get("flow_x"),data.values.get("flow_z")),"png",config.output().resolve(stem+"-flow-direction.png").toFile());
        densitySlice(world,config,stem);
    }
    private static void densitySlice(WorldgenContext world,Config config,String stem) throws Exception {
        var ctor=Class.forName("com.owenbard.backcountry_wilds.worldgen.TerrainDensity").getDeclaredConstructor(WorldgenContext.class,boolean.class);
        ctor.setAccessible(true);var density=(DensityFunction)ctor.newInstance(world,false);
        int left=coordinate(config.centerX(),0,config),right=coordinate(config.centerX(),config.span()-1,config);
        int width=(right-left)/config.sliceStep()+1,height=(config.maxY()-config.minY())/config.sliceStep()+1;
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);var layer=new Layer("signed density",-8,8,false,null);
        try(var csv=Files.newBufferedWriter(config.output().resolve(stem+"-density-slice.csv"))) {
            csv.write("x,y,z,terrain_density,solid\n");
            for(int row=0;row<height;row++)for(int col=0;col<width;col++) {
                int x=left+col*config.sliceStep(),y=config.maxY()-row*config.sliceStep();
                double d=density.compute(new DensityFunction.SinglePointContext(x,y,config.centerZ()));
                if(!Double.isFinite(d))throw new IllegalStateException("Non-finite density at "+x+","+y+","+config.centerZ());
                image.setRGB(col,row,color(d,layer,col,row));csv.write(x+","+y+","+config.centerZ()+","+d+","+(d>0));csv.newLine();
            }
        }
        ImageIO.write(image,"png",config.output().resolve(stem+"-density-slice.png").toFile());
    }
    private static int coordinate(int center,int index,Config config){return Math.toIntExact((long)center+(long)(index-config.span()/2)*config.step());}
    private static String stem(Config config,String mode){return config.seed()+"-"+mode+"-at-"+config.centerX()+"-"+config.centerZ();}
    private static double[][] subtract(double[][] a,double[][] b){double[][] out=new double[a.length][a[0].length];for(int z=0;z<a.length;z++)for(int x=0;x<a[z].length;x++)out[z][x]=a[z][x]-b[z][x];return out;}
    private static double[] statistics(double[][] grid){return Arrays.stream(grid).flatMapToDouble(Arrays::stream).filter(Double::isFinite).sorted().toArray();}
    private static double[] summaryValues(double[] sorted) {
        if(sorted.length==0)return new double[]{Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN};
        double sum=0,squares=0;for(double value:sorted){sum+=value;squares+=value*value;}
        return new double[]{sorted[0],percentile(sorted,.1),percentile(sorted,.5),percentile(sorted,.9),sorted[sorted.length-1],sum/sorted.length,Math.sqrt(squares/sorted.length)};
    }
    private static double percentile(double[] sorted,double q){double index=(sorted.length-1)*q;int lo=(int)Math.floor(index),hi=(int)Math.ceil(index);return sorted[lo]+(sorted[hi]-sorted[lo])*(index-lo);}
    private static int color(double value,Layer layer,int x,int z) {
        if(!Double.isFinite(value))return ((x/4+z/4)&1)==0?0xff00ff:0x3b003b;
        double display=layer.logarithmic()?Math.log10(1+Math.max(0,value)):value;
        double t=Math.clamp((display-layer.low())/(layer.high()-layer.low()),0,1);
        if(layer.low()<0) {
            int a=t<.5?0x1c55ad:0xf2f2e8,b=t<.5?0xf2f2e8:0xdb5525;
            double blend=t<.5?t*2:(t-.5)*2;int rgb=0;
            for(int shift:new int[]{16,8,0})rgb|=((int)Math.round(((a>>shift)&255)*(1-blend)+((b>>shift)&255)*blend))<<shift;
            return rgb;
        }
        return Color.HSBtoRGB((float)((1-t)*.67),.72f,.94f)&0xffffff;
    }
    private static BufferedImage render(double[][] grid,Layer layer) {
        var image=new BufferedImage(grid[0].length,grid.length,BufferedImage.TYPE_INT_RGB);
        for(int z=0;z<grid.length;z++)for(int x=0;x<grid[z].length;x++)image.setRGB(x,z,color(grid[z][x],layer,x,z));
        return image;
    }
    private static BufferedImage pair(double[][] a,double[][] b,Layer layer) {
        BufferedImage left=render(a,layer),right=render(b,layer);
        var image=new BufferedImage(left.getWidth()+right.getWidth(),left.getHeight(),BufferedImage.TYPE_INT_RGB);
        for(int z=0;z<image.getHeight();z++)for(int x=0;x<left.getWidth();x++) {
            image.setRGB(x,z,left.getRGB(x,z));image.setRGB(x+left.getWidth(),z,right.getRGB(x,z));
        }
        return image;
    }
    private static BufferedImage hillshade(double[][] grid,int step) {
        int height=grid.length,width=grid[0].length;var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        for(int z=0;z<height;z++)for(int x=0;x<width;x++) {
            int left=Math.max(0,x-1),right=Math.min(width-1,x+1),top=Math.max(0,z-1),bottom=Math.min(height-1,z+1);
            double dx=(grid[z][right]-grid[z][left])/(Math.max(1,right-left)*step);
            double dz=(grid[bottom][x]-grid[top][x])/(Math.max(1,bottom-top)*step);
            double shade=Math.clamp((-.5*dx-.4*dz+.65)/Math.sqrt(1+dx*dx+dz*dz),0,1);
            int gray=(int)Math.round(35+shade*220);image.setRGB(x,z,(gray<<16)|(gray<<8)|gray);
        }
        return image;
    }
    private static BufferedImage flow(double[][] x,double[][] z) {
        var image=new BufferedImage(x[0].length,x.length,BufferedImage.TYPE_INT_RGB);
        for(int row=0;row<x.length;row++)for(int col=0;col<x[row].length;col++) {
            double fx=x[row][col],fz=z[row][col];
            int rgb=!Double.isFinite(fx)||!Double.isFinite(fz)?color(Double.NaN,LAYERS.getFirst(),col,row):
                Color.HSBtoRGB((float)((Math.atan2(fz,fx)+Math.PI)/(2*Math.PI)),(float)Math.clamp(Math.hypot(fx,fz),0,1),.94f);
            image.setRGB(col,row,rgb);
        }
        return image;
    }
    private static Config parse(String[] args) {
        var opts=new HashMap<String,String>();for(int i=0;i<args.length;i++) {
            String key=args[i];if(!Set.of("--seed","--modes","--center-x","--center-z","--span","--step","--slice-step","--min-y","--max-y","--output").contains(key)||i+1==args.length)throw new IllegalArgumentException("Unknown/missing argument: "+key);
            if(opts.put(key,args[++i])!=null)throw new IllegalArgumentException("Duplicate argument: "+key);
        }
        var modes=List.of(opts.getOrDefault("--modes","northern_divide,all").split(","));
        if(modes.isEmpty()||modes.stream().anyMatch(m->!m.equals("all")&&!FAMILIES.contains(m))||new HashSet<>(modes).size()!=modes.size())throw new IllegalArgumentException("Unknown/duplicate province modes: "+modes);
        var c=new Config(Long.parseLong(opts.getOrDefault("--seed","8675309")),modes,Integer.parseInt(opts.getOrDefault("--center-x","0")),Integer.parseInt(opts.getOrDefault("--center-z","0")),
            Integer.parseInt(opts.getOrDefault("--span","65")),Integer.parseInt(opts.getOrDefault("--step","64")),Integer.parseInt(opts.getOrDefault("--slice-step","8")),
            Integer.parseInt(opts.getOrDefault("--min-y","48")),Integer.parseInt(opts.getOrDefault("--max-y","500")),Path.of(opts.getOrDefault("--output","docs/advanced-terrain-evidence/maps")));
        if(c.span()<3||c.span()>513||(c.span()&1)==0||c.step()<1||c.step()>512||c.sliceStep()<1||c.sliceStep()>32||c.minY()<48||c.maxY()>511||c.minY()>c.maxY())throw new IllegalArgumentException("Invalid atlas grid/slice bounds");
        coordinate(c.centerX(),0,c);coordinate(c.centerX(),c.span()-1,c);coordinate(c.centerZ(),0,c);coordinate(c.centerZ(),c.span()-1,c);return c;
    }
    private static void usage(){System.out.println("AdvancedTerrainAtlas [--self-test | --seed N --modes northern_divide,all --center-x X --center-z Z --span 65 --step 64 --slice-step 8 --min-y 48 --max-y 500 --output PATH]\nSame-seed layout2/environment2 terrain1/2. Sampling/export is opt-in; --self-test never constructs a world.");}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static void selfTest() throws Exception {
        var layer=new Layer("signed",-10,10,false,null);
        check(color(-100,layer,0,0)==color(-10,layer,0,0)&&color(100,layer,0,0)==color(10,layer,0,0),"Shared color scale fails to clamp");
        check(color(Double.NaN,layer,0,0)!=color(0,layer,0,0),"Unavailable fields resemble real zero-valued data");
        check(color(5,layer,0,0)!=color(-5,layer,0,0),"Signed fields lose their sign");
        double[][] a={{1,2,Double.NaN},{3,4,5},{6,7,8}},b={{1,2,3},{3,4,5},{6,7,8}};
        var stats=summaryValues(statistics(a));check(stats[0]==1&&stats[4]==8&&stats[5]==4.5,"Statistics include missing fields or wrong values");
        check(Double.isNaN(subtract(a,b)[0][2])&&subtract(a,b)[2][2]==0,"Pairwise deltas misrepresent missing values");
        BufferedImage left=render(a,layer),right=render(b,layer),both=pair(a,b,layer);
        check(both.getWidth()==left.getWidth()+right.getWidth()&&both.getRGB(0,0)==left.getRGB(0,0)&&both.getRGB(left.getWidth(),0)==right.getRGB(0,0),"Comparison changes scales or panel order");
        var shade=hillshade(new double[][]{{100,100,100},{100,100,100},{100,100,100}},64);
        check(shade.getRGB(0,0)==shade.getRGB(1,1)&&shade.getRGB(1,1)==shade.getRGB(2,2),"Flat-grid boundary hillshade seam");
        check(flow(new double[][]{{1,-1}},new double[][]{{0,0}}).getRGB(0,0)!=flow(new double[][]{{1,-1}},new double[][]{{0,0}}).getRGB(1,0),"Flow arrows lose direction");
        var config=parse(new String[]{"--center-x","-4096","--span","3","--step","64"});check(coordinate(config.centerX(),0,config)==-4160&&coordinate(config.centerX(),2,config)==-4032,"Negative-coordinate grid changes location");
        boolean rejected=false;try{parse(new String[]{"--span","4"});}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"Even atlas span accepted");
        rejected=false;try{parse(new String[]{"--modes","cascade_wilderness"});}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"Unregistered future province silently sampled");
        var bytes=new java.io.ByteArrayOutputStream();check(ImageIO.write(both,"png",bytes),"PNG writer unavailable");
        var restored=ImageIO.read(new java.io.ByteArrayInputStream(bytes.toByteArray()));
        check(restored.getWidth()==both.getWidth()&&restored.getRGB(2,0)==both.getRGB(2,0),"PNG export changes dimensions or missing-data colors");
        System.out.println("PASS atlas renderer/statistics/coordinates/options; no world sampling");
    }
}
