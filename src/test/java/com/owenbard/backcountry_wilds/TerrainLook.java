package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Developer-only top-down terrain renderer used to judge naturalness by eye.
 * Writes a hillshaded material map, a pure hillshade (reveals visible noise
 * "function lines") and a province-weight map (reveals hard transitions).
 *
 * Args: seed terrainRevision centerX centerZ span step outDir [surface=true|false] [layout] [environment] [province]
 */
public final class TerrainLook {
    private TerrainLook(){}
    private static final Map<String,int[]> PROVINCE_COLORS=Map.of(
        "granite_highlands",new int[]{150,150,160},"red_canyon_country",new int[]{200,90,50},
        "great_northern_forest",new int[]{40,110,60},"northern_divide",new int[]{230,230,245},
        "tropical_archipelago",new int[]{40,200,200},"meadow_plains",new int[]{170,210,80},
        "cascade_wilderness",new int[]{20,70,40},"ancient_rainforest",new int[]{90,40,140},
        "high_plateau",new int[]{170,154,103},"appalachian_highlands",new int[]{96,151,74});
    private static final List<String> LEGACY_SET=List.of("granite_highlands","red_canyon_country","great_northern_forest",
        "northern_divide","tropical_archipelago","meadow_plains","cascade_wilderness","ancient_rainforest");

