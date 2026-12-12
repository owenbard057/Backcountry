package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Development-only, exported named fields and consistent H0/H1 hillshade maps. */
final class TerrainFieldSurvey {
    static void run() throws Exception {
        Path output=Path.of("docs","terrain-upgrade-evidence");Files.createDirectories(output);
        StringBuilder report=new StringBuilder("seed,province,base_ms,field_export_ms,warm_ms,rms_delta,max_delta,mean_slope,mean_erosion\n");
        for(String name:TerrainUpgradeChecks.PROVINCES) {
            var world=new WorldgenContext(8675309,name,null,0,1,1);int span=257,step=16;
            double[][] before=new double[span][span],after=new double[span][span];
            var csv=new StringBuilder("x,z,base,final,slope,curvature,ridge_mask,valley_mask,flow_x,flow_z,accumulation,erosion,deposition,ridges,weathering,ledges,warp_x,warp_z,ruggedness,dissection\n");
            long start=System.nanoTime();
            for(int z=0;z<span;z++)for(int x=0;x<span;x++)before[z][x]=world.terrain.baseSampleAt((x-span/2)*step,(z-span/2)*step).preciseElevation();
            double baseMs=(System.nanoTime()-start)/1e6;start=System.nanoTime();double sum=0,max=0,slope=0,erosion=0;
            for(int z=0;z<span;z++)for(int x=0;x<span;x++) {
                int bx=(x-span/2)*step,bz=(z-span/2)*step;var f=world.terrain.detailFieldsAt(bx,bz);
                after[z][x]=world.terrain.sampleAt(bx,bz).preciseElevation();double delta=after[z][x]-before[z][x];sum+=delta*delta;max=Math.max(max,Math.abs(delta));slope+=f.slope();erosion+=f.erosion();
                csv.append(String.format(Locale.ROOT,"%d,%d,%.4f,%.4f,%.5f,%.6f,%.4f,%.4f,%.4f,%.4f,%.1f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.3f,%.4f%n",
                    bx,bz,before[z][x],after[z][x],f.slope(),f.curvature(),f.ridgeMask(),f.valleyMask(),f.flowX(),f.flowZ(),f.accumulation(),f.erosion(),f.deposition(),f.ridge(),f.weathering(),f.ledges(),f.warpX(),f.warpZ(),f.profile().ruggedness(),f.dissection()));
            }
            double finalMs=(System.nanoTime()-start)/1e6;start=System.nanoTime();
            for(int z=100;z<140;z++)for(int x=100;x<140;x++)world.terrain.sampleAt((x-span/2)*step,(z-span/2)*step);
            for(int z=100;z<140;z++)for(int x=100;x<140;x++)world.terrain.sampleAt((x-span/2)*step,(z-span/2)*step);
            double warmMs=(System.nanoTime()-start)/1e6;
            Files.writeString(output.resolve(name+"-fields.csv"),csv);
            ImageIO.write(hillshade(before,step),"png",output.resolve(name+"-base.png").toFile());
            ImageIO.write(hillshade(after,step),"png",output.resolve(name+"-eroded.png").toFile());
            report.append(String.format(Locale.ROOT,"8675309,%s,%.2f,%.2f,%.2f,%.4f,%.4f,%.4f,%.4f%n",name,baseMs,finalMs,warmMs,Math.sqrt(sum/(span*span)),max,slope/(span*span),erosion/(span*span)));
        }
        Files.writeString(output.resolve("terrain-metrics.csv"),report);System.out.println(report);
    }
    private static BufferedImage hillshade(double[][] heights,int step) {
        int span=heights.length;var image=new BufferedImage(span,span,BufferedImage.TYPE_INT_RGB);
        for(int z=0;z<span;z++)for(int x=0;x<span;x++) {
            double dx=(heights[z][Math.min(span-1,x+1)]-heights[z][Math.max(0,x-1)])/(2*step);
            double dz=(heights[Math.min(span-1,z+1)][x]-heights[Math.max(0,z-1)][x])/(2*step);
            double shade=Math.clamp((-.5*dx-.4*dz+.65)/Math.sqrt(1+dx*dx+dz*dz),0,1);
            int gray=(int)(35+shade*220);image.setRGB(x,z,(gray<<16)|(gray<<8)|gray);
        }
        return image;
    }
}