    public static void main(String[] args) throws Exception {
        long seed=Long.parseLong(args[0]);int revision=Integer.parseInt(args[1]);
        int cx=Integer.parseInt(args[2]),cz=Integer.parseInt(args[3]),span=Integer.parseInt(args[4]),step=Integer.parseInt(args[5]);
        Path out=Path.of(args[6]);boolean surface=args.length<=7||Boolean.parseBoolean(args[7]);
        int layout=args.length>8?Integer.parseInt(args[8]):6,environment=args.length>9?Integer.parseInt(args[9]):8;
        String mode=args.length>10?args[10]:"all";
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        List<String> provinceSet=mode.equals("all")?environment>=10
            ?ProvinceRegistry.all().stream().map(provinceDefinition->provinceDefinition.id().getPath()).toList()
            :LEGACY_SET:List.of(mode);
        Files.createDirectories(out);
        int n=span/step;double[][] h=new double[n][n];int[][] material=new int[n][n];int[][] province=new int[n][n];boolean[][] wet=new boolean[n][n];
        double[][][] weights=new double[provinceSet.size()][n][n];
        int threads=Math.max(1,Math.min(6,Runtime.getRuntime().availableProcessors()-1));
        var pool=Executors.newFixedThreadPool(threads);
        var contexts=new ConcurrentHashMap<Long,WorldgenContext>();
        long start=System.nanoTime();
        var futures=new ArrayList<Future<?>>();
        for(int row=0;row<n;row++){
            final int r=row;
            futures.add(pool.submit(()->{
                var world=contexts.computeIfAbsent(Thread.currentThread().threadId(),k->new WorldgenContext(seed,mode,provinceSet,layout,environment,revision));
                int z=cz-span/2+r*step;
                for(int c=0;c<n;c++){
                    int x=cx-span/2+c*step;
                    h[r][c]=world.terrain.sampleAt(x,z).preciseElevation();
                    double cr=0,cg=0,cb=0;
                    for(var w:world.provinces.weightedInfluencesAt(x,z)){
                        int[] col=PROVINCE_COLORS.getOrDefault(w.province().id().getPath(),new int[]{255,0,255});
                        int index=provinceSet.indexOf(w.province().id().getPath());if(index>=0)weights[index][r][c]=w.weight();
                        cr+=col[0]*w.weight();cg+=col[1]*w.weight();cb+=col[2]*w.weight();
                    }
                    province[r][c]=rgb(cr,cg,cb);
                    if(surface){
                        var column=world.surface.sampleAt(x,z);
                        wet[r][c]=column.water().wet();
                        int color=column.top().getMapColor(null,null).col;
                        if(column.snow())color=0xf4f6fa;
                        material[r][c]=color;
                    }else material[r][c]=0x8a8a80;
                }
            }));
        }
        for(var f:futures)f.get();pool.shutdown();
        double seconds=(System.nanoTime()-start)/1e9;
        BufferedImage shade=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB),color=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB),prov=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);
        double min=Double.MAX_VALUE,max=-Double.MAX_VALUE;
        for(var row:h)for(double v:row){min=Math.min(min,v);max=Math.max(max,v);}
        for(int r=0;r<n;r++)for(int c=0;c<n;c++){
            double dx=(h[r][Math.min(n-1,c+1)]-h[r][Math.max(0,c-1)])/(2.0*step);
            double dz=(h[Math.min(n-1,r+1)][c]-h[Math.max(0,r-1)][c])/(2.0*step);
            // Light from the north-west, 45 degrees up.
            double nx=-dx,ny=1,nz=-dz,len=Math.sqrt(nx*nx+ny*ny+nz*nz);
            double light=Math.max(0,(nx*-.5+ny*.7071+nz*-.5)/len);
            double s=Math.clamp(.15+.95*light,0,1.2);
            int g=(int)Math.clamp(s*215,0,255);shade.setRGB(c,r,(g<<16)|(g<<8)|g);
            int m=wet[r][c]?0x3f76e4:material[r][c];
            double tint=.55+.45*(h[r][c]-min)/Math.max(1,max-min);
            color.setRGB(c,r,rgb(((m>>16)&255)*s*tint*1.2,((m>>8)&255)*s*tint*1.2,(m&255)*s*tint*1.2));
            int p=province[r][c];prov.setRGB(c,r,rgb(((p>>16)&255)*(.55+.45*s),((p>>8)&255)*(.55+.45*s),(p&255)*(.55+.45*s)));
        }
        String stem="s"+seed+"-t"+revision+"-"+cx+"_"+cz+"-"+span+"x"+step;
        ImageIO.write(shade,"png",out.resolve(stem+"-shade.png").toFile());
        ImageIO.write(color,"png",out.resolve(stem+"-color.png").toFile());
        ImageIO.write(prov,"png",out.resolve(stem+"-province.png").toFile());
        // Slope statistics: how much land is near-flat over large windows.
        int flat=0;for(int r=1;r<n-1;r++)for(int c=1;c<n-1;c++){double s=Math.hypot(h[r][c+1]-h[r][c-1],h[r+1][c]-h[r-1][c])/(2.0*step);if(s<.03)flat++;}
        System.out.printf(Locale.ROOT,"%s: %dx%d samples in %.1fs, Y %.0f..%.0f, near-flat %.1f%%%n",stem,n,n,seconds,min,max,100.0*flat/((n-2)*(n-2)));
        // Transition sharpness: where a province weight is between 0.1 and 0.9, the distance its
        // local gradient would take to cross 0.1 -> 0.9. Short widths are hard cuts.
        var widths=new ArrayList<Double>();
        for(var grid:weights)for(int r=1;r<n-1;r++)for(int c=1;c<n-1;c++){
            double v=grid[r][c];if(v<.1||v>.9)continue;
            double g=Math.hypot(grid[r][c+1]-grid[r][c-1],grid[r+1][c]-grid[r-1][c])/(2.0*step);
            widths.add(g<1e-9?1e9:.8/g);
            if(.8/g<250)prov.setRGB(c,r,0xff0000);
        }
        ImageIO.write(prov,"png",out.resolve(stem+"-sharp.png").toFile());
        Collections.sort(widths);
        if(!widths.isEmpty())System.out.printf(Locale.ROOT,"transition width (blocks for 10%%->90%%): p5 %.0f, p25 %.0f, median %.0f, p75 %.0f; share under 250 blocks %.1f%%%n",
            widths.get(widths.size()/20),widths.get(widths.size()/4),widths.get(widths.size()/2),widths.get(widths.size()*3/4),
            100.0*widths.stream().filter(v->v<250).count()/widths.size());
    }
    private static int rgb(double r,double g,double b){return ((int)Math.clamp(r,0,255)<<16)|((int)Math.clamp(g,0,255)<<8)|(int)Math.clamp(b,0,255);}
}
